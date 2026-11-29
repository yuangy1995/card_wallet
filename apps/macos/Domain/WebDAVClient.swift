import Foundation

private final class ProgressBox: @unchecked Sendable {
    var value: Int64 = 0
    init(value: Int64 = 0) {
        self.value = value
    }
}

private final class UploadProgressDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    private let onProgress: (Int64) -> Void

    init(onProgress: @escaping (Int64) -> Void) {
        self.onProgress = onProgress
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didSendBodyData bytesSent: Int64,
        totalBytesSent: Int64,
        totalBytesExpectedToSend: Int64
    ) {
        onProgress(totalBytesSent)
    }
}

private final class DownloadProgressDelegate: NSObject, URLSessionDownloadDelegate, @unchecked Sendable {
    private let onProgress: (Int64) -> Void
    private let onFinish: (URL?, URLResponse?, Error?, URLSession) -> Void
    private let lastBytesWritten = ProgressBox()

    init(
        onProgress: @escaping (Int64) -> Void,
        onFinish: @escaping (URL?, URLResponse?, Error?, URLSession) -> Void
    ) {
        self.onProgress = onProgress
        self.onFinish = onFinish
    }

    func urlSession(
        _ session: URLSession,
        downloadTask: URLSessionDownloadTask,
        didWriteData bytesWritten: Int64,
        totalBytesWritten: Int64,
        totalBytesExpectedToWrite: Int64
    ) {
        let delta = totalBytesWritten - lastBytesWritten.value
        lastBytesWritten.value = totalBytesWritten
        if delta > 0 {
            onProgress(delta)
        }
    }

    func urlSession(
        _ session: URLSession,
        downloadTask: URLSessionDownloadTask,
        didFinishDownloadingTo location: URL
    ) {
        onFinish(location, downloadTask.response, nil, session)
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didCompleteWithError error: Error?
    ) {
        if let error {
            onFinish(nil, task.response, error, session)
        }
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
    private static let transferTimeout: TimeInterval = 300
    private static let transferResourceTimeout: TimeInterval = 3600
    
    private let requestRegistry = WebDAVRequestRegistry()
    private let metadataSession: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.urlCache = nil
        configuration.httpShouldSetCookies = false
        configuration.httpCookieStorage = nil
        return URLSession(configuration: configuration)
    }()
    public func cancelRequests() { requestRegistry.cancelAll() }
    public func setSuspended(_ value: Bool) { requestRegistry.setSuspended(value) }
    private init() {}

    private static func transferSessionConfiguration() -> URLSessionConfiguration {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.urlCache = nil
        configuration.httpShouldSetCookies = false
        configuration.httpCookieStorage = nil
        configuration.timeoutIntervalForRequest = transferTimeout
        configuration.timeoutIntervalForResource = transferResourceTimeout
        configuration.waitsForConnectivity = true
        return configuration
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
                // 发送一个 Depth 为 0 的 PROPFIND 请求进行连通性测试
                var request = URLRequest(url: url)
                request.httpMethod = "PROPFIND"
                request.setValue("0", forHTTPHeaderField: "Depth")
                
                let authString = "\(username):\(password)"
                guard let authData = authString.data(using: .utf8) else {
                    completion(.failure(WebDAVError.xmlParsingFailed))
                    return
                }
                let base64Auth = authData.base64EncodedString()
                request.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")
                
                let task = self.metadataSession.dataTask(with: request) { _, response, error in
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

        let backupDirURL = Self.backupDirectoryURLString(from: urlStr)
        createDirectoryIfNeeded(at: backupDirURL) { dirResult in
            switch dirResult {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                var request = URLRequest(url: url)
                request.httpMethod = "PUT"
                request.timeoutInterval = Self.transferTimeout
                request.setValue("application/json", forHTTPHeaderField: "Content-Type")
                
                let authString = "\(username):\(password)"
                let base64Auth = authString.data(using: .utf8)!.base64EncodedString()
                request.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")

                let completionHandler: (Data?, URLResponse?, Error?) -> Void = { _, response, error in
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
                        completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "上传失败")))
                    }
                }

                if let onProgress {
                    let delegate = UploadProgressDelegate(onProgress: onProgress)
                    let session = URLSession(configuration: Self.transferSessionConfiguration(), delegate: delegate, delegateQueue: nil)
                    let task = session.uploadTask(with: request, from: data) { data, response, error in
                        session.finishTasksAndInvalidate()
                        completionHandler(data, response, error)
                    }
                    self.requestRegistry.start(task)
                } else {
                    request.httpBody = data
                    let session = URLSession(configuration: Self.transferSessionConfiguration())
                    let task = session.dataTask(with: request) { data, response, error in
                        session.finishTasksAndInvalidate()
                        completionHandler(data, response, error)
                    }
                    self.requestRegistry.start(task)
                }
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

        createDirectoryIfNeeded(at: backupDirURL) { dirResult in
            switch dirResult {
            case .failure(let error):
                completion(.failure(error))
            case .success:
                var request = URLRequest(url: url)
                request.httpMethod = "PROPFIND"
                request.setValue("1", forHTTPHeaderField: "Depth")
                
                let authString = "\(username):\(password)"
                let base64Auth = authString.data(using: .utf8)!.base64EncodedString()
                request.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")
                
                let task = self.metadataSession.dataTask(with: request) { data, response, error in
                    if let error = error {
                        completion(.failure(WebDAVError.networkError(error)))
                        return
                    }
                    
                    guard let httpResponse = response as? HTTPURLResponse, let data = data else {
                        completion(.failure(WebDAVError.xmlParsingFailed))
                        return
                    }
                    
                    if httpResponse.statusCode == 401 {
                        completion(.failure(WebDAVError.unauthorized))
                        return
                    }
                    
                    guard httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 else {
                        completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "拉取备份列表失败")))
                        return
                    }
                    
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
                        completion(.success(sortedList))
                    } else {
                        completion(.failure(WebDAVError.xmlParsingFailed))
                    }
                }
                self.requestRegistry.start(task)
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
        
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = Self.transferTimeout
        
        let authString = "\(username):\(password)"
        let base64Auth = authString.data(using: .utf8)!.base64EncodedString()
        request.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")

        let handleResponse: (Data?, URLResponse?, Error?) -> Void = { data, response, error in
            if let error = error {
                completion(.failure(WebDAVError.networkError(error)))
                return
            }
            
            guard let httpResponse = response as? HTTPURLResponse, let data = data else {
                completion(.failure(WebDAVError.xmlParsingFailed))
                return
            }
            
            if httpResponse.statusCode == 401 {
                completion(.failure(WebDAVError.unauthorized))
            } else if httpResponse.statusCode >= 200 && httpResponse.statusCode < 300 {
                if let cipherText = String(data: data, encoding: .utf8) {
                    completion(.success(cipherText))
                } else {
                    completion(.failure(WebDAVError.xmlParsingFailed))
                }
            } else {
                completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "下载失败")))
            }
        }

        if let onProgress {
            let delegate = DownloadProgressDelegate(
                onProgress: onProgress,
                onFinish: { location, response, error, session in
                    session.finishTasksAndInvalidate()
                    if let error {
                        handleResponse(nil, response, error)
                        return
                    }
                    guard let location else {
                        handleResponse(nil, response, WebDAVError.xmlParsingFailed)
                        return
                    }
                    do {
                        let data = try Data(contentsOf: location)
                        handleResponse(data, response, nil)
                    } catch {
                        handleResponse(nil, response, error)
                    }
                }
            )
            let session = URLSession(configuration: Self.transferSessionConfiguration(), delegate: delegate, delegateQueue: nil)
            let task = session.downloadTask(with: request)
            self.requestRegistry.start(task)
        } else {
            let session = URLSession(configuration: Self.transferSessionConfiguration())
            let task = session.dataTask(with: request) { data, response, error in
                session.finishTasksAndInvalidate()
                handleResponse(data, response, error)
            }
            self.requestRegistry.start(task)
        }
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
        
        var request = URLRequest(url: url)
        request.httpMethod = "DELETE"
        
        let authString = "\(username):\(password)"
        let base64Auth = authString.data(using: .utf8)!.base64EncodedString()
        request.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")
        
        let task = self.metadataSession.dataTask(with: request) { _, response, error in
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
        
        // 1. 先用 PROPFIND 嗅探目录是否存在
        var sniffRequest = URLRequest(url: url)
        sniffRequest.httpMethod = "PROPFIND"
        sniffRequest.setValue("0", forHTTPHeaderField: "Depth")
        
        let authString = "\(username):\(password)"
        let base64Auth = authString.data(using: .utf8)!.base64EncodedString()
        sniffRequest.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")
        
        let task = self.metadataSession.dataTask(with: sniffRequest) { _, response, error in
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
                return
            }

            if (200..<300).contains(httpResponse.statusCode) || httpResponse.statusCode == 207 {
                completion(.success(()))
                return
            }

            guard httpResponse.statusCode == 404 else {
                completion(.failure(WebDAVError.httpError(statusCode: httpResponse.statusCode, message: "备份目录检查失败")))
                return
            }
            
            // 2. 目录缺失 (404)，发送 MKCOL 创建目录
            var mkcolRequest = URLRequest(url: url)
            mkcolRequest.httpMethod = "MKCOL"
            mkcolRequest.setValue("Basic \(base64Auth)", forHTTPHeaderField: "Authorization")
            
            let mkcolTask = self.metadataSession.dataTask(with: mkcolRequest) { _, mkcolResponse, mkcolError in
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
