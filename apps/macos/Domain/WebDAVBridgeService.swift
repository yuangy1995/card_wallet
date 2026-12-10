import Foundation
import SwiftUI

private final class ProgressBox: @unchecked Sendable {
    var value: Int64 = 0
}

private final class ProgressTimeBox: @unchecked Sendable {
    var value: TimeInterval = 0
}

public struct SyncFileProgress: Codable, Hashable {
    public var phase: String
    public var step: Int
    public var total: Int
    public var detail: String
    public var totalBytes: Int64?
    public var transferredBytes: Int64?

    public init(
        phase: String = "空闲",
        step: Int = 0,
        total: Int = 0,
        detail: String = "",
        totalBytes: Int64? = nil,
        transferredBytes: Int64? = nil
    ) {
        self.phase = phase
        self.step = step
        self.total = total
        self.detail = detail
        self.totalBytes = totalBytes
        self.transferredBytes = transferredBytes
    }
}

public struct SyncFieldChangeDetail: Codable, Hashable, Identifiable, Sendable {
    public var id: String { "\(label)-\(oldValue)-\(newValue)" }
    public var label: String
    public var oldValue: String
    public var newValue: String
}

public struct SyncCardChangeDetail: Codable, Hashable, Identifiable, Sendable {
    public var id: String { "\(kind)-\(cardId)" }
    public var kind: String
    public var cardId: String
    public var cardName: String
    public var fields: [SyncFieldChangeDetail]
}

public struct SyncHistoryEntry: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var startedAt: Date
    public var finishedAt: Date
    public var status: String
    public var message: String
    public var durationSeconds: TimeInterval
    public var uploadedFile: String?
    public var downloadedFiles: [String]
    public var localChanges: [SyncCardChangeDetail]
    public var remoteChanges: [SyncCardChangeDetail]
}

@MainActor
public final class WebDAVBridgeService: ObservableObject {
    public static let shared = WebDAVBridgeService()

    @Published public private(set) var statusDescription = "云同步还未设置"
    @Published public private(set) var lastConvergenceAt: Date?
    @Published public private(set) var isSyncing = false
    @Published public private(set) var syncElapsedSeconds: TimeInterval = 0
    @Published public private(set) var syncProgress = SyncFileProgress()
    @Published public private(set) var syncHistory: [SyncHistoryEntry] = []

    private var timer: Timer?
    private var elapsedTimer: Timer?
    private var syncStartedAt: Date?
    private var callbacks: WalletBridgeCallbacks?
    private let historyStorage = WalletStorageExecutor()
    private var historyAccess = LockScopedValue(true)
    private var historyLoadTask: Task<Void, Never>?
    private var historyWriteTask: Task<Void, Never>?
    private var pendingStartForce = false
    private var queuedForceUpload = false
    private var syncGeneration: UInt64 = 0
    private let syncPasswordKey = "webdav_sync_password_v4"
    private static let syncHistoryKey = "webdav_bridge_sync_history_v1"
    private nonisolated static let progressUIUpdateInterval: TimeInterval = 0.25
    private nonisolated static let concurrentSnapshotWindowSeconds: TimeInterval = 15 * 60
    private nonisolated static let maxConcurrentDownloads = 2

    enum SnapshotReadFailure: Error, Sendable {
        case download(Error)
        case decrypt
        case format
    }

    private struct PreparedWebDAVUpload {
        let snapshotID: String
        let filename: String
        let cipherText: String
        let uploadSize: Int64
    }

    public var isEnabled: Bool {
        bridgeEnabled()
    }

    private var historyAvailable = false
    private var revokeSyncValues: [() -> Void] = []
    private let readLock: @MainActor () -> Bool
    private let readHistory: @Sendable () throws -> [SyncHistoryEntry]
    private let bridgeEnabled: () -> Bool

    init(readLock: @escaping @MainActor () -> Bool = { AutoLockManager.shared.isLocked },
         readHistory: @escaping @Sendable () throws -> [SyncHistoryEntry] = {
             try LocalSyncHistory.read([SyncHistoryEntry].self, legacyKey: WebDAVBridgeService.syncHistoryKey) ?? []
         },
         bridgeEnabled: @escaping () -> Bool = {
             UserDefaults.standard.object(forKey: "enable_webdav_bridge") as? Bool ?? true
         }) {
        self.readLock = readLock
        self.readHistory = readHistory
        self.bridgeEnabled = bridgeEnabled
        // Do not decrypt history while constructing a singleton on the cold-start lock screen.
    }

    private func retainSyncValue<Value>(_ value: Value) -> LockScopedValue<Value> {
        let box = LockScopedValue(value)
        revokeSyncValues.append { box.invalidate() }
        return box
    }

    private func clearSyncValues() {
        revokeSyncValues.forEach { $0() }
        revokeSyncValues.removeAll()
    }

    public func suspendForLock() {
        stop()
        callbacks = nil
        historyAccess.invalidate()
        historyLoadTask?.cancel(); historyLoadTask = nil
        historyWriteTask?.cancel(); historyWriteTask = nil
        pendingStartForce = false
        syncHistory.removeAll()
        historyAvailable = false
        syncProgress = SyncFileProgress()
        statusDescription = "云同步还未设置"
        lastConvergenceAt = nil
        syncStartedAt = nil
        syncElapsedSeconds = 0
        // Deliberately do not save the empty in-memory history.
    }

    func configure(callbacks: WalletBridgeCallbacks) {
        guard !readLock() else { return }
        self.callbacks = callbacks
        if historyAccess.value == nil { historyAccess = LockScopedValue(true) }
        if historyAvailable {
            if isEnabled { start() }
            return
        }
        guard historyLoadTask == nil else { return }
        let access = historyAccess, reader = readHistory
        historyLoadTask = Task { [weak self] in
            guard let self else { return }
            let entries = try? await self.historyStorage.perform {
                guard access.value != nil else { throw CancellationError() }
                return try reader()
            }
            guard access.value != nil, !self.readLock(), self.callbacks != nil else { return }
            self.historyAvailable = entries != nil
            self.syncHistory = entries ?? []
            self.historyLoadTask = nil
            let force = self.pendingStartForce
            self.pendingStartForce = false
            if self.isEnabled { self.start(forceUpload: force) }
        }
    }

    func waitForHistory() async { await historyLoadTask?.value }

    public func setEnabled(_ enabled: Bool) {
        UserDefaults.standard.set(enabled, forKey: "enable_webdav_bridge")
        if enabled {
            start()
        } else {
            stop()
            statusDescription = "云端同步已关闭"
        }
    }

    public func start(forceUpload: Bool = false) {
        stop()
        guard isEnabled, !readLock(), callbacks != nil, historyLoadTask == nil else { return }
        let configuredInterval = UserDefaults.standard.double(forKey: "auto_check_interval")
        let interval = configuredInterval > 0 ? configuredInterval : 300
        timer = Timer.scheduledTimer(withTimeInterval: interval, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.synchronize(forceUpload: false) }
        }
        synchronize(forceUpload: forceUpload)
    }

    public func stop() {
        timer?.invalidate()
        timer = nil
        syncGeneration &+= 1
        clearSyncValues()
        WebDAVClient.shared.cancelRequests()
        queuedForceUpload = false
        if isSyncing { _ = finishSyncTiming() }
        isSyncing = false
    }

    public func synchronize(forceUpload: Bool) {
        guard isEnabled, !readLock(), callbacks != nil else { return }
        if historyLoadTask != nil { pendingStartForce = pendingStartForce || forceUpload; return }
        if isSyncing {
            if forceUpload {
                queuedForceUpload = true
                statusDescription = "当前修改会在本次同步结束后继续上传"
            }
            return
        }
        guard WebDAVClient.shared.loadConfig() != nil else {
            statusDescription = "云同步还未设置"
            return
        }
        guard loadSyncPassword() != nil else {
            statusDescription = "请先在 WebDAV 设置中填写同步密钥"
            return
        }
        isSyncing = true
        syncGeneration &+= 1
        let generation = syncGeneration
        startSyncTiming()
        updateProgress("读取云端", step: 1, total: 5, detail: "正在获取 WebDAV 同步文件列表")
        statusDescription = "正在检查云端同步数据..."
        WebDAVClient.shared.getBackupList { [weak self] result in
            DispatchQueue.main.async {
                guard let self, self.syncGeneration == generation, !self.readLock() else { return }
                switch result {
                case .failure(let error):
                    self.completeWithError("云端读取失败：\(error.localizedDescription)")
                case .success(let files):
                    self.downloadAndMerge(files: files, forceUpload: forceUpload)
                }
            }
        }
    }

    private func loadSyncPassword() -> String? {
        let value = KeychainManager.load(key: syncPasswordKey)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return value.isEmpty ? nil : value
    }

    private func downloadAndMerge(files: [WebDAVBackupFile], forceUpload: Bool) {
        let generation = syncGeneration
        guard let syncPassword = loadSyncPassword() else {
            completeWithError("请先在 WebDAV 设置中填写同步密钥")
            return
        }
        let automaticFiles = files
            .filter { $0.filename.contains("[SyncV4]") && $0.filename.contains("[自]") }
            .sorted {
                let leftDate = $0.lastModifiedDate ?? .distantPast
                let rightDate = $1.lastModifiedDate ?? .distantPast
                if leftDate != rightDate {
                    return leftDate > rightDate
                }
                return $0.filename > $1.filename
            }
        let recentFive = Array(automaticFiles.prefix(5))
        guard let ledger = readLedger() else {
            _ = finishSyncTiming()
            isSyncing = false
            return
        }
        let hasPendingUpload = ledger.pendingWebDAVUpload
        let newestFilename = automaticFiles.first?.filename ?? ""
        let startedAt = syncStartedAt ?? Date()
        guard !automaticFiles.isEmpty else {
            if forceUpload || hasPendingUpload {
                uploadConsolidatedSnapshot(records: callbacks?.records() ?? [], downloadedSnapshots: [], listedFiles: files)
            } else {
                let duration = finishSyncTiming()
                isSyncing = false
                statusDescription = "云端还没有新版同步文件，可点击“立即同步”用当前本机数据初始化云同步"
                updateProgress("等待初始化", step: 0, total: 0, detail: statusDescription)
                appendSyncHistory(
                    status: "warning",
                    message: "云端还没有同步文件",
                    startedAt: startedAt,
                    uploadedFile: nil,
                    downloadedFiles: [],
                    localChanges: [],
                    remoteChanges: [],
                    duration: duration
                )
                runQueuedForceUploadIfNeeded()
            }
            return
        }

        var processedFilenames = Set(ledger.processedWebDAVSnapshotFilenames)
        if let last = ledger.lastWebDAVSnapshotFilename, !last.isEmpty {
            processedFilenames.insert(last)
        }
        let hasLocalRecords = !ledger.records.isEmpty
        let unreadFiles = Self.selectSnapshotsToRead(
            recentAutomaticFiles: recentFive,
            hasLocalRecords: hasLocalRecords,
            lastSnapshotFilename: ledger.lastWebDAVSnapshotFilename,
            processedFilenames: processedFilenames
        )

        if !forceUpload, !hasPendingUpload, !newestFilename.isEmpty,
           (newestFilename == ledger.lastWebDAVSnapshotFilename || (hasLocalRecords && unreadFiles.isEmpty)) {
            let duration = finishSyncTiming()
            isSyncing = false
            lastConvergenceAt = Date()
            statusDescription = "云端文件未变化，已跳过下载解析"
            updateProgress("同步完成", step: 5, total: 5, detail: statusDescription)
            appendSyncHistory(
                status: "success",
                message: statusDescription,
                startedAt: startedAt,
                uploadedFile: nil,
                downloadedFiles: [],
                localChanges: [],
                remoteChanges: [],
                duration: duration
            )
            runQueuedForceUploadIfNeeded()
            return
        }

        // 本机有待上传修改且最近快照都已合并过时，直接上传合并后的新快照，避免重复下载解密历史快照。
        if unreadFiles.isEmpty && hasPendingUpload && !forceUpload {
            let localRecords = callbacks?.records() ?? []
            let localChanges = Self.recentLocalChanges(
                records: localRecords,
                since: Self.snapshotDate(fromFilename: ledger.lastWebDAVSnapshotFilename ?? "")
            )
            updateProgress("保存云端", step: 4, total: 5, detail: "正在上传合并后的加密快照")
            uploadConsolidatedSnapshot(
                records: localRecords,
                downloadedSnapshots: [],
                listedFiles: files,
                startedAt: startedAt,
                downloadedFiles: [],
                coveredFilenames: recentFive.map(\.filename),
                localChanges: localChanges,
                remoteChanges: []
            )
            return
        }

        // 手动触发立即同步且所有近期快照已处理时，仅抽检最新 1 份快照；否则只读取精简后的未处理快照。
        let filesToRead = unreadFiles.isEmpty ? Array(recentFive.prefix(1)) : unreadFiles
        let coveredFilenames = recentFive.map(\.filename)

        let totalBytes = filesToRead.reduce(Int64(0)) { $0 + max(0, $1.size) }
        let progressBox = ProgressBox()
        let progressTimeBox = ProgressTimeBox()
        let progressLock = NSLock()
        let reportDownloadProgress: (Int64, Bool) -> Void = { [weak self] delta, force in
            guard delta > 0 else { return }
            let now = Date().timeIntervalSinceReferenceDate
            progressLock.lock()
            progressBox.value = min(totalBytes, progressBox.value + delta)
            let currentBytes = progressBox.value
            let shouldReport = force ||
                currentBytes >= totalBytes ||
                now - progressTimeBox.value >= Self.progressUIUpdateInterval
            if shouldReport {
                progressTimeBox.value = now
            }
            progressLock.unlock()
            guard shouldReport else { return }
            DispatchQueue.main.async {
                guard let self, self.syncGeneration == generation, !self.readLock() else { return }
                self.updateProgress(
                    "读取文件",
                    step: 2,
                    total: 5,
                    detail: "正在下载并解密最近 \(filesToRead.count) 个同步快照",
                    totalBytes: totalBytes,
                    transferredBytes: currentBytes
                )
            }
        }

        updateProgress(
            "读取文件",
            step: 2,
            total: 5,
            detail: "正在下载并解密最近 \(filesToRead.count) 个同步快照",
            totalBytes: totalBytes,
            transferredBytes: 0
        )
        let group = DispatchGroup()
        // 外层哨兵确保在全部初始 worker 启动前 group.notify 不会提前触发。
        group.enter()
        let snapshotsBuffer = retainSyncValue([WebDAVSyncSnapshotV4]())
        let failuresBuffer = retainSyncValue([SnapshotReadFailure]())
        let passwordBuffer = retainSyncValue(syncPassword)
        let queueLock = NSLock()
        var nextFileIndex = 0

        func startNextDownload() {
            queueLock.lock()
            guard passwordBuffer.value != nil, nextFileIndex < filesToRead.count else {
                queueLock.unlock()
                return
            }
            let file = filesToRead[nextFileIndex]
            nextFileIndex += 1
            queueLock.unlock()

            group.enter()
            let fileProgressBox = ProgressBox()
            let fileProgressLock = NSLock()
            WebDAVClient.shared.downloadBackup(
                filename: file.filename,
                onProgress: { delta in
                    fileProgressLock.lock()
                    fileProgressBox.value += delta
                    fileProgressLock.unlock()
                    reportDownloadProgress(delta, false)
                }
            ) { result in
                // 先调度下一个文件（先 group.enter），再在后台队列解码并 leave 当前项，保证锁屏取消时计数完全平衡。
                startNextDownload()
                DispatchQueue.global(qos: .userInitiated).async {
                    defer { group.leave() }
                    guard let password = passwordBuffer.value else { return }
                    switch Self.decodeDownloadedSnapshot(result: result, password: password) {
                    case .success(let snapshot):
                        fileProgressLock.lock()
                        let remaining = file.size - fileProgressBox.value
                        fileProgressLock.unlock()
                        if remaining > 0 {
                            reportDownloadProgress(remaining, true)
                        }
                        snapshotsBuffer.update { $0.append(snapshot) }
                    case .failure(let failure):
                        failuresBuffer.update { $0.append(failure) }
                    }
                }
            }
        }

        let initialWorkers = min(Self.maxConcurrentDownloads, filesToRead.count)
        for _ in 0..<initialWorkers {
            startNextDownload()
        }
        group.leave()
        group.notify(queue: .main) { [weak self] in
            Task { @MainActor in
                guard let self, self.syncGeneration == generation, !self.readLock(),
                      let snapshots = snapshotsBuffer.value else { return }
                guard snapshots.count == filesToRead.count else {
                    let message = Self.errorMessage(for: failuresBuffer.value ?? [])
                    self.completeWithError(message)
                    return
                }
                self.updateProgress("合并数据", step: 3, total: 5, detail: "正在合并本机与云端修改")
                let localRecords = self.callbacks?.records() ?? []
                let remoteRecords = snapshots.flatMap(\.records)
                let applied = await self.callbacks?.merge(remoteRecords) ?? false
                guard self.syncGeneration == generation, !self.readLock() else { return }
                guard applied else {
                    self.completeWithError("未能保存卡片，请重试；已有数据没有被更改")
                    return
                }
                guard let ledger = self.readLedger() else {
                    _ = self.finishSyncTiming()
                    self.isSyncing = false
                    return
                }
                let after = self.callbacks?.records() ?? []
                let metadata = try? await self.historyStorage.perform {
                    let beforeCards = CardSyncMergeEngine.activeCards(from: localRecords)
                    let afterCards = CardSyncMergeEngine.activeCards(from: after)
                    return (Self.diffCards(before: beforeCards, after: afterCards),
                            Self.recentLocalChanges(records: localRecords, since: Self.snapshotDate(fromFilename: ledger.lastWebDAVSnapshotFilename ?? "")))
                }
                guard self.syncGeneration == generation, !self.readLock() else { return }
                let resolvedMetadata = metadata ?? ([], [])
                let currentRecords = self.callbacks?.records() ?? []
                let hasChange = currentRecords != localRecords
                let pending = self.readLedger()?.pendingWebDAVUpload ?? false
                if hasChange || pending || forceUpload {
                    self.updateProgress("保存云端", step: 4, total: 5, detail: "正在上传合并后的加密快照")
                    self.uploadConsolidatedSnapshot(
                        records: currentRecords, downloadedSnapshots: snapshots, listedFiles: files,
                        startedAt: startedAt, downloadedFiles: filesToRead.map(\.filename),
                        coveredFilenames: coveredFilenames,
                        localChanges: resolvedMetadata.1, remoteChanges: resolvedMetadata.0
                    )
                } else {
                    let ids = snapshots.map(\.snapshotId)
                    let saved = await self.callbacks?.update { candidate in
                        candidate.lastWebDAVSnapshotFilename = newestFilename
                        candidate.processedWebDAVSnapshotIDs.formUnion(ids)
                        candidate.recordProcessedFilenames(coveredFilenames + [newestFilename])
                    } ?? false
                    guard self.syncGeneration == generation, !self.readLock() else { return }
                    guard saved else { self.completeWithError("未能保存同步状态，请重试"); return }
                    let duration = self.finishSyncTiming()
                    self.isSyncing = false
                    self.statusDescription = "云端与本机已同步"
                    self.lastConvergenceAt = Date()
                    self.updateProgress("同步完成", step: 5, total: 5, detail: self.statusDescription)
                    self.appendSyncHistory(
                        status: "success", message: self.statusDescription, startedAt: startedAt,
                        uploadedFile: nil, downloadedFiles: filesToRead.map(\.filename),
                        localChanges: resolvedMetadata.1, remoteChanges: resolvedMetadata.0, duration: duration
                    )
                    self.runQueuedForceUploadIfNeeded()
                }
            }
        }
    }

    private struct UploadContext {
        let records: [CardSyncRecord]
        let snapshotIDs: [String]
        let listedFiles: [WebDAVBackupFile]
        let downloadedFiles: [String]
        let coveredFilenames: [String]
        let localChanges: [SyncCardChangeDetail]
        let remoteChanges: [SyncCardChangeDetail]
    }

    private func uploadConsolidatedSnapshot(
        records: [CardSyncRecord],
        downloadedSnapshots: [WebDAVSyncSnapshotV4],
        listedFiles: [WebDAVBackupFile],
        startedAt: Date? = nil,
        downloadedFiles: [String] = [],
        coveredFilenames: [String] = [],
        localChanges: [SyncCardChangeDetail] = [],
        remoteChanges: [SyncCardChangeDetail] = []
    ) {
        let generation = syncGeneration
        let syncStarted = startedAt ?? syncStartedAt ?? Date()
        guard let syncPassword = loadSyncPassword() else {
            completeWithError("请先在 WebDAV 设置中填写同步密钥")
            return
        }
        let context = retainSyncValue(UploadContext(
            records: records, snapshotIDs: downloadedSnapshots.map(\.snapshotId),
            listedFiles: listedFiles, downloadedFiles: downloadedFiles,
            coveredFilenames: coveredFilenames.isEmpty ? downloadedFiles : coveredFilenames,
            localChanges: localChanges, remoteChanges: remoteChanges
        ))
        let password = retainSyncValue(syncPassword)
        updateProgress("保存云端", step: 4, total: 5, detail: "正在准备加密同步快照", transferredBytes: 0)

        DispatchQueue.global(qos: .utility).async { [weak self] in
            // Only this bounded encoding operation holds a temporary copy; queued/network callbacks
            // retain revocable boxes and cannot keep card records alive after locking.
            let preparedUpload: PreparedWebDAVUpload?
            do {
                guard let input = context.value, let secret = password.value else { return }
                let snapshot = WebDAVSyncSnapshotV4(source: "macos", records: input.records)
                let data = try JSONEncoder().encode(snapshot)
                guard context.value != nil, let json = String(data: data, encoding: .utf8) else { return }
                let cipherText = try CryptoManager.encryptSyncEnvelopeV4(plainText: json, password: secret)
                guard context.value != nil else { return }
                let formatter = DateFormatter()
                formatter.locale = Locale(identifier: "en_US_POSIX")
                formatter.timeZone = TimeZone(secondsFromGMT: 0)
                formatter.dateFormat = "yyyy-MM-dd'T'HH-mm-ss-SSS'Z'"
                let filename = "\(formatter.string(from: Date()))---(\(CardSyncMergeEngine.activeCards(from: input.records).count))[SyncV4][Mac][自].json"
                preparedUpload = PreparedWebDAVUpload(
                    snapshotID: snapshot.snapshotId, filename: filename,
                    cipherText: cipherText, uploadSize: Int64(cipherText.utf8.count)
                )
            } catch { preparedUpload = nil }

            DispatchQueue.main.async {
                guard let self, self.syncGeneration == generation, !self.readLock(), context.value != nil else { return }
                guard let prepared = preparedUpload else {
                    self.completeWithError("同步数据准备失败")
                    return
                }
                self.uploadPreparedSnapshot(prepared, context: context, startedAt: syncStarted)
            }
        }
    }

    private func uploadPreparedSnapshot(
        _ prepared: PreparedWebDAVUpload,
        context: LockScopedValue<UploadContext>,
        startedAt syncStarted: Date
    ) {
        let generation = syncGeneration
        let uploadSize = prepared.uploadSize
        updateProgress("保存云端", step: 4, total: 5, detail: "正在上传合并后的加密快照",
                       totalBytes: uploadSize, transferredBytes: 0)
        let uploadProgressTimeBox = ProgressTimeBox()
        WebDAVClient.shared.uploadBackup(
            filename: prepared.filename,
            cipherText: prepared.cipherText,
            onProgress: { [weak self] bytesSent in
                let currentBytes = min(uploadSize, max(0, bytesSent))
                let now = Date().timeIntervalSinceReferenceDate
                guard currentBytes >= uploadSize || now - uploadProgressTimeBox.value >= Self.progressUIUpdateInterval else { return }
                uploadProgressTimeBox.value = now
                DispatchQueue.main.async {
                    guard let self, self.syncGeneration == generation, !self.readLock() else { return }
                    self.updateProgress("保存云端", step: 4, total: 5, detail: "正在上传合并后的加密快照",
                                        totalBytes: uploadSize, transferredBytes: currentBytes)
                }
            }
        ) { [weak self] result in
            Task { @MainActor in
                guard let self, self.syncGeneration == generation, !self.readLock(), let input = context.value else { return }
                switch result {
                case .failure(let error):
                    self.completeWithError("云端写入失败，将重试：\(error.localizedDescription)")
                case .success:
                    let saved = await self.callbacks?.update { candidate in
                        candidate.processedWebDAVSnapshotIDs.formUnion(input.snapshotIDs)
                        candidate.processedWebDAVSnapshotIDs.insert(prepared.snapshotID)
                        candidate.recordProcessedFilenames(input.coveredFilenames + [prepared.filename])
                        candidate.lastWebDAVSnapshotFilename = prepared.filename
                        candidate.pendingWebDAVUpload = CardSyncMergeEngine.merge([candidate.records]) != CardSyncMergeEngine.merge([input.records])
                    } ?? false
                    guard self.syncGeneration == generation, !self.readLock() else { return }
                    guard saved, let ledger = self.readLedger() else {
                        self.completeWithError("未能保存同步状态，请重试")
                        return
                    }
                    self.lastConvergenceAt = Date()
                    let duration = self.finishSyncTiming()
                    self.statusDescription = ledger.pendingWebDAVUpload ? "本机有新修改，正在继续同步" : "云端与本机已同步"
                    self.updateProgress("同步完成", step: 5, total: 5, detail: self.statusDescription,
                                        totalBytes: uploadSize, transferredBytes: uploadSize)
                    self.isSyncing = false
                    self.appendSyncHistory(
                        status: "success", message: self.statusDescription, startedAt: syncStarted,
                        uploadedFile: prepared.filename, downloadedFiles: input.downloadedFiles,
                        localChanges: input.localChanges, remoteChanges: input.remoteChanges, duration: duration
                    )
                    NotificationCenter.default.post(name: Notification.Name("CloudBackupsDidChange"), object: nil)
                    let knownMergedNames = Set(ledger.processedWebDAVSnapshotFilenames).union(input.downloadedFiles)
                    self.pruneAutomaticSnapshots(
                        from: input.listedFiles.filter { knownMergedNames.contains($0.filename) },
                        excluding: prepared.filename
                    )
                    self.runQueuedForceUploadIfNeeded()
                }
            }
        }
    }

    private func pruneAutomaticSnapshots(from files: [WebDAVBackupFile], excluding protectedFilename: String) {
        let otherAutomaticFiles = files
            .filter { $0.filename != protectedFilename && $0.filename.contains("[SyncV4]") && $0.filename.contains("[自]") }
            .sorted {
                let leftDate = $0.lastModifiedDate ?? .distantPast
                let rightDate = $1.lastModifiedDate ?? .distantPast
                if leftDate != rightDate {
                    return leftDate > rightDate
                }
                return $0.filename > $1.filename
            }
        guard otherAutomaticFiles.count > 4 else { return }
        otherAutomaticFiles.dropFirst(4).forEach { file in
            WebDAVClient.shared.deleteBackup(filename: file.filename) { _ in }
        }
    }

    private func readLedger() -> SyncLedger? {
        callbacks?.ledger()
    }

    private func completeWithError(_ message: String) {
        let startedAt = syncStartedAt ?? Date()
        let duration = finishSyncTiming()
        isSyncing = false
        queuedForceUpload = false
        statusDescription = message
        updateProgress("同步失败", step: 0, total: 0, detail: message)
        appendSyncHistory(
            status: "error",
            message: message,
            startedAt: startedAt,
            uploadedFile: nil,
            downloadedFiles: [],
            localChanges: [],
            remoteChanges: [],
            duration: duration
        )
    }

    private func updateProgress(
        _ phase: String,
        step: Int,
        total: Int,
        detail: String = "",
        totalBytes: Int64? = nil,
        transferredBytes: Int64? = nil
    ) {
        syncProgress = SyncFileProgress(
            phase: phase,
            step: step,
            total: total,
            detail: detail,
            totalBytes: totalBytes,
            transferredBytes: transferredBytes
        )
    }

    private func saveSyncHistory() {
        guard historyAvailable, !readLock() else { return }
        let value = syncHistory, access = historyAccess, previous = historyWriteTask
        historyWriteTask = Task { [weak self] in
            await previous?.value
            guard let self else { return }
            do {
                try await self.historyStorage.perform {
                    guard access.value != nil else { throw CancellationError() }
                    try LocalSyncHistory.write(value)
                }
            } catch { if access.value != nil { self.historyAvailable = false } }
        }
    }

    private func appendSyncHistory(
        status: String,
        message: String,
        startedAt: Date,
        uploadedFile: String?,
        downloadedFiles: [String],
        localChanges: [SyncCardChangeDetail],
        remoteChanges: [SyncCardChangeDetail],
        duration: TimeInterval
    ) {
        let finishedAt = Date()
        let entry = SyncHistoryEntry(
            id: UUID().uuidString,
            startedAt: startedAt,
            finishedAt: finishedAt,
            status: status,
            message: message,
            durationSeconds: max(0, duration),
            uploadedFile: uploadedFile,
            downloadedFiles: downloadedFiles,
            localChanges: Array(localChanges.prefix(30)),
            remoteChanges: Array(remoteChanges.prefix(30))
        )
        syncHistory = Array(([entry] + syncHistory).prefix(40))
        saveSyncHistory()
    }

    private nonisolated static func diffCards(before: [SharedCard], after: [SharedCard]) -> [SyncCardChangeDetail] {
        let beforeById = Dictionary(uniqueKeysWithValues: before.map { ($0.id, $0) })
        let afterById = Dictionary(uniqueKeysWithValues: after.map { ($0.id, $0) })
        let cardIds = Array(Set(beforeById.keys).union(afterById.keys)).sorted()

        return cardIds.compactMap { cardId in
            let oldCard = beforeById[cardId]
            let newCard = afterById[cardId]
            if oldCard == nil, let newCard {
                return buildCardChange(kind: "added", before: nil, after: newCard)
            }
            if let oldCard, newCard == nil {
                return buildCardChange(kind: "deleted", before: oldCard, after: nil)
            }
            if let oldCard, let newCard {
                return buildCardChange(kind: "modified", before: oldCard, after: newCard)
            }
            return nil
        }
    }

    private nonisolated static func recentLocalChanges(records: [CardSyncRecord], since date: Date?) -> [SyncCardChangeDetail] {
        let cutoff = date ?? .distantPast
        return CardSyncMergeEngine.merge([records]).compactMap { record in
            guard let changedAt = SyncTimestamp.date(from: record.changedAt), changedAt > cutoff else {
                return nil
            }
            switch record.state {
            case .deleted:
                return SyncCardChangeDetail(
                    kind: "deleted",
                    cardId: record.cardId,
                    cardName: record.cardId,
                    fields: [
                        SyncFieldChangeDetail(label: "状态", oldValue: "已存在", newValue: "已删除")
                    ]
                )
            case .active:
                guard let card = record.card else { return nil }
                return SyncCardChangeDetail(
                    kind: "modified",
                    cardId: card.id,
                    cardName: cardDisplayName(card),
                    fields: snapshotFields(card, isNew: true)
                )
            }
        }
        .sorted { $0.cardName.localizedStandardCompare($1.cardName) == .orderedAscending }
    }

    /// 每份 SyncV4 都是全量快照；无论空库首次恢复还是增量同步，均仅读取最新未读快照
    /// 以及 15 分钟并发窗口内来自不同端的未读快照，避免重复拉取已被覆盖的 5 份大快照。
    internal nonisolated static func selectSnapshotsToRead(
        recentAutomaticFiles: [WebDAVBackupFile],
        hasLocalRecords: Bool,
        lastSnapshotFilename: String?,
        processedFilenames: Set<String>
    ) -> [WebDAVBackupFile] {
        guard !recentAutomaticFiles.isEmpty else { return [] }
        let lastDate = lastSnapshotFilename.flatMap { snapshotDate(fromFilename: $0) }
        let unread: [WebDAVBackupFile]
        if !hasLocalRecords {
            unread = recentAutomaticFiles
        } else {
            unread = recentAutomaticFiles.filter { file in
                if processedFilenames.contains(file.filename) { return false }
                if let lastDate,
                   let fileDate = snapshotTimestamp(for: file),
                   fileDate < lastDate {
                    return false
                }
                return true
            }
        }
        guard unread.count > 1, let newest = unread.first else {
            return unread
        }
        let newestDate = snapshotTimestamp(for: newest)
        var coveredSources = Set<String>()
        if let newestSource = snapshotSourceTag(fromFilename: newest.filename) {
            coveredSources.insert(newestSource)
        }
        var selected: [WebDAVBackupFile] = [newest]
        for file in unread.dropFirst() {
            if let newestDate, let fileDate = snapshotTimestamp(for: file),
               newestDate.timeIntervalSince(fileDate) > concurrentSnapshotWindowSeconds {
                continue
            }
            if let source = snapshotSourceTag(fromFilename: file.filename) {
                guard coveredSources.insert(source).inserted else { continue }
            }
            selected.append(file)
        }
        return selected
    }

    internal nonisolated static func decodeDownloadedSnapshot(
        result: Result<String, Error>,
        password: String
    ) -> Result<WebDAVSyncSnapshotV4, SnapshotReadFailure> {
        let cipherText: String
        switch result {
        case .success(let text):
            cipherText = text
        case .failure(let error):
            return .failure(.download(error))
        }
        let json: String
        do {
            json = try CryptoManager.decryptSyncEnvelopeV4(envelopeText: cipherText, password: password)
        } catch CryptoError.invalidSyncEnvelope, is DecodingError {
            return .failure(.format)
        } catch {
            return .failure(.decrypt)
        }
        guard let data = json.data(using: .utf8),
              let snapshot = try? JSONDecoder().decode(WebDAVSyncSnapshotV4.self, from: data),
              snapshot.schemaVersion == WebDAVSyncSnapshotV4.schemaVersion else {
            return .failure(.format)
        }
        return .success(snapshot)
    }

    internal nonisolated static func errorMessage(for failures: [SnapshotReadFailure]) -> String {
        if failures.contains(where: {
            if case .decrypt = $0 { return true }
            return false
        }) {
            return "无法解密云端同步文件，请确认各设备使用相同的同步密钥；已保留本机数据和云端备份"
        }
        let downloadErrors: [Error] = failures.compactMap {
            if case .download(let error) = $0 { return error }
            return nil
        }
        if !downloadErrors.isEmpty {
            if downloadErrors.contains(where: {
                if case WebDAVError.unauthorized = $0 { return true }
                return false
            }) {
                return "WebDAV 认证失败，请检查云盘用户名和密码；已保留本机数据和云端备份"
            }
            if downloadErrors.contains(where: { WebDAVClient.isTimeoutError($0) }) {
                return "云端同步文件下载超时，请检查网络或代理设置后重试；已保留本机数据和云端备份"
            }
            return "云端同步文件下载失败，请检查网络或云盘连接后重试；已保留本机数据和云端备份"
        }
        return "部分云端同步文件格式异常或已损坏；已保留本机数据和云端备份"
    }

    private nonisolated static func snapshotTimestamp(for file: WebDAVBackupFile) -> Date? {
        snapshotDate(fromFilename: file.filename) ?? file.lastModifiedDate
    }

    private nonisolated static func snapshotSourceTag(fromFilename filename: String) -> String? {
        guard let markerRange = filename.range(of: "[SyncV4][") else { return nil }
        let suffix = filename[markerRange.upperBound...]
        guard let closing = suffix.firstIndex(of: "]") else { return nil }
        let tag = String(suffix[..<closing]).trimmingCharacters(in: .whitespacesAndNewlines)
        return tag.isEmpty ? nil : tag
    }

    private nonisolated static func snapshotDate(fromFilename filename: String) -> Date? {
        guard let prefix = filename.split(separator: "---", maxSplits: 1).first else {
            return nil
        }
        let raw = String(prefix)
        let localFormatter = DateFormatter()
        localFormatter.locale = Locale(identifier: "en_US_POSIX")
        localFormatter.dateFormat = "yyyy-MM-dd-HH-mm-ss-SSS"
        if let date = localFormatter.date(from: raw) {
            return date
        }

        let utcFormatter = DateFormatter()
        utcFormatter.locale = Locale(identifier: "en_US_POSIX")
        utcFormatter.timeZone = TimeZone(secondsFromGMT: 0)
        utcFormatter.dateFormat = "yyyy-MM-dd'T'HH-mm-ss-SSS'Z'"
        if let date = utcFormatter.date(from: raw) {
            return date
        }

        return SyncTimestamp.date(from: raw)
    }

    private nonisolated static func buildCardChange(kind: String, before: SharedCard?, after: SharedCard?) -> SyncCardChangeDetail? {
        guard let card = after ?? before else { return nil }
        let fields: [SyncFieldChangeDetail]
        switch kind {
        case "added":
            fields = snapshotFields(card, isNew: true)
        case "deleted":
            fields = [
                SyncFieldChangeDetail(label: "状态", oldValue: "已存在", newValue: "已删除")
            ]
        default:
            guard let before, let after else { return nil }
            fields = fieldChanges(before: before, after: after)
        }
        guard kind != "modified" || !fields.isEmpty else { return nil }
        return SyncCardChangeDetail(
            kind: kind,
            cardId: card.id,
            cardName: cardDisplayName(card),
            fields: fields
        )
    }

    private nonisolated static func snapshotFields(_ card: SharedCard, isNew: Bool) -> [SyncFieldChangeDetail] {
        let values: [(String, String)] = [
            ("卡类别", categoryText(card.cardCategory)),
            ("国家 / 地区", displayValue(card.country)),
            ("发卡银行", displayValue(card.bank)),
            ("卡片别名", displayValue(card.alias)),
            ("卡片等级", displayValue(card.level)),
            ("卡号", maskCardNumber(card.cardNumber)),
            ("有效期", displayValue(card.valid)),
            ("额度", amountText(card.limit, currency: card.type)),
            ("结算币种", displayValue(card.type)),
            ("共享额度", card.isSharedLimit ? "是" : "否"),
            ("账单日", displayValue(card.accountBillDate)),
            ("还款日", displayValue(card.dueDate)),
            ("账单日消费计入", card.billingDaySpendingToNextBill ? "下期账单" : "当期账单"),
            ("年费金额", amountText(card.annualFee, currency: card.type)),
            ("年费状态", qualificationText(card.isQualified)),
            ("下次年费收取日", dateText(card.nextAnnualFeeCollectionTime)),
            ("上次提额时间", dateText(card.lastTime)),
            ("权益", displayValue(card.equity)),
            ("备注", displayValue(card.remark)),
            ("收藏", card.isFavorite ? "已收藏" : "未设置"),
            ("卡片图片", card.cardImages.isEmpty ? "未设置" : "\(card.cardImages.count) 张")
        ]

        return values.compactMap { label, value in
            guard value != "未设置" else { return nil }
            return SyncFieldChangeDetail(
                label: label,
                oldValue: isNew ? "" : value,
                newValue: isNew ? value : ""
            )
        }
    }

    private nonisolated static func fieldChanges(before: SharedCard, after: SharedCard) -> [SyncFieldChangeDetail] {
        var fields: [SyncFieldChangeDetail] = []
        appendFieldChange(&fields, label: "卡类别", oldValue: categoryText(before.cardCategory), newValue: categoryText(after.cardCategory))
        appendFieldChange(&fields, label: "国家 / 地区", oldValue: before.country, newValue: after.country)
        appendFieldChange(&fields, label: "发卡银行", oldValue: before.bank, newValue: after.bank)
        appendFieldChange(&fields, label: "卡片别名", oldValue: before.alias, newValue: after.alias)
        appendFieldChange(&fields, label: "卡片等级", oldValue: before.level, newValue: after.level)
        appendFieldChange(&fields, label: "卡号", oldValue: maskCardNumber(before.cardNumber), newValue: maskCardNumber(after.cardNumber))
        appendFieldChange(&fields, label: "有效期", oldValue: before.valid, newValue: after.valid)
        appendFieldChange(&fields, label: "额度", oldValue: amountText(before.limit, currency: before.type), newValue: amountText(after.limit, currency: after.type))
        appendFieldChange(&fields, label: "结算币种", oldValue: before.type, newValue: after.type)
        appendFieldChange(&fields, label: "共享额度", oldValue: before.isSharedLimit ? "是" : "否", newValue: after.isSharedLimit ? "是" : "否")
        appendFieldChange(&fields, label: "账单日", oldValue: before.accountBillDate, newValue: after.accountBillDate)
        appendFieldChange(&fields, label: "还款日", oldValue: before.dueDate, newValue: after.dueDate)
        appendFieldChange(&fields, label: "账单日消费计入", oldValue: before.billingDaySpendingToNextBill ? "下期账单" : "当期账单", newValue: after.billingDaySpendingToNextBill ? "下期账单" : "当期账单")
        appendFieldChange(&fields, label: "年费金额", oldValue: amountText(before.annualFee, currency: before.type), newValue: amountText(after.annualFee, currency: after.type))
        appendFieldChange(&fields, label: "年费状态", oldValue: qualificationText(before.isQualified), newValue: qualificationText(after.isQualified))
        appendFieldChange(&fields, label: "下次年费收取日", oldValue: dateText(before.nextAnnualFeeCollectionTime), newValue: dateText(after.nextAnnualFeeCollectionTime))
        appendFieldChange(&fields, label: "上次提额时间", oldValue: dateText(before.lastTime), newValue: dateText(after.lastTime))
        appendFieldChange(&fields, label: "权益", oldValue: before.equity, newValue: after.equity)
        appendFieldChange(&fields, label: "备注", oldValue: before.remark, newValue: after.remark)
        appendFieldChange(&fields, label: "收藏", oldValue: before.isFavorite ? "已收藏" : "未收藏", newValue: after.isFavorite ? "已收藏" : "未收藏")
        appendFieldChange(&fields, label: "卡片图片", oldValue: before.cardImages.isEmpty ? "未设置" : "\(before.cardImages.count) 张", newValue: after.cardImages.isEmpty ? "未设置" : "\(after.cardImages.count) 张")
        return Array(fields.prefix(21))
    }

    private nonisolated static func appendFieldChange(_ fields: inout [SyncFieldChangeDetail], label: String, oldValue: String?, newValue: String?) {
        let oldText = displayValue(oldValue)
        let newText = displayValue(newValue)
        guard oldText != newText else { return }
        fields.append(SyncFieldChangeDetail(label: label, oldValue: oldText, newValue: newText))
    }

    private nonisolated static func cardDisplayName(_ card: SharedCard) -> String {
        let bank = displayValue(card.bank)
        let alias = displayValue(card.alias)
        let number = maskCardNumber(card.cardNumber)
        return [bank, alias, number]
            .filter { !$0.isEmpty && $0 != "未设置" }
            .joined(separator: " / ")
    }

    private nonisolated static func displayValue(_ value: String?) -> String {
        let trimmed = (value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "未设置" : trimmed
    }

    private nonisolated static func categoryText(_ value: String) -> String {
        value == "debit" ? "储蓄卡" : "信用卡"
    }

    private nonisolated static func maskCardNumber(_ value: String) -> String {
        let digits = value.filter(\.isNumber)
        guard !digits.isEmpty else { return "未设置" }
        return "•••• \(digits.suffix(4))"
    }

    private nonisolated static func amountText(_ value: Double?, currency: String?) -> String {
        guard let value, value.isFinite else { return "未设置" }
        let amount: String
        if value.rounded() == value && value >= Double(Int64.min) && value < Double(Int64.max) {
            amount = String(Int64(value))
        } else {
            amount = String(format: "%.2f", value)
        }
        let currencyText = displayValue(currency)
        return currencyText == "未设置" ? amount : "\(currencyText) \(amount)"
    }

    private nonisolated static func qualificationText(_ value: String?) -> String {
        switch value {
        case "1":
            return "已达标"
        case "3":
            return "终免年费"
        default:
            return "未达标"
        }
    }

    private nonisolated static func dateText(_ timestamp: Double?) -> String {
        guard let timestamp, timestamp > 0,
              let date = DataMigrationManager.date(fromTimestamp: timestamp) else {
            return "未设置"
        }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "zh_CN")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: date)
    }

    private func startSyncTiming() {
        syncStartedAt = Date()
        syncElapsedSeconds = 0
        elapsedTimer?.invalidate()
        elapsedTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self, let startedAt = self.syncStartedAt else { return }
                self.syncElapsedSeconds = max(0, Date().timeIntervalSince(startedAt))
            }
        }
    }

    @discardableResult
    private func finishSyncTiming() -> TimeInterval {
        clearSyncValues()
        let duration = syncStartedAt.map { max(0, Date().timeIntervalSince($0)) } ?? syncElapsedSeconds
        elapsedTimer?.invalidate()
        elapsedTimer = nil
        syncStartedAt = nil
        syncElapsedSeconds = 0
        return duration
    }

    private func runQueuedForceUploadIfNeeded() {
        guard queuedForceUpload else { return }
        queuedForceUpload = false
        let generation = syncGeneration
        DispatchQueue.main.async { [weak self] in
            guard let self, self.syncGeneration == generation, !self.readLock() else { return }
            self.synchronize(forceUpload: true)
        }
    }
}
