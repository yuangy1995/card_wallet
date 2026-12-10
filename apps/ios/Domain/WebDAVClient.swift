import Foundation

private final class TransferSessionDelegate: NSObject, URLSessionDownloadDelegate, URLSessionTaskDelegate, @unchecked Sendable {
    private struct DownloadHandlers {
        let onProgress: (@Sendable (Int64) -> Void)?
        let onComplete: @Sendable (Result<(Data, URLResponse?), Error>) -> Void
        var lastBytesWritten: Int64 = 0
    }

    private let lock = NSLock()
    private var downloadHandlers: [Int: DownloadHandlers] = [:]
    private var uploadProgressHandlers: [Int: @Sendable (Int64) -> Void] = [:]

    func registerDownload(
        taskID: Int,
        onProgress: (@Sendable (Int64) -> Void)?,
        onComplete: @escaping @Sendable (Result<(Data, URLResponse?), Error>) -> Void
    ) {
        lock.lock()
        downloadHandlers[taskID] = DownloadHandlers(onProgress: onProgress, onComplete: onComplete)
        lock.unlock()
    }

    func registerUploadProgress(taskID: Int, onProgress: @escaping @Sendable (Int64) -> Void) {
        lock.lock()
        uploadProgressHandlers[taskID] = onProgress
        lock.unlock()
    }

    func unregisterUploadProgress(taskID: Int) {
        lock.lock()
        uploadProgressHandlers.removeValue(forKey: taskID)
        lock.unlock()
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didSendBodyData bytesSent: Int64,
        totalBytesSent: Int64,
        totalBytesExpectedToSend: Int64
    ) {
        lock.lock()
        let handler = uploadProgressHandlers[task.taskIdentifier]
        lock.unlock()
        handler?(totalBytesSent)
    }

    func urlSession(
        _ session: URLSession,
        downloadTask: URLSessionDownloadTask,
        didWriteData bytesWritten: Int64,
        totalBytesWritten: Int64,
        totalBytesExpectedToWrite: Int64
    ) {
        lock.lock()
        guard var entry = downloadHandlers[downloadTask.taskIdentifier] else {
            lock.unlock()
            return
        }
        let delta = totalBytesWritten - entry.lastBytesWritten
        entry.lastBytesWritten = totalBytesWritten
        downloadHandlers[downloadTask.taskIdentifier] = entry
        let onProgress = entry.onProgress
        lock.unlock()
        if delta > 0 {
            onProgress?(delta)
        }
    }

    func urlSession(
        _ session: URLSession,
        downloadTask: URLSessionDownloadTask,
        didFinishDownloadingTo location: URL
    ) {
        lock.lock()
        let entry = downloadHandlers.removeValue(forKey: downloadTask.taskIdentifier)
        lock.unlock()
        guard let entry else { return }
        do {
            let data = try Data(contentsOf: location)
            entry.onComplete(.success((data, downloadTask.response)))
        } catch {
            entry.onComplete(.failure(error))
        }
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didCompleteWithError error: Error?
    ) {
        lock.lock()
        uploadProgressHandlers.removeValue(forKey: task.taskIdentifier)
        let entry = downloadHandlers.removeValue(forKey: task.taskIdentifier)
        lock.unlock()
        guard let entry else { return }
        if let error {
            entry.onComplete(.failure(error))
        } else {
            entry.onComplete(.failure(WebDAVError.xmlParsingFailed))
        }
    }
}

private final class AtomicPeakBytesBox: @unchecked Sendable {
    private let lock = NSLock()
    private var peak: Int64 = 0

    func delta(forAttemptTotal attemptTotal: Int64) -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        guard attemptTotal > peak else { return 0 }
        let diff = attemptTotal - peak
        peak = attemptTotal
        return diff
    }
}

private final class AtomicBytesCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var total: Int64 = 0

    func add(_ delta: Int64) -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        total += delta
        return total
    }
}

public struct WebDAVConfig: Codable, Sendable {
    public var url: String
    public var username: String
    public init(url: String, username: String) {
        self.url = url
        self.username = username
    }
}

public struct WebDAVBackupFile: Codable, Hashable, Sendable {
    public var filename: String
    public var size: Int64
    public var lastModified: String

    public var lastModifiedDate: Date? {
        WebDAVClient.parseHTTPDate(lastModified)
    }
}

public enum WebDAVError: Error, LocalizedError, Sendable {
    case invalidURL
    case notConfigured
    case unauthorized
    case httpError(statusCode: Int, message: String)
    case xmlParsingFailed
    case networkError(Error)

    public var errorDescription: String? {
        switch self {
        case .invalidURL: return "无效的 WebDAV 服务器 URL"
        case .notConfigured: return "尚未配置 WebDAV 连接信息"
        case .unauthorized: return "WebDAV 认证失败，请检查用户名和密码"
        case .httpError(let code, let msg): return "云端响应错误 [HTTP \(code)]: \(msg)"
        case .xmlParsingFailed: return "备份列表解析失败，XML 数据格式损坏"
        case .networkError(let error): return "网络请求失败: \(error.localizedDescription)"
        }
    }
}

public final class WebDAVClient: Sendable {
    public static let shared = WebDAVClient()
    private static let backupDirectoryName = "credit-card-backup"
    /// 单次无新数据到达的读写空闲超时；在弱网或 QUIC 卡死时快速触发重试，同时不限制持续传输的大文件总耗时。
    private static let requestTimeout: TimeInterval = 40
    private static let transferResourceTimeout: TimeInterval = 3600
    private static let maxDownloadAttempts = 3
    private static let maxMetadataAttempts = 3
    private static let maxUploadAttempts = 2

    private let requestRegistry = WebDAVRequestRegistry()
    private let sessionDelegate = TransferSessionDelegate()
    private let wifiSession: URLSession
    private let cellularSession: URLSession

    public func cancelRequests() { requestRegistry.cancelAll() }
    public func setSuspended(_ value: Bool) { requestRegistry.setSuspended(value) }

    private init() {
        self.wifiSession = URLSession(
            configuration: Self.sharedSessionConfiguration(allowsCellularAccess: false),
            delegate: sessionDelegate,
            delegateQueue: nil
        )
        self.cellularSession = URLSession(
            configuration: Self.sharedSessionConfiguration(allowsCellularAccess: true),
            delegate: sessionDelegate,
            delegateQueue: nil
        )
    }

    private func session(allowsCellularAccess: Bool) -> URLSession {
        allowsCellularAccess ? cellularSession : wifiSession
    }

    private static func sharedSessionConfiguration(allowsCellularAccess: Bool) -> URLSessionConfiguration {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.urlCache = nil
        configuration.httpShouldSetCookies = false
        configuration.httpCookieStorage = nil
        configuration.urlCredentialStorage = nil
        configuration.timeoutIntervalForRequest = requestTimeout
        configuration.timeoutIntervalForResource = transferResourceTimeout
        configuration.httpMaximumConnectionsPerHost = 4
        configuration.waitsForConnectivity = true
        configuration.allowsCellularAccess = allowsCellularAccess
        return configuration
    }

    private static func makeRequest(
        url: URL,
        method: String,
        authHeader: String,
        allowsCellularAccess: Bool
    ) -> URLRequest {
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.timeoutInterval = requestTimeout
        request.allowsCellularAccess = allowsCellularAccess
        request.assumesHTTP3Capable = false
        request.setValue(authHeader, forHTTPHeaderField: "Authorization")
        return request
    }

    static func isTimeoutError(_ error: Error) -> Bool {
        if case WebDAVError.networkError(let underlying) = error {
            return isTimeoutError(underlying)
        }
        if case WebDAVError.httpError(let statusCode, _) = error {
            return statusCode == 408 || statusCode == 504
        }
        if let urlError = error as? URLError, urlError.code == .timedOut {
            return true
        }
        let nsError = error as NSError
        if nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorTimedOut {
            return true
        }
        if nsError.domain == NSPOSIXErrorDomain && nsError.code == Int(ETIMEDOUT) {
            return true
        }
        if let underlying = nsError.userInfo[NSUnderlyingErrorKey] as? Error {
            return isTimeoutError(underlying)
        }
        return false
    }

    static func isRetryableError(_ error: Error) -> Bool {
        if case WebDAVError.networkError(let underlying) = error {
            return isRetryableError(underlying)
        }
        if let webdavError = error as? WebDAVError {
            switch webdavError {
            case .httpError(let statusCode, _):
                return [408, 429, 500, 502, 503, 504].contains(statusCode)
            case .invalidURL, .notConfigured, .unauthorized, .xmlParsingFailed:
                return false
            case .networkError(let underlying):
                return isRetryableError(underlying)
            }
        }
        if let urlError = error as? URLError {
            switch urlError.code {
            case .timedOut, .networkConnectionLost, .cannotConnectToHost, .cannotFindHost, .dnsLookupFailed, .resourceUnavailable:
                return true
            default:
                return false
            }
        }
        let nsError = error as NSError
        if nsError.domain == NSURLErrorDomain {
            let retryableCodes: Set<Int> = [
                NSURLErrorTimedOut,
                NSURLErrorNetworkConnectionLost,
                NSURLErrorCannotConnectToHost,
                NSURLErrorCannotFindHost,
                NSURLErrorDNSLookupFailed,
                NSURLErrorResourceUnavailable
            ]
            return retryableCodes.contains(nsError.code)
        }
        if nsError.domain == NSPOSIXErrorDomain {
            return [Int(ETIMEDOUT), Int(ECONNRESET), Int(EPIPE)].contains(nsError.code)
        }
        return false
    }

    private static func validatedBaseURLString(_ rawValue: String) -> String? {
        let clean = sanitizeBaseURL(rawValue)
        guard !clean.isEmpty,
              let components = URLComponents(string: clean),
              let scheme = components.scheme?.lowercased(),
              scheme == "http" || scheme == "https",
              let host = components.host, !host.isEmpty,
              components.user == nil,
              components.password == nil,
              components.query == nil,
              components.fragment == nil else {
            return nil
        }
        return clean + "/"
    }

    public func loadConfig() -> WebDAVConfig? {
        guard let rawURL = UserDefaults.standard.string(forKey: "webdav_url"),
              let rawUsername = KeychainManager.load(key: "webdav_username") else { return nil }
        let url = rawURL.trimmingCharacters(in: .whitespacesAndNewlines)
        let username = rawUsername.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !url.isEmpty, !username.isEmpty else { return nil }
        return WebDAVConfig(url: url, username: username)
    }

    public func hasConnectionConfig() -> Bool {
        guard loadConfig() != nil else { return false }
        let password = KeychainManager.load(key: "webdav_password")?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return !password.isEmpty
    }

    public func hasCompleteSyncConfig() -> Bool {
        let syncPassword = KeychainManager.load(key: "webdav_sync_password_v4")?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return hasConnectionConfig() && !syncPassword.isEmpty
    }

    public func saveConfig(url: String, username: String, password: String) -> Result<Void, Error> {
        guard let cleanURL = Self.validatedBaseURLString(url) else { return .failure(WebDAVError.invalidURL) }

        switch KeychainManager.save(key: "webdav_username", value: username) {
        case .success:
            break
        case .failure(let error):
            return .failure(error)
        }
        if !password.isEmpty {
            switch KeychainManager.save(key: "webdav_password", value: password) {
            case .success:
                break
            case .failure(let error):
                return .failure(error)
            }
        }

        UserDefaults.standard.set(cleanURL, forKey: "webdav_url")
        return .success(())
    }

    public func testConnection(
        url: String,
        username: String,
        password: String,
        completion: @escaping @Sendable (Result<Void, Error>) -> Void
    ) {
        guard let cleanURL = Self.validatedBaseURLString(url) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        ensureBackupDirectory(baseURLString: cleanURL, username: username, password: password, completion: completion)
    }

    public func getBackupList(
        allowsCellularAccess: Bool = true,
        completion: @escaping @Sendable (Result<[WebDAVBackupFile], Error>) -> Void
    ) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }

        let generation = requestRegistry.currentGeneration
        ensureBackupDirectory(
            baseURLString: urlStr,
            username: username,
            password: password,
            allowsCellularAccess: allowsCellularAccess
        ) { result in
            switch result {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                guard let url = URL(string: Self.backupDirectoryURLString(from: urlStr)) else {
                    completion(.failure(WebDAVError.invalidURL))
                    return
                }
                var mutableRequest = Self.makeRequest(
                    url: url,
                    method: "PROPFIND",
                    authHeader: self.authHeader(username: username, password: password),
                    allowsCellularAccess: allowsCellularAccess
                )
                mutableRequest.setValue("1", forHTTPHeaderField: "Depth")
                let request = mutableRequest

                let activeSession = self.session(allowsCellularAccess: allowsCellularAccess)
                @Sendable func performList(attempt: Int) {
                    guard self.requestRegistry.canContinue(generation: generation) else {
                        completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                        return
                    }
                    self.requestRegistry.start(activeSession.dataTask(with: request) { data, response, error in
                        let outcome: Result<[WebDAVBackupFile], Error>
                        if let error {
                            outcome = .failure(WebDAVError.networkError(error))
                        } else if let httpResponse = response as? HTTPURLResponse {
                            if httpResponse.statusCode == 401 {
                                outcome = .failure(WebDAVError.unauthorized)
                            } else if (200..<300).contains(httpResponse.statusCode) || httpResponse.statusCode == 207,
                                      let data {
                                let parser = WebDAVDirectoryParser(data: data)
                                let files = parser.parse()
                                    .filter { $0.filename.hasSuffix(".json") }
                                    .sorted {
                                        let leftDate = $0.lastModifiedDate ?? .distantPast
                                        let rightDate = $1.lastModifiedDate ?? .distantPast
                                        if leftDate != rightDate { return leftDate > rightDate }
                                        return $0.filename > $1.filename
                                    }
                                outcome = .success(files)
                            } else {
                                outcome = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "备份列表读取失败"))
                            }
                        } else {
                            outcome = .failure(WebDAVError.xmlParsingFailed)
                        }

                        switch outcome {
                        case .success(let files):
                            completion(.success(files))
                        case .failure(let failureError):
                            if attempt < Self.maxMetadataAttempts,
                               Self.isRetryableError(failureError),
                               self.requestRegistry.canContinue(generation: generation) {
                                self.requestRegistry.scheduleRetry(
                                    after: 0.8 * Double(attempt),
                                    generation: generation,
                                    execute: { performList(attempt: attempt + 1) },
                                    onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                                )
                            } else {
                                completion(.failure(failureError))
                            }
                        }
                    })
                }

                performList(attempt: 1)
            }
        }
    }

    public func uploadBackup(
        filename: String,
        cipherText: String,
        allowsCellularAccess: Bool = true,
        onProgress: (@Sendable (Int64) -> Void)? = nil,
        completion: @escaping @Sendable (Result<Void, Error>) -> Void
    ) {
        guard let data = cipherText.data(using: .utf8) else {
            completion(.failure(WebDAVError.xmlParsingFailed))
            return
        }
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        ensureBackupDirectory(
            baseURLString: urlStr,
            username: username,
            password: password,
            allowsCellularAccess: allowsCellularAccess
        ) { result in
            switch result {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                self.upload(
                    data: data,
                    to: Self.backupFileURLString(baseURLString: urlStr, filename: filename),
                    allowsCellularAccess: allowsCellularAccess,
                    onProgress: onProgress,
                    completion: completion
                )
            }
        }
    }

    public func downloadBackup(
        filename: String,
        allowsCellularAccess: Bool = true,
        onProgress: (@Sendable (Int64) -> Void)? = nil,
        completion: @escaping @Sendable (Result<String, Error>) -> Void
    ) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        download(
            from: Self.backupFileURLString(baseURLString: urlStr, filename: filename),
            allowsCellularAccess: allowsCellularAccess,
            onProgress: onProgress
        ) { result in
            switch result {
            case .success(let data):
                guard let text = String(data: data, encoding: .utf8) else {
                    completion(.failure(WebDAVError.xmlParsingFailed))
                    return
                }
                completion(.success(text))
            case .failure(let error):
                completion(.failure(error))
            }
        }
    }

    public func deleteBackup(filename: String, completion: @escaping @Sendable (Result<Void, Error>) -> Void) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password"),
              let url = URL(string: Self.backupFileURLString(baseURLString: urlStr, filename: filename)) else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        let request = Self.makeRequest(
            url: url,
            method: "DELETE",
            authHeader: authHeader(username: username, password: password),
            allowsCellularAccess: true
        )
        self.requestRegistry.start(self.cellularSession.dataTask(with: request) { _, response, error in
            if let error {
                completion(.failure(WebDAVError.networkError(error)))
                return
            }
            guard let httpResponse = response as? HTTPURLResponse,
                  (200..<300).contains(httpResponse.statusCode) || httpResponse.statusCode == 404 else {
                completion(.failure(WebDAVError.httpError(statusCode: (response as? HTTPURLResponse)?.statusCode ?? 0, message: "删除旧同步文件失败")))
                return
            }
            completion(.success(()))
        })
    }

    public func upload(
        data: Data,
        to urlStr: String,
        allowsCellularAccess: Bool = true,
        onProgress: (@Sendable (Int64) -> Void)? = nil,
        completion: @escaping @Sendable (Result<Void, Error>) -> Void
    ) {
        guard let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password"),
              let url = URL(string: urlStr) else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        let generation = requestRegistry.currentGeneration
        let request = Self.makeRequest(
            url: url,
            method: "PUT",
            authHeader: authHeader(username: username, password: password),
            allowsCellularAccess: allowsCellularAccess
        )
        let activeSession = self.session(allowsCellularAccess: allowsCellularAccess)

        @Sendable func performUpload(attempt: Int) {
            guard self.requestRegistry.canContinue(generation: generation) else {
                completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                return
            }
            let taskIDBox = AtomicBytesCounter()
            let task = activeSession.uploadTask(with: request, from: data) { _, response, error in
                let taskID = Int(taskIDBox.add(0))
                if taskID != 0 {
                    self.sessionDelegate.unregisterUploadProgress(taskID: taskID)
                }
                let result: Result<Void, Error>
                if let error {
                    result = .failure(WebDAVError.networkError(error))
                } else if let httpResponse = response as? HTTPURLResponse {
                    if httpResponse.statusCode == 401 {
                        result = .failure(WebDAVError.unauthorized)
                    } else if (200..<300).contains(httpResponse.statusCode) {
                        result = .success(())
                    } else {
                        result = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "上传失败"))
                    }
                } else {
                    result = .failure(WebDAVError.httpError(statusCode: 0, message: "上传失败"))
                }

                switch result {
                case .success:
                    completion(.success(()))
                case .failure(let failureError):
                    if attempt < Self.maxUploadAttempts,
                       Self.isRetryableError(failureError),
                       self.requestRegistry.canContinue(generation: generation) {
                        self.requestRegistry.scheduleRetry(
                            after: TimeInterval(attempt),
                            generation: generation,
                            execute: { performUpload(attempt: attempt + 1) },
                            onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                        )
                    } else {
                        completion(.failure(failureError))
                    }
                }
            }
            _ = taskIDBox.add(Int64(task.taskIdentifier))
            if let onProgress {
                self.sessionDelegate.registerUploadProgress(taskID: task.taskIdentifier, onProgress: onProgress)
            }
            self.requestRegistry.start(task)
        }

        performUpload(attempt: 1)
    }

    public func download(
        from urlStr: String,
        allowsCellularAccess: Bool = true,
        onProgress: (@Sendable (Int64) -> Void)? = nil,
        completion: @escaping @Sendable (Result<Data, Error>) -> Void
    ) {
        guard let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password"),
              let url = URL(string: urlStr) else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        let generation = requestRegistry.currentGeneration
        let request = Self.makeRequest(
            url: url,
            method: "GET",
            authHeader: authHeader(username: username, password: password),
            allowsCellularAccess: allowsCellularAccess
        )
        let activeSession = self.session(allowsCellularAccess: allowsCellularAccess)
        let peakBytes = AtomicPeakBytesBox()

        @Sendable func performDownload(attempt: Int) {
            guard self.requestRegistry.canContinue(generation: generation) else {
                completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                return
            }
            let attemptWritten = AtomicBytesCounter()
            let task = activeSession.downloadTask(with: request)
            let progressHandler: (@Sendable (Int64) -> Void)? = onProgress.map { callback in
                { @Sendable delta in
                    let total = attemptWritten.add(delta)
                    let netDelta = peakBytes.delta(forAttemptTotal: total)
                    if netDelta > 0 {
                        callback(netDelta)
                    }
                }
            }
            self.sessionDelegate.registerDownload(
                taskID: task.taskIdentifier,
                onProgress: progressHandler,
                onComplete: { downloadResult in
                    let outcome: Result<Data, Error>
                    switch downloadResult {
                    case .failure(let error):
                        outcome = .failure(WebDAVError.networkError(error))
                    case .success(let (data, response)):
                        guard let httpResponse = response as? HTTPURLResponse else {
                            outcome = .failure(WebDAVError.xmlParsingFailed)
                            break
                        }
                        if httpResponse.statusCode == 401 {
                            outcome = .failure(WebDAVError.unauthorized)
                        } else if (200..<300).contains(httpResponse.statusCode) {
                            outcome = .success(data)
                        } else {
                            outcome = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "下载失败"))
                        }
                    }

                    switch outcome {
                    case .success(let data):
                        completion(.success(data))
                    case .failure(let failureError):
                        if attempt < Self.maxDownloadAttempts,
                           Self.isRetryableError(failureError),
                           self.requestRegistry.canContinue(generation: generation) {
                            self.requestRegistry.scheduleRetry(
                                after: TimeInterval(attempt),
                                generation: generation,
                                execute: { performDownload(attempt: attempt + 1) },
                                onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                            )
                        } else {
                            completion(.failure(failureError))
                        }
                    }
                }
            )
            self.requestRegistry.start(task)
        }

        performDownload(attempt: 1)
    }

    private func ensureBackupDirectory(
        baseURLString: String,
        username: String,
        password: String,
        allowsCellularAccess: Bool = true,
        completion: @escaping @Sendable (Result<Void, Error>) -> Void
    ) {
        guard let url = URL(string: Self.backupDirectoryURLString(from: baseURLString)) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        let generation = requestRegistry.currentGeneration
        let header = authHeader(username: username, password: password)
        var mutableRequest = Self.makeRequest(
            url: url,
            method: "PROPFIND",
            authHeader: header,
            allowsCellularAccess: allowsCellularAccess
        )
        mutableRequest.setValue("0", forHTTPHeaderField: "Depth")
        let request = mutableRequest
        let activeSession = self.session(allowsCellularAccess: allowsCellularAccess)

        @Sendable func performCheck(attempt: Int) {
            guard self.requestRegistry.canContinue(generation: generation) else {
                completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                return
            }
            self.requestRegistry.start(activeSession.dataTask(with: request) { _, response, error in
                if let error {
                    let failure = WebDAVError.networkError(error)
                    if attempt < Self.maxMetadataAttempts,
                       Self.isRetryableError(failure),
                       self.requestRegistry.canContinue(generation: generation) {
                        self.requestRegistry.scheduleRetry(
                            after: 0.8 * Double(attempt),
                            generation: generation,
                            execute: { performCheck(attempt: attempt + 1) },
                            onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                        )
                    } else {
                        completion(.failure(failure))
                    }
                    return
                }
                guard let httpResponse = response as? HTTPURLResponse else {
                    completion(.failure(WebDAVError.xmlParsingFailed))
                    return
                }
                if httpResponse.statusCode == 401 {
                    completion(.failure(WebDAVError.unauthorized))
                    return
                }
                if (200..<300).contains(httpResponse.statusCode) || httpResponse.statusCode == 207 {
                    completion(.success(()))
                    return
                }
                if httpResponse.statusCode != 404 {
                    let failure = WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "备份目录检查失败")
                    if attempt < Self.maxMetadataAttempts,
                       Self.isRetryableError(failure),
                       self.requestRegistry.canContinue(generation: generation) {
                        self.requestRegistry.scheduleRetry(
                            after: 0.8 * Double(attempt),
                            generation: generation,
                            execute: { performCheck(attempt: attempt + 1) },
                            onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                        )
                    } else {
                        completion(.failure(failure))
                    }
                    return
                }

                let mkcolRequest = Self.makeRequest(
                    url: url,
                    method: "MKCOL",
                    authHeader: header,
                    allowsCellularAccess: allowsCellularAccess
                )
                self.requestRegistry.start(activeSession.dataTask(with: mkcolRequest) { _, mkcolResponse, mkcolError in
                    if let mkcolError {
                        completion(.failure(WebDAVError.networkError(mkcolError)))
                        return
                    }
                    guard let mkcolHTTPResponse = mkcolResponse as? HTTPURLResponse,
                          (200..<300).contains(mkcolHTTPResponse.statusCode) || mkcolHTTPResponse.statusCode == 405 else {
                        completion(.failure(WebDAVError.httpError(statusCode: (mkcolResponse as? HTTPURLResponse)?.statusCode ?? 0, message: "备份目录创建失败")))
                        return
                    }
                    completion(.success(()))
                })
            })
        }

        performCheck(attempt: 1)
    }

    private func authHeader(username: String, password: String) -> String {
        let authString = "\(username):\(password)"
        let authData = authString.data(using: .utf8) ?? Data()
        return "Basic \(authData.base64EncodedString())"
    }

    private static func backupDirectoryURLString(from baseURLString: String) -> String {
        "\(sanitizeBaseURL(baseURLString))/\(backupDirectoryName)/"
    }

    private static func backupFileURLString(baseURLString: String, filename: String) -> String {
        "\(backupDirectoryURLString(from: baseURLString))\(encodedPathSegment(filename))"
    }

    private static func sanitizeBaseURL(_ value: String) -> String {
        var clean = value.trimmingCharacters(in: .whitespacesAndNewlines)
        while clean.hasSuffix("/") {
            clean.removeLast()
        }
        let suffix = "/\(backupDirectoryName)"
        if clean.hasSuffix(suffix) {
            clean.removeLast(suffix.count)
        }
        return clean
    }

    private static func encodedPathSegment(_ value: String) -> String {
        var allowed = CharacterSet.urlPathAllowed
        allowed.remove(charactersIn: "/?#[]@!$&'()*+,;=:")
        return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
    }

    public static func parseHTTPDate(_ value: String) -> Date? {
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        if let syncDate = SyncTimestamp.date(from: trimmed) {
            return syncDate
        }
        let formats = [
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy"
        ]
        for format in formats {
            let formatter = DateFormatter()
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone(secondsFromGMT: 0)
            formatter.dateFormat = format
            if let date = formatter.date(from: trimmed) {
                return date
            }
        }
        return nil
    }
}

private final class WebDAVDirectoryParser: NSObject, XMLParserDelegate {
    private let data: Data
    private var files: [WebDAVBackupFile] = []
    private var inResponse = false
    private var currentText = ""
    private var href = ""
    private var size: Int64 = 0
    private var lastModified = ""

    init(data: Data) {
        self.data = data
    }

    func parse() -> [WebDAVBackupFile] {
        let parser = XMLParser(data: data)
        parser.delegate = self
        return parser.parse() ? files : []
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        let normalizedName = localName(elementName)
        currentText = ""
        if normalizedName == "response" {
            inResponse = true
            href = ""
            size = 0
            lastModified = ""
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        guard inResponse else { return }
        currentText += string
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let normalizedName = localName(elementName)
        let text = currentText.trimmingCharacters(in: .whitespacesAndNewlines)
        switch normalizedName {
        case "href":
            href = text.removingPercentEncoding ?? text
        case "getcontentlength":
            size = Int64(text) ?? 0
        case "getlastmodified":
            lastModified = text
        case "response":
            if let filename = href.split(separator: "/").last.map(String.init),
               filename.hasSuffix(".json") {
                files.append(WebDAVBackupFile(filename: filename, size: size, lastModified: lastModified))
            }
            inResponse = false
        default:
            break
        }
        currentText = ""
    }

    private func localName(_ name: String) -> String {
        let lowercased = name.lowercased()
        if let suffix = lowercased.split(separator: ":").last {
            return String(suffix)
        }
        return lowercased
    }
}
