import Foundation

private final class TransferSessionDelegate: NSObject, URLSessionDownloadDelegate, URLSessionTaskDelegate, @unchecked Sendable {
    private struct DownloadHandlers {
        let onProgress: ((Int64) -> Void)?
        let onComplete: (Result<(Data, URLResponse?), Error>) -> Void
        var lastBytesWritten: Int64 = 0
    }

    private let lock = NSLock()
    private var downloadHandlers: [Int: DownloadHandlers] = [:]
    private var uploadProgressHandlers: [Int: (Int64) -> Void] = [:]

    func registerDownload(
        taskID: Int,
        onProgress: ((Int64) -> Void)?,
        onComplete: @escaping (Result<(Data, URLResponse?), Error>) -> Void
    ) {
        lock.lock()
        downloadHandlers[taskID] = DownloadHandlers(onProgress: onProgress, onComplete: onComplete)
        lock.unlock()
    }

    func registerUploadProgress(taskID: Int, onProgress: @escaping (Int64) -> Void) {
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

public struct WebDAVBackupFile: Identifiable, Hashable {
    public var id: String { filename }
    public var filename: String
    public var size: Int64
    public var lastModified: String

    public var lastModifiedDate: Date? {
        WebDAVClient.parseHTTPDate(lastModified)
    }
}

public struct WebDAVConfig: Codable {
    public var url: String
    public var username: String
    
    public init(url: String, username: String) {
        self.url = url
        self.username = username
    }
}

public enum WebDAVError: Error, LocalizedError {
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

public class WebDAVClient {
    public static let shared = WebDAVClient()
    private static let backupDirectoryName = "credit-card-backup"
    /// 单次无新数据到达的读写空闲超时；在代理或 QUIC 卡死时快速触发重试，同时不限制持续传输的大文件总耗时。
    private static let requestIdleTimeout: TimeInterval = 40
    private static let transferResourceTimeout: TimeInterval = 3600
    private static let maxDownloadAttempts = 3
    private static let maxMetadataAttempts = 3
    private static let maxUploadAttempts = 2

    private let requestRegistry = WebDAVRequestRegistry()
    private let sessionDelegate = TransferSessionDelegate()
    /// 复用同一个临时 URLSession 承载元数据与大文件传输，既可复用已建立的 HTTP/2 连接，也能保留 CFNetwork 的 QUIC 降级记忆。
    private let sharedSession: URLSession

    public func cancelRequests() { requestRegistry.cancelAll() }
    public func setSuspended(_ value: Bool) { requestRegistry.setSuspended(value) }

    private init() {
        self.sharedSession = URLSession(
            configuration: Self.sharedSessionConfiguration(),
            delegate: sessionDelegate,
            delegateQueue: nil
        )
    }

    private static func sharedSessionConfiguration() -> URLSessionConfiguration {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.urlCache = nil
        configuration.httpShouldSetCookies = false
        configuration.httpCookieStorage = nil
        configuration.urlCredentialStorage = nil
        configuration.timeoutIntervalForRequest = requestIdleTimeout
        configuration.timeoutIntervalForResource = transferResourceTimeout
        configuration.httpMaximumConnectionsPerHost = 4
        configuration.waitsForConnectivity = true
        return configuration
    }

    private static func makeRequest(url: URL, method: String, authHeader: String) -> URLRequest {
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.timeoutInterval = requestIdleTimeout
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

    public static func parseHTTPDate(_ value: String) -> Date? {
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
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
    
    /// 加载当前的 WebDAV 配置
    public func loadConfig() -> WebDAVConfig? {
        guard let url = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username") else {
            return nil
        }
        return WebDAVConfig(url: url, username: username)
    }
    
    /// 保存 WebDAV 配置至本地加密凭证及偏好设置
    public func saveConfig(url: String, username: String, password: String) -> Result<Void, Error> {
        guard let cleanURL = Self.validatedBaseURLString(url) else {
            return .failure(WebDAVError.invalidURL)
        }
        
        if case .failure(let error) = KeychainManager.save(key: "webdav_username", value: username) { return .failure(error) }
        if case .failure(let error) = KeychainManager.save(key: "webdav_password", value: password) { return .failure(error) }
        UserDefaults.standard.set(cleanURL, forKey: "webdav_url")
        
        return .success(())
    }
    
    /// 测试 WebDAV 连接（发送 PROPFIND 请求）
    public func testConnection(completion: @escaping (Result<Void, Error>) -> Void) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        
        let backupDirURL = Self.backupDirectoryURLString(from: urlStr)
        guard let url = URL(string: backupDirURL) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        
        // 尝试自动创建 credit-card-backup 文件夹
        createDirectoryIfNeeded(at: backupDirURL) { result in
            switch result {
            case .success:
                let authString = "\(username):\(password)"
                guard let authData = authString.data(using: .utf8) else {
                    completion(.failure(WebDAVError.xmlParsingFailed))
                    return
                }
                let authHeader = "Basic \(authData.base64EncodedString())"
                var request = Self.makeRequest(url: url, method: "PROPFIND", authHeader: authHeader)
                request.setValue("0", forHTTPHeaderField: "Depth")

                let task = self.sharedSession.dataTask(with: request) { _, response, error in
                    if let error = error {
                        completion(.failure(WebDAVError.networkError(error)))
                        return
                    }
                    
                    guard let httpResponse = response as? HTTPURLResponse else {
                        completion(.failure(WebDAVError.xmlParsingFailed))
                        return
                    }
                    
                    if httpResponse.statusCode == 401 {
                        completion(.failure(WebDAVError.unauthorized))
                    } else if httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 {
                        completion(.success(()))
                    } else {
                        completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "连接测试失败")))
                    }
                }
                self.requestRegistry.start(task)
                
            case .failure(let error):
                completion(.failure(error))
            }
        }
    }
    
    /// 上传加密备份文件
    public func uploadBackup(
        filename: String,
        cipherText: String,
        onProgress: ((Int64) -> Void)? = nil,
        completion: @escaping (Result<Void, Error>) -> Void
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
        
        guard let url = backupFileURL(baseURLString: urlStr, filename: filename) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }

        let generation = requestRegistry.currentGeneration
        let backupDirURL = Self.backupDirectoryURLString(from: urlStr)
        createDirectoryIfNeeded(at: backupDirURL) { dirResult in
            switch dirResult {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                let authHeader = "Basic \("\(username):\(password)".data(using: .utf8)!.base64EncodedString())"
                var request = Self.makeRequest(url: url, method: "PUT", authHeader: authHeader)
                request.setValue("application/json", forHTTPHeaderField: "Content-Type")

                func performUpload(attempt: Int) {
                    guard self.requestRegistry.canContinue(generation: generation) else {
                        completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                        return
                    }
                    let taskIDBox = AtomicBytesCounter()
                    let task = self.sharedSession.uploadTask(with: request, from: data) { _, response, error in
                        let taskID = Int(taskIDBox.add(0))
                        if taskID != 0 {
                            self.sessionDelegate.unregisterUploadProgress(taskID: taskID)
                        }
                        let result: Result<Void, Error>
                        if let error = error {
                            result = .failure(WebDAVError.networkError(error))
                        } else if let httpResponse = response as? HTTPURLResponse {
                            if httpResponse.statusCode == 401 {
                                result = .failure(WebDAVError.unauthorized)
                            } else if httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 {
                                result = .success(())
                            } else {
                                result = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "上传失败"))
                            }
                        } else {
                            result = .failure(WebDAVError.xmlParsingFailed)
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
        }
    }
    
    /// 列出远端备份目录下的所有 JSON 文件
    public func getBackupList(completion: @escaping (Result<[WebDAVBackupFile], Error>) -> Void) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        
        let backupDirURL = Self.backupDirectoryURLString(from: urlStr)
        guard let url = URL(string: backupDirURL) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }

        let generation = requestRegistry.currentGeneration
        createDirectoryIfNeeded(at: backupDirURL) { dirResult in
            switch dirResult {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                let authHeader = "Basic \("\(username):\(password)".data(using: .utf8)!.base64EncodedString())"
                var request = Self.makeRequest(url: url, method: "PROPFIND", authHeader: authHeader)
                request.setValue("1", forHTTPHeaderField: "Depth")

                func performList(attempt: Int) {
                    guard self.requestRegistry.canContinue(generation: generation) else {
                        completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                        return
                    }
                    let task = self.sharedSession.dataTask(with: request) { data, response, error in
                        let outcome: Result<[WebDAVBackupFile], Error>
                        if let error = error {
                            outcome = .failure(WebDAVError.networkError(error))
                        } else if let httpResponse = response as? HTTPURLResponse, let data = data {
                            if httpResponse.statusCode == 401 {
                                outcome = .failure(WebDAVError.unauthorized)
                            } else if httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 {
                                let parser = XMLParser(data: data)
                                let webdavParser = WebDAVXMLParser()
                                parser.delegate = webdavParser
                                if parser.parse() {
                                    let sortedList = webdavParser.files.sorted { f1, f2 in
                                        let leftDate = f1.lastModifiedDate ?? .distantPast
                                        let rightDate = f2.lastModifiedDate ?? .distantPast
                                        if leftDate != rightDate {
                                            return leftDate > rightDate
                                        }
                                        return f1.filename > f2.filename
                                    }
                                    outcome = .success(sortedList)
                                } else {
                                    outcome = .failure(WebDAVError.xmlParsingFailed)
                                }
                            } else {
                                outcome = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "拉取备份列表失败"))
                            }
                        } else {
                            outcome = .failure(WebDAVError.xmlParsingFailed)
                        }

                        switch outcome {
                        case .success(let list):
                            completion(.success(list))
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
                    }
                    self.requestRegistry.start(task)
                }

                performList(attempt: 1)
            }
        }
    }
    
    /// 下载加密备份内容
    public func downloadBackup(
        filename: String,
        onProgress: ((Int64) -> Void)? = nil,
        completion: @escaping (Result<String, Error>) -> Void
    ) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        
        guard let url = backupFileURL(baseURLString: urlStr, filename: filename) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        
        let generation = requestRegistry.currentGeneration
        let authHeader = "Basic \("\(username):\(password)".data(using: .utf8)!.base64EncodedString())"
        let request = Self.makeRequest(url: url, method: "GET", authHeader: authHeader)
        let peakBytes = AtomicPeakBytesBox()

        func performDownload(attempt: Int) {
            guard self.requestRegistry.canContinue(generation: generation) else {
                completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                return
            }
            let attemptWritten = AtomicBytesCounter()
            let task = self.sharedSession.downloadTask(with: request)
            self.sessionDelegate.registerDownload(
                taskID: task.taskIdentifier,
                onProgress: onProgress.map { callback in
                    { delta in
                        let total = attemptWritten.add(delta)
                        let netDelta = peakBytes.delta(forAttemptTotal: total)
                        if netDelta > 0 {
                            callback(netDelta)
                        }
                    }
                },
                onComplete: { downloadResult in
                    let outcome: Result<String, Error>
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
                        } else if httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 {
                            if let cipherText = String(data: data, encoding: .utf8) {
                                outcome = .success(cipherText)
                            } else {
                                outcome = .failure(WebDAVError.xmlParsingFailed)
                            }
                        } else {
                            outcome = .failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "下载失败"))
                        }
                    }

                    switch outcome {
                    case .success(let cipherText):
                        completion(.success(cipherText))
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
    
    /// 删除云端备份文件
    public func deleteBackup(filename: String, completion: @escaping (Result<Void, Error>) -> Void) {
        guard let urlStr = UserDefaults.standard.string(forKey: "webdav_url"),
              let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        
        guard let url = backupFileURL(baseURLString: urlStr, filename: filename) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        
        let authHeader = "Basic \("\(username):\(password)".data(using: .utf8)!.base64EncodedString())"
        let request = Self.makeRequest(url: url, method: "DELETE", authHeader: authHeader)

        let task = self.sharedSession.dataTask(with: request) { _, response, error in
            if let error = error {
                completion(.failure(WebDAVError.networkError(error)))
                return
            }
            
            guard let httpResponse = response as? HTTPURLResponse else {
                completion(.failure(WebDAVError.xmlParsingFailed))
                return
            }
            
            if httpResponse.statusCode == 401 {
                completion(.failure(WebDAVError.unauthorized))
            } else if (200..<300).contains(httpResponse.statusCode) || httpResponse.statusCode == 404 {
                completion(.success(()))
            } else {
                completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "删除失败")))
            }
        }
        self.requestRegistry.start(task)
    }
    
    /// 如果云端 credit-card-backup 文件夹不存在，自动发送 MKCOL 创建之
    private func createDirectoryIfNeeded(at directoryURLString: String, completion: @escaping (Result<Void, Error>) -> Void) {
        guard let username = KeychainManager.load(key: "webdav_username"),
              let password = KeychainManager.load(key: "webdav_password") else {
            completion(.failure(WebDAVError.notConfigured))
            return
        }
        
        guard let url = URL(string: directoryURLString) else {
            completion(.failure(WebDAVError.invalidURL))
            return
        }
        
        let generation = requestRegistry.currentGeneration
        let authHeader = "Basic \("\(username):\(password)".data(using: .utf8)!.base64EncodedString())"
        var sniffRequest = Self.makeRequest(url: url, method: "PROPFIND", authHeader: authHeader)
        sniffRequest.setValue("0", forHTTPHeaderField: "Depth")

        func performSniff(attempt: Int) {
            guard self.requestRegistry.canContinue(generation: generation) else {
                completion(.failure(WebDAVError.networkError(URLError(.cancelled))))
                return
            }
            let task = self.sharedSession.dataTask(with: sniffRequest) { _, response, error in
                if let error = error {
                    let failure = WebDAVError.networkError(error)
                    if attempt < Self.maxMetadataAttempts,
                       Self.isRetryableError(failure),
                       self.requestRegistry.canContinue(generation: generation) {
                        self.requestRegistry.scheduleRetry(
                            after: 0.8 * Double(attempt),
                            generation: generation,
                            execute: { performSniff(attempt: attempt + 1) },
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

                guard httpResponse.statusCode == 404 else {
                    let failure = WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "备份目录检查失败")
                    if attempt < Self.maxMetadataAttempts,
                       Self.isRetryableError(failure),
                       self.requestRegistry.canContinue(generation: generation) {
                        self.requestRegistry.scheduleRetry(
                            after: 0.8 * Double(attempt),
                            generation: generation,
                            execute: { performSniff(attempt: attempt + 1) },
                            onCancelled: { completion(.failure(WebDAVError.networkError(URLError(.cancelled)))) }
                        )
                    } else {
                        completion(.failure(failure))
                    }
                    return
                }

                // 2. 目录缺失 (404)，发送 MKCOL 创建目录
                let mkcolRequest = Self.makeRequest(url: url, method: "MKCOL", authHeader: authHeader)
                let mkcolTask = self.sharedSession.dataTask(with: mkcolRequest) { _, mkcolResponse, mkcolError in
                    if let mkcolError = mkcolError {
                        completion(.failure(WebDAVError.networkError(mkcolError)))
                        return
                    }

                    guard let mkcolRes = mkcolResponse as? HTTPURLResponse else {
                        completion(.failure(WebDAVError.xmlParsingFailed))
                        return
                    }

                    if (200..<300).contains(mkcolRes.statusCode) || mkcolRes.statusCode == 405 {
                        completion(.success(()))
                    } else if mkcolRes.statusCode == 401 {
                        completion(.failure(WebDAVError.unauthorized))
                    } else {
                        completion(.failure(WebDAVError.httpError(statusCode: mkcolRes.statusCode, message: "无法在云端创建备份目录")))
                    }
                }
                self.requestRegistry.start(mkcolTask)
            }
            self.requestRegistry.start(task)
        }

        performSniff(attempt: 1)
    }

    private static func backupDirectoryURLString(from baseURLString: String) -> String {
        "\(sanitizeBaseURL(baseURLString))/\(backupDirectoryName)/"
    }

    private func backupFileURL(baseURLString: String, filename: String) -> URL? {
        guard let baseURL = URL(string: Self.sanitizeBaseURL(baseURLString) + "/") else {
            return nil
        }
        return baseURL
            .appendingPathComponent(Self.backupDirectoryName, isDirectory: true)
            .appendingPathComponent(filename, isDirectory: false)
    }
}

// ==========================================
// 💡 WebDAV XML 解析器 (WebDAVXMLParser)
// ==========================================
internal class WebDAVXMLParser: NSObject, XMLParserDelegate {
    var files: [WebDAVBackupFile] = []
    
    private var currentElement = ""
    private var currentText = ""
    private var currentHref = ""
    private var currentLastModified = ""
    private var currentSizeStr = ""
    
    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String : String] = [:]) {
        currentElement = elementName.lowercased()
        currentText = ""
        if currentElement.hasSuffix("response") {
            currentHref = ""
            currentLastModified = ""
            currentSizeStr = ""
        }
    }
    
    func parser(_ parser: XMLParser, foundCharacters string: String) {
        currentText += string
    }
    
    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let endElement = elementName.lowercased()
        let trimmed = currentText.trimmingCharacters(in: .whitespacesAndNewlines)

        if endElement.hasSuffix("href") {
            currentHref = trimmed
        } else if endElement.hasSuffix("getlastmodified") {
            currentLastModified = trimmed
        } else if endElement.hasSuffix("getcontentlength") {
            currentSizeStr = trimmed
        } else if endElement.hasSuffix("response") {
            let decodedHref = currentHref.removingPercentEncoding ?? currentHref
            if decodedHref.hasSuffix(".json") {
                let nsString = decodedHref as NSString
                let filename = nsString.lastPathComponent
                let size = Int64(currentSizeStr) ?? 0
                let file = WebDAVBackupFile(filename: filename, size: size, lastModified: currentLastModified)
                files.append(file)
            }
        }
        currentText = ""
        currentElement = ""
    }
}
