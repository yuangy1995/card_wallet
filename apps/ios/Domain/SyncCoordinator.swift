import Foundation
import Combine

private final class ProgressBox: @unchecked Sendable {
    var value: Int64 = 0
    init(value: Int64 = 0) {
        self.value = value
    }
}

private struct PreparedWebDAVUpload: Sendable {
    var snapshot: WebDAVSyncSnapshotV4
    var cipherText: String
    var filename: String
}

private struct PreparedSyncMerge: Sendable {
    var mergedRecords: [CardSyncRecord]
    var changedByRemote: Bool
}

public struct SyncProgress: Codable, Hashable, Sendable {
    public var phase: String
    public var step: Int
    public var total: Int
    public var detail: String
    public var updatedAt: Date
    public var totalBytes: Int64?
    public var downloadedBytes: Int64?

    public init(
        phase: String = "空闲",
        step: Int = 0,
        total: Int = 0,
        detail: String = "",
        updatedAt: Date = Date(),
        totalBytes: Int64? = nil,
        downloadedBytes: Int64? = nil
    ) {
        self.phase = phase
        self.step = step
        self.total = total
        self.detail = detail
        self.updatedAt = updatedAt
        self.totalBytes = totalBytes
        self.downloadedBytes = downloadedBytes
    }

    public var fraction: Double {
        guard total > 0 else { return 0 }
        return min(1, max(0, Double(step) / Double(total)))
    }
}

public struct FieldChangeDetail: Codable, Hashable, Sendable {
    public var label: String
    public var oldValue: String
    public var newValue: String

    public init(label: String, oldValue: String, newValue: String) {
        self.label = label
        self.oldValue = oldValue
        self.newValue = newValue
    }
}

public struct CardChangeDetail: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var kind: String
    public var cardId: String
    public var cardName: String
    public var fields: [FieldChangeDetail]

    public init(kind: String, cardId: String, cardName: String, fields: [FieldChangeDetail]) {
        self.id = "\(kind)-\(cardId)-\(fields.map(\.label).joined(separator: ","))"
        self.kind = kind
        self.cardId = cardId
        self.cardName = cardName
        self.fields = fields
    }
}

public struct SyncHistoryEntry: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var startedAt: Date
    public var finishedAt: Date
    public var status: String
    public var message: String
    public var durationSeconds: TimeInterval
    public var uploadedFile: String?
    public var downloadedFiles: [String]
    public var localChanges: [CardChangeDetail]
    public var remoteChanges: [CardChangeDetail]

    public init(
        id: String = UUID().uuidString,
        startedAt: Date,
        finishedAt: Date = Date(),
        status: String,
        message: String,
        durationSeconds: TimeInterval,
        uploadedFile: String?,
        downloadedFiles: [String],
        localChanges: [CardChangeDetail],
        remoteChanges: [CardChangeDetail]
    ) {
        self.id = id
        self.startedAt = startedAt
        self.finishedAt = finishedAt
        self.status = status
        self.message = message
        self.durationSeconds = durationSeconds
        self.uploadedFile = uploadedFile
        self.downloadedFiles = downloadedFiles
        self.localChanges = localChanges
        self.remoteChanges = remoteChanges
    }
}

/// 高频同步进度与计时单独发布，避免同步期间触发首页、设置等无关视图每秒整树重绘。
@MainActor
public final class SyncTelemetry: ObservableObject {
    @Published public var syncElapsedSeconds: TimeInterval = 0
    @Published public var syncProgress = SyncProgress()

    func reset() {
        syncElapsedSeconds = 0
        syncProgress = SyncProgress()
    }
}

@MainActor
public final class SyncCoordinator: ObservableObject {
    public static let shared = SyncCoordinator()

    public let telemetry = SyncTelemetry()

    @Published public private(set) var syncStatus: SyncStatus = .idle
    @Published public private(set) var lastSyncAt: Date?
    @Published public private(set) var cards: [SharedCard] = []
    @Published public private(set) var lastSyncDurationSeconds: TimeInterval?
    @Published public private(set) var isSynchronizing = false
    @Published public private(set) var syncHistory: [SyncHistoryEntry] = []
    @Published public private(set) var webDAVConfigReady = false
    @Published public private(set) var needsCellularSyncConfirmation = false

    public var syncElapsedSeconds: TimeInterval { telemetry.syncElapsedSeconds }
    public var syncProgress: SyncProgress { telemetry.syncProgress }

    public enum LocalLoadState: Equatable { case locked, loading, ready, error }
    @Published public private(set) var localLoadState: LocalLoadState = .locked
    @Published public private(set) var sessionID = UUID()
    private var session = WalletSession()
    private var sessionTasks: [UUID: Task<Void, Never>] = [:]
    private let readLock: () -> Bool
    private let loadExistingLedger: @Sendable () throws -> SyncLedger?
    private let readCards: @Sendable () -> Result<[SharedCard], Error>
    private let readLedger: @Sendable ([SharedCard]) throws -> SyncLedger
    private let saveLedger: @Sendable (SyncLedger) -> Bool
    private let persistCards: @Sendable ([SharedCard]) -> Bool
    private let readHistory: @Sendable () throws -> [SyncHistoryEntry]
    private let writeHistory: @Sendable ([SyncHistoryEntry]) throws -> Void
    private let configurationReady: () -> Bool
    private let suspendClient: (Bool) -> Void
    private let defaults: UserDefaults
    private var ledger = SyncLedger()
    private let storage = WalletStorageExecutor()
    private let mutations = WalletMutationGate()
    private var localLoadTask: Task<Void, Never>?
    private var auxiliaryReady = false
    private var deferredManualSync = false
    private var hasBootstrapped = false
    private var isSuspended = true
    private var queuedForceUpload = false
    private var queuedCellularOverride = false
    private var activeCellularOverride = false
    private var cancelRequested = false
    private var syncTimer: Timer?
    private var elapsedTimer: Timer?
    private var syncStartedAt: Date?
    private var uploadDebounceTask: Task<Void, Never>?
    private var lastByteProgressEmitAt: Date = .distantPast
    private var localRevision = 0
    private static let lastSyncAtKey = "webdav_last_sync_at_ms"
    private static let lastSyncDurationKey = "webdav_last_sync_duration_seconds"
    private nonisolated static let syncHistoryKey = "webdav_sync_history_v1"
    private static let maxSnapshotsToMerge = 5

    private enum SyncTrigger {
        case automatic
        case manual(cellularConfirmed: Bool)

        var cellularConfirmed: Bool {
            if case .manual(let confirmed) = self {
                return confirmed
            }
            return false
        }
    }

    public enum SyncStatus: Equatable {
        case idle
        case syncing
        case success
        case warning(String)
        case failure(String)

        public var displayText: String {
            switch self {
            case .idle: return "等待同步"
            case .syncing: return "正在同步…"
            case .success: return "同步成功"
            case .warning(let msg): return msg
            case .failure(let msg): return "同步失败: \(msg)"
            }
        }

        public var iconName: String {
            switch self {
            case .idle: return "icloud"
            case .syncing: return "arrow.triangle.2.circlepath.icloud"
            case .success: return "checkmark.icloud.fill"
            case .warning: return "exclamationmark.icloud.fill"
            case .failure: return "exclamationmark.icloud.fill"
            }
        }
    }

    private convenience init() {
        self.init(
            readLock: { AutoLockManager.shared.isLocked },
            readCards: LocalStorageManager.read,
            loadExistingLedger: { try SyncLedgerStore.shared.loadExisting() },
            readLedger: { try SyncLedgerStore.shared.load(seeding: $0) },
            saveLedger: { SyncLedgerStore.shared.save($0) },
            persistCards: { LocalStorageManager.write(cards: $0) },
            readHistory: { try LocalSyncHistory.read([SyncHistoryEntry].self, legacyKey: Self.syncHistoryKey) ?? [] },
            writeHistory: { try LocalSyncHistory.write($0) },
            configurationReady: { WebDAVClient.shared.hasCompleteSyncConfig() },
            suspendClient: { WebDAVClient.shared.setSuspended($0) }
        )
    }

    // Injected storage keeps lifecycle tests independent of the user's files and credentials.
    init(readLock: @escaping () -> Bool,
         readCards: @escaping @Sendable () -> Result<[SharedCard], Error>,
         loadExistingLedger: @escaping @Sendable () throws -> SyncLedger? = { nil },
         readLedger: @escaping @Sendable ([SharedCard]) throws -> SyncLedger,
         saveLedger: @escaping @Sendable (SyncLedger) -> Bool,
         persistCards: @escaping @Sendable ([SharedCard]) -> Bool,
         readHistory: @escaping @Sendable () throws -> [SyncHistoryEntry],
         writeHistory: @escaping @Sendable ([SyncHistoryEntry]) throws -> Void,
         configurationReady: @escaping () -> Bool,
         suspendClient: @escaping (Bool) -> Void,
         defaults: UserDefaults = .standard) {
        self.readLock = readLock
        self.loadExistingLedger = loadExistingLedger
        self.readCards = readCards
        self.readLedger = readLedger
        self.saveLedger = saveLedger
        self.persistCards = persistCards
        self.readHistory = readHistory
        self.writeHistory = writeHistory
        self.configurationReady = configurationReady
        self.suspendClient = suspendClient
        self.defaults = defaults
    }

    var retainedRecordCount: Int { ledger.records.count }
    var retainedPendingUpload: Bool { ledger.pendingWebDAVUpload }
    func accepts(_ token: WalletSession) -> Bool {
        token === session && token.isValid && !isSuspended && !readLock()
    }
    var currentSession: WalletSession { session }

    private func enqueueSync(forceUpload: Bool, trigger: SyncTrigger = .automatic) {
        let token = session
        guard accepts(token), localLoadState == .ready, auxiliaryReady else { return }
        let id = UUID()
        sessionTasks[id] = Task { [weak self] in
            guard let self, self.accepts(token), !Task.isCancelled else { return }
            await WalletSession.$current.withValue(token) {
                await self.synchronize(forceUpload: forceUpload, trigger: trigger)
            }
            self.sessionTasks.removeValue(forKey: id)
        }
    }

    public func bootstrap() {
        guard !isSuspended, !readLock(), !hasBootstrapped, localLoadTask == nil else { return }
        localLoadState = .loading
        let token = session
        localLoadTask = Task { [weak self] in
            guard let self else { return }
            await self.loadLocalSession(token)
            if self.accepts(token) { self.localLoadTask = nil }
        }
    }

    func waitForLocalData() async { await localLoadTask?.value }

    private struct LoadedWallet: Sendable {
        var ledger: SyncLedger
        var cards: [SharedCard]
    }

    private func loadLocalSession(_ token: WalletSession) async {
        await mutations.acquire()
        do {
            defer { mutations.release() }
            guard accepts(token), !Task.isCancelled else { return }
            let reader = readCards, ledgerReader = readLedger, saver = saveLedger, existingReader = loadExistingLedger
            let loaded = try await storage.perform {
                try token.check()
                var candidate: SyncLedger
                var requiresSave = false
                if let existing = try existingReader() {
                    candidate = existing
                } else {
                    let seed = try reader().get()
                    try token.check()
                    candidate = try ledgerReader(seed)
                    if candidate.records.isEmpty && !seed.isEmpty {
                        candidate.records = seed.map(CardSyncRecord.activeUsingCardTimestamp)
                        requiresSave = true
                    }
                }
                try token.check()
                if !candidate.pendingWebDAVUpload,
                   let filename = candidate.lastWebDAVSnapshotFilename,
                   let date = Self.snapshotDate(fromFilename: filename),
                   let newest = candidate.records.compactMap({ SyncTimestamp.date(from: $0.changedAt) }).max(),
                   newest > date {
                    candidate.pendingWebDAVUpload = true
                    requiresSave = true
                }
                if requiresSave {
                    try token.check()
                    guard saver(candidate) else { throw CocoaError(.fileWriteUnknown) }
                }
                let result = LoadedWallet(ledger: candidate, cards: CardSyncMergeEngine.activeCards(from: candidate.records))
                try token.check()
                return result
            }
            guard accepts(token), !Task.isCancelled else { return }
            ledger = loaded.ledger
            cards = loaded.cards
            hasBootstrapped = true
            localLoadState = .ready
            let legacyFavorites = LocalCardPreferences.consumeLegacyFavoriteIDs(defaults: defaults)
            if !legacyFavorites.isEmpty,
               cards.contains(where: { legacyFavorites.contains($0.id) && !$0.isFavorite }) {
                enqueueEdit { current in
                    let now = DataMigrationManager.currentTimestampMilliseconds()
                    return current.map { card in
                        guard legacyFavorites.contains(card.id), !card.isFavorite else { return card }
                        var updated = card
                        updated.isFavorite = true
                        updated.lastModifyTime = now
                        return updated
                    }
                }
            }
        } catch {
            guard accepts(token) else { return }
            hasBootstrapped = false
            localLoadState = .error
            syncStatus = .failure("未能读取本机卡片，请重试；已有数据没有被更改")
            return
        }
        // A healthy wallet has already been published; optional history never gates the first frame.
        let historyReader = readHistory
        let restoredHistory = try? await storage.perform { try token.check(); return try historyReader() }
        guard accepts(token), !Task.isCancelled else { return }
        historyAvailable = restoredHistory != nil
        syncHistory = restoredHistory ?? []
        restoreLastSyncMetadata()
        refreshWebDAVConfigurationState(disableAutoSyncWhenInvalid: true)
        auxiliaryReady = true
        if deferredManualSync {
            deferredManualSync = false
            enqueueSync(forceUpload: true, trigger: .manual(cellularConfirmed: false))
        } else if defaults.bool(forKey: "enable_webdav_sync"), webDAVConfigReady {
            startAutoSync()
        }
    }

    /// UI transformations run on the latest committed view AFTER acquiring the transaction slot.
    @discardableResult
    public func mutateCards(deletedCardIDs: Set<String> = [],
                            _ transform: @escaping @MainActor ([SharedCard]) -> [SharedCard]) async throws -> [SharedCard] {
        let token = WalletSession.current ?? session
        await mutations.acquire()
        defer { mutations.release() }
        guard accepts(token), localLoadState == .ready, !Task.isCancelled else { throw CancellationError() }
        let updated = transform(cards), current = ledger
        let candidate = try await storage.perform { () -> SyncLedger? in
            try token.check()
            let normalized = updated.map(Self.normalizedCard)
            let existingByID = Self.latestRecordsByID(current.records)
            var events: [CardSyncRecord] = []
            let inputIDs = Set(normalized.map(\.id))
            for card in normalized {
                if let existing = existingByID[card.id], existing.state == .active, existing.card == card { continue }
                events.append(.active(card, changedAt: CardSyncRecord.nextTimestamp(after: existingByID[card.id])))
            }
            for cardID in deletedCardIDs where !inputIDs.contains(cardID) {
                events.append(.deleted(cardId: cardID, changedAt: CardSyncRecord.nextTimestamp(after: existingByID[cardID])))
            }
            guard !events.isEmpty else { return nil }
            var candidate = current
            candidate.records = CardSyncMergeEngine.merge([current.records, events])
            candidate.pendingWebDAVUpload = true
            return candidate
        }
        guard accepts(token) else { throw CancellationError() }
        guard let candidate else { return cards }
        try await persistCandidate(candidate, token: token)
        localRevision += 1
        if defaults.bool(forKey: "enable_webdav_sync") { scheduleDebouncedUpload() }
        return cards
    }

    /// 连续编辑防抖：合并 0.8 秒内的多次修改，减少重复 PBKDF2 加密与 WebDAV 上传。
    private func scheduleDebouncedUpload() {
        uploadDebounceTask?.cancel()
        let token = session
        uploadDebounceTask = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(800))
            guard !Task.isCancelled, let self, self.accepts(token) else { return }
            self.enqueueSync(forceUpload: true)
        }
    }

    /// Convenience for actions with no modal success callback. Errors remain visible in sync status.
    public func enqueueEdit(deletedCardIDs: Set<String> = [],
                            _ transform: @escaping @MainActor ([SharedCard]) -> [SharedCard]) {
        let token = session
        guard accepts(token), localLoadState == .ready else { return }
        let id = UUID()
        sessionTasks[id] = Task { [weak self] in
            guard let self else { return }
            defer { self.sessionTasks.removeValue(forKey: id) }
            do {
                try await WalletSession.$current.withValue(token) {
                    _ = try await self.mutateCards(deletedCardIDs: deletedCardIDs, transform)
                }
            } catch is CancellationError { }
            catch {
                if self.accepts(token) { self.syncStatus = .failure("未能保存卡片，请重试；已有数据没有被更改") }
            }
        }
    }

    @discardableResult
    public func commit(cards updatedCards: [SharedCard], deletedCardIDs: Set<String> = []) async throws -> [SharedCard] {
        try await mutateCards(deletedCardIDs: deletedCardIDs) { _ in updatedCards }
    }

    @discardableResult
    public func restore(cards: [SharedCard]) async throws -> [SharedCard] {
        let token = WalletSession.current ?? session
        await mutations.acquire()
        defer { mutations.release() }
        guard accepts(token), localLoadState == .ready, !Task.isCancelled else { throw CancellationError() }
        let current = ledger
        let candidate = try await storage.perform {
            try token.check()
            let normalized = cards.map(Self.normalizedCard)
            let restoredIDs = Set(normalized.map(\.id))
            let existingByID = Self.latestRecordsByID(current.records)
            let removedIDs = Set(current.records.filter { $0.state == .active }.map(\.cardId)).subtracting(restoredIDs)
            var candidate = current
            var events = normalized.map { CardSyncRecord.active($0, changedAt: CardSyncRecord.nextTimestamp(after: existingByID[$0.id])) }
            events += removedIDs.map { CardSyncRecord.deleted(cardId: $0, changedAt: CardSyncRecord.nextTimestamp(after: existingByID[$0])) }
            candidate.records = CardSyncMergeEngine.merge([current.records, events])
            candidate.pendingWebDAVUpload = true
            return candidate
        }
        try await persistCandidate(candidate, token: token)
        localRevision += 1
        return self.cards
    }

    /// All callers own `mutations`; the authoritative ledger is durable before publication.
    private func persistCandidate(_ candidate: SyncLedger, token: WalletSession) async throws {
        let saver = saveLedger, mirror = persistCards
        let result = try await storage.perform {
            try token.check()
            guard saver(candidate) else { throw CocoaError(.fileWriteUnknown) }
            // Finish the accepted atomic write even when a lock arrives during encryption.
            // A new-session load is ordered behind this slot and will see the committed ledger.
            let active = CardSyncMergeEngine.activeCards(from: candidate.records)
            return (active, mirror(active))
        }
        guard accepts(token) else { throw CancellationError() }
        ledger = candidate
        cards = result.0
        if !result.1 { syncStatus = .warning("卡片已保存，部分本地信息未能更新") }
    }

    /// Metadata changes also use the same slot: they must not overwrite a concurrent card edit.
    private func updateLedger(_ change: (inout SyncLedger) -> Void) async throws {
        let token = WalletSession.current ?? session
        await mutations.acquire()
        defer { mutations.release() }
        guard accepts(token), hasBootstrapped else { throw CancellationError() }
        var candidate = ledger
        change(&candidate)
        let saver = saveLedger
        let saving = candidate
        try await storage.perform {
            try token.check()
            guard saver(saving) else { throw CocoaError(.fileWriteUnknown) }
        }
        guard accepts(token) else { throw CancellationError() }
        ledger = candidate
    }

    public func setWebDAVEnabled(_ enabled: Bool) {
        defaults.set(enabled, forKey: "enable_webdav_sync")
        if enabled {
            guard refreshWebDAVConfigurationState(disableAutoSyncWhenInvalid: true) else { return }
            startAutoSync()
        } else {
            stopAutoSync()
            syncStatus = .idle
        }
    }

    public func setSuspended(isLocked: Bool) {
        if isLocked {
            isSuspended = true
            session.revoke()
            localLoadTask?.cancel()
            localLoadTask = nil
            auxiliaryReady = false
            deferredManualSync = false
            sessionTasks.values.forEach { $0.cancel() }
            sessionTasks.removeAll()
            uploadDebounceTask?.cancel()
            uploadDebounceTask = nil
            stopAutoSync()
            elapsedTimer?.invalidate()
            elapsedTimer = nil
            suspendClient(true)
            CryptoManager.clearCachedLocalKey()
            // A lock is NOT a user deletion or a new ledger transaction.
            cards = []
            ledger = SyncLedger()
            syncHistory = []
            historyAvailable = false
            historyWriteTask?.cancel()
            historyWriteTask = nil
            hasBootstrapped = false
            localLoadState = .locked
            needsCellularSyncConfirmation = false
            queuedForceUpload = false
            queuedCellularOverride = false
            activeCellularOverride = false
            isSynchronizing = false
            cancelRequested = true
            webDAVConfigReady = false
            syncStartedAt = nil
            lastSyncAt = nil
            lastSyncDurationSeconds = nil
            telemetry.reset()
            syncStatus = .idle
            sessionID = UUID()
        } else {
            guard !readLock() else { return }
            if isSuspended || !session.isValid { session = WalletSession() }
            isSuspended = false
            suspendClient(false)
            if !hasBootstrapped { bootstrap() }
        }
    }

    public func startAutoSync() {
        stopAutoSync()
        guard !isSuspended, hasBootstrapped, !readLock(), defaults.bool(forKey: "enable_webdav_sync") else { return }
        guard refreshWebDAVConfigurationState(disableAutoSyncWhenInvalid: true) else { return }
        let configuredInterval = defaults.double(forKey: "auto_sync_interval")
        let interval = configuredInterval > 0 ? configuredInterval : 300
        let token = session
        syncTimer = Timer.scheduledTimer(withTimeInterval: interval, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self, self.accepts(token) else { return }
                self.enqueueSync(forceUpload: false)
            }
        }
        enqueueSync(forceUpload: false)
    }

    @discardableResult
    public func refreshWebDAVConfigurationState(disableAutoSyncWhenInvalid: Bool = false) -> Bool {
        guard accepts(session) else { webDAVConfigReady = false; return false }
        let ready = configurationReady()
        webDAVConfigReady = ready
        if !ready, disableAutoSyncWhenInvalid {
            defaults.set(false, forKey: "enable_webdav_sync")
            stopAutoSync()
            if !isSynchronizing {
                syncStatus = .idle
            }
        }
        return ready
    }

    public func stopAutoSync() {
        syncTimer?.invalidate()
        syncTimer = nil
    }

    public func cancelCurrentSync() {
        guard isSynchronizing else { return }
        cancelRequested = true
        WebDAVClient.shared.cancelRequests()
        queuedForceUpload = false
        syncStatus = .warning("正在终止同步，本机未同步修改已保留")
        updateProgress(
            "正在终止",
            step: syncProgress.step,
            total: syncProgress.total,
            detail: "已请求终止，等待当前网络请求返回后停止"
        )
    }

    public func synchronize(forceUpload: Bool = false) async {
        let token = WalletSession.current ?? session
        await WalletSession.$current.withValue(token) {
            await synchronize(forceUpload: forceUpload, trigger: .automatic)
        }
    }

    public func requestManualSync() {
        guard !isSuspended, !readLock() else { return }
        if !hasBootstrapped || !auxiliaryReady {
            deferredManualSync = true
            bootstrap()
            return
        }
        enqueueSync(forceUpload: true, trigger: .manual(cellularConfirmed: false))
    }

    public func confirmCellularSync() {
        needsCellularSyncConfirmation = false
        enqueueSync(forceUpload: true, trigger: .manual(cellularConfirmed: true))
    }

    public func cancelCellularSyncConfirmation() {
        needsCellularSyncConfirmation = false
    }

    private func synchronize(forceUpload: Bool, trigger: SyncTrigger) async {
        guard let token = WalletSession.current, accepts(token), hasBootstrapped else { return }
        guard defaults.bool(forKey: "enable_webdav_sync") || forceUpload else { return }
        guard refreshWebDAVConfigurationState(disableAutoSyncWhenInvalid: true) else { return }
        let connection = await SyncNetworkMonitor.shared.connection()
        guard accepts(token), !Task.isCancelled else { return }
        if connection == .cellular {
            switch trigger {
            case .automatic where SyncNetworkPreference.saved == .wifiOnly:
                syncStatus = .warning("已暂停自动同步：当前使用移动数据")
                updateProgress("等待 Wi‑Fi", step: 0, total: 0, detail: "自动同步仅使用 Wi‑Fi，连接 Wi‑Fi 后将自动重试")
                return
            case .manual(let confirmed) where !confirmed:
                guard !isSuspended, !readLock() else { return }
                needsCellularSyncConfirmation = true
                return
            default:
                break
            }
        }
        guard !isSuspended, !readLock() else { return }
        if isSynchronizing {
            if forceUpload {
                queuedForceUpload = true
                queuedCellularOverride = queuedCellularOverride || trigger.cellularConfirmed
                try? await updateLedger { $0.pendingWebDAVUpload = true }
            }
            return
        }
        guard WebDAVClient.shared.loadConfig() != nil else {
            syncStatus = .failure("请先配置 WebDAV")
            return
        }
        let syncPassword = KeychainManager.load(key: "webdav_sync_password_v4")?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !syncPassword.isEmpty else {
            syncStatus = .failure("请先填写同步密钥")
            return
        }

        isSynchronizing = true
        activeCellularOverride = trigger.cellularConfirmed
        let allowsCellularAccess =
            SyncNetworkPreference.saved == .wifiAndCellular || trigger.cellularConfirmed
        cancelRequested = false
        syncStatus = .syncing
        startSyncTiming()
        updateProgress("准备同步", step: 1, total: 6, detail: "正在读取同步配置")
        let snapshotRevision = localRevision
        let historyStartedAt = syncStartedAt ?? Date()
        let activeCardsBeforeSync = cards
        var downloadedFiles: [String] = []
        var uploadedFile: String?
        var localChanges: [CardChangeDetail] = []
        var remoteChanges: [CardChangeDetail] = []

        do {
            try ensureSyncNotCancelled()
            updateProgress("读取云端列表", step: 2, total: 6, detail: "正在连接 WebDAV")
            let files = try await getBackupList(allowsCellularAccess: allowsCellularAccess)
            try ensureSyncNotCancelled()
            let automaticFiles = files
                .filter { $0.filename.contains("[SyncV4]") && $0.filename.contains("[自]") }
                .sorted {
                    let leftDate = $0.lastModifiedDate ?? .distantPast
                    let rightDate = $1.lastModifiedDate ?? .distantPast
                    if leftDate != rightDate { return leftDate > rightDate }
                    return $0.filename > $1.filename
                }
            let recentAutomaticFiles = Array(automaticFiles.prefix(Self.maxSnapshotsToMerge))
            var processedSet = Set(ledger.processedWebDAVSnapshotFilenames)
            if let last = ledger.lastWebDAVSnapshotFilename, !last.isEmpty {
                processedSet.insert(last)
            }
            let unread = Self.selectSnapshotsToRead(
                recentAutomaticFiles: recentAutomaticFiles,
                hasLocalRecords: !ledger.records.isEmpty,
                lastSnapshotFilename: ledger.lastWebDAVSnapshotFilename,
                processedFilenames: processedSet
            )
            let filesToRead: [WebDAVBackupFile]
            if !unread.isEmpty {
                filesToRead = unread
            } else if forceUpload && !ledger.pendingWebDAVUpload, let newest = recentAutomaticFiles.first {
                filesToRead = [newest]
            } else {
                filesToRead = []
            }
            let coveredFilenames = recentAutomaticFiles.map(\.filename)
            let isFreshSingleSnapshotRestore = ledger.records.isEmpty &&
                !ledger.pendingWebDAVUpload &&
                !forceUpload &&
                filesToRead.count == 1
            downloadedFiles = filesToRead.map(\.filename)

            if automaticFiles.isEmpty, !forceUpload, !ledger.pendingWebDAVUpload {
                let message = "云端还没有新版同步文件，可点击立即同步初始化"
                appendSyncHistory(
                    status: "warning",
                    message: message,
                    startedAt: historyStartedAt,
                    uploadedFile: nil,
                    downloadedFiles: [],
                    localChanges: [],
                    remoteChanges: []
                )
                updateProgress("等待初始化", step: 0, total: 0, detail: message)
                finishSync(status: .warning(message), markSuccess: false)
                return
            }
            if canSkipSnapshotDownload(automaticFiles: automaticFiles, forceUpload: forceUpload) {
                let message = "云端与本机已同步"
                appendSyncHistory(
                    status: "success",
                    message: message,
                    startedAt: historyStartedAt,
                    uploadedFile: nil,
                    downloadedFiles: [],
                    localChanges: [],
                    remoteChanges: []
                )
                updateProgress("同步完成", step: 6, total: 6, detail: message)
                finishSync(status: .success, markSuccess: true)
                return
            }

            let snapshots: [WebDAVSyncSnapshotV4]
            if filesToRead.isEmpty {
                snapshots = []
            } else {
                let totalBytes = filesToRead.reduce(0) { $0 + $1.size }
                let progressBox = ProgressBox()
                let downloadDetail = filesToRead.count == 1
                    ? "正在下载最新云端快照"
                    : "正在并发下载最近 \(filesToRead.count) 个快照"
                updateProgress(
                    "读取同步文件",
                    step: 3,
                    total: 6,
                    detail: downloadDetail,
                    totalBytes: totalBytes,
                    downloadedBytes: progressBox.value
                )
                let downloadOutcome = await Self.downloadSnapshots(
                    files: filesToRead,
                    syncPassword: syncPassword,
                    allowsCellularAccess: allowsCellularAccess
                ) { [weak self] delta in
                    guard let self else { return }
                    DispatchQueue.main.async {
                        guard self.accepts(token) else { return }
                        progressBox.value += delta
                        self.updateProgress(
                            "读取同步文件",
                            step: 3,
                            total: 6,
                            detail: downloadDetail,
                            totalBytes: totalBytes,
                            downloadedBytes: progressBox.value,
                            throttleByteUpdate: true
                        )
                    }
                }
                try ensureSyncNotCancelled()
                snapshots = downloadOutcome.snapshots
                if snapshots.count != filesToRead.count {
                    throw SnapshotSyncError(message: Self.errorMessage(for: downloadOutcome.failures))
                }
            }

            updateProgress("合并数据", step: 4, total: 6, detail: "正在比对本机与云端变更")
            let remoteRecords = snapshots.flatMap(\.records)
            let localRecordsBeforeMerge = ledger.records
            localChanges = Self.recentLocalChanges(
                records: localRecordsBeforeMerge,
                since: Self.snapshotDate(fromFilename: ledger.lastWebDAVSnapshotFilename ?? "")
            )
            await mutations.acquire()
            let mergeResult: PreparedSyncMerge
            do {
                defer { mutations.release() }
                try ensureSyncNotCancelled()
                mergeResult = await Self.prepareMerge(localRecords: ledger.records, remoteRecords: remoteRecords)
                try ensureSyncNotCancelled()
                if mergeResult.changedByRemote {
                    var candidate = ledger
                    candidate.records = mergeResult.mergedRecords
                    try await persistCandidate(candidate, token: token)
                    remoteChanges = Self.cardChanges(before: activeCardsBeforeSync, after: cards, kind: "云端更新")
                }
            }

            let shouldUpload = forceUpload ||
                ledger.pendingWebDAVUpload ||
                (automaticFiles.isEmpty && !mergeResult.mergedRecords.isEmpty) ||
                (mergeResult.changedByRemote && !isFreshSingleSnapshotRestore)

            if shouldUpload {
                try ensureSyncNotCancelled()
                updateProgress("上传合并快照", step: 5, total: 6, detail: "正在写入 WebDAV 加密快照")
                uploadedFile = try await uploadConsolidatedSnapshot(
                    records: mergeResult.mergedRecords,
                    downloadedSnapshots: snapshots,
                    downloadedFilenames: coveredFilenames,
                    syncPassword: syncPassword,
                    allowsCellularAccess: allowsCellularAccess
                )
                try ensureSyncNotCancelled()
                let message = ledger.pendingWebDAVUpload ? "本机有新修改，正在继续同步" : "云端与本机已同步"
                appendSyncHistory(
                    status: "success",
                    message: message,
                    startedAt: historyStartedAt,
                    uploadedFile: uploadedFile,
                    downloadedFiles: downloadedFiles,
                    localChanges: localChanges,
                    remoteChanges: remoteChanges
                )
                updateProgress("同步完成", step: 6, total: 6, detail: message)
                finishSync(status: .success, markSuccess: true)
                if let uploadedFile {
                    let knownProcessed = Set(ledger.processedWebDAVSnapshotFilenames).union(coveredFilenames)
                    pruneAutomaticSnapshots(
                        from: automaticFiles.filter { knownProcessed.contains($0.filename) },
                        excluding: uploadedFile
                    )
                }
            } else {
                try await recordProcessedSnapshots(
                    snapshots,
                    downloadedFilenames: coveredFilenames,
                    newestFilename: automaticFiles.first?.filename,
                    snapshotRevision: snapshotRevision,
                    allowUpdatingLastFilename: true
                )
                let message = mergeResult.changedByRemote ? "云端数据已恢复到本机" : "云端与本机已同步"
                appendSyncHistory(
                    status: "success",
                    message: message,
                    startedAt: historyStartedAt,
                    uploadedFile: nil,
                    downloadedFiles: downloadedFiles,
                    localChanges: localChanges,
                    remoteChanges: remoteChanges
                )
                updateProgress("同步完成", step: 6, total: 6, detail: message)
                finishSync(status: .success, markSuccess: true)
            }
        } catch is CancellationError {
            guard accepts(token) else { return }
            let message = "同步已终止：本机未同步修改已保留"
            queuedForceUpload = false
            appendSyncHistory(
                status: "warning",
                message: message,
                startedAt: historyStartedAt,
                uploadedFile: uploadedFile,
                downloadedFiles: downloadedFiles,
                localChanges: localChanges,
                remoteChanges: remoteChanges
            )
            updateProgress("已终止", step: 0, total: 0, detail: "本机修改已保留，可重新执行同步")
            finishSync(status: .warning("同步已终止，本机未同步修改已保留"), markSuccess: false, continueQueued: false)
        } catch {
            guard accepts(token) else { return }
            print("[SyncCoordinator] 同步失败: \(error.localizedDescription)")
            appendSyncHistory(
                status: "failure",
                message: error.localizedDescription,
                startedAt: historyStartedAt,
                uploadedFile: uploadedFile,
                downloadedFiles: downloadedFiles,
                localChanges: localChanges,
                remoteChanges: remoteChanges
            )
            updateProgress("同步失败", step: syncProgress.step, total: syncProgress.total, detail: error.localizedDescription)
            finishSync(status: .failure(error.localizedDescription), markSuccess: false)
        }
    }

    private nonisolated static func latestRecordsByID(_ records: [CardSyncRecord]) -> [String: CardSyncRecord] {
        records.reduce(into: [:]) { result, record in
            guard !record.cardId.isEmpty else { return }
            if let existing = result[record.cardId] {
                result[record.cardId] = CardSyncMergeEngine.winner(existing, record)
            } else {
                result[record.cardId] = record
            }
        }
    }

    private nonisolated static func normalizedCard(_ card: SharedCard) -> SharedCard {
        var normalized = card
        if normalized.id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            normalized.id = UUID().uuidString
        }
        normalized.cardCategory = normalized.cardCategory == "debit" ? "debit" : "credit"
        return normalized
    }

    private func ensureSyncNotCancelled() throws {
        if cancelRequested || isSuspended || readLock() || Task.isCancelled ||
            WalletSession.current.map({ !accepts($0) }) != false {
            throw CancellationError()
        }
    }

    private func updateProgress(
        _ phase: String,
        step: Int,
        total: Int,
        detail: String,
        totalBytes: Int64? = nil,
        downloadedBytes: Int64? = nil,
        throttleByteUpdate: Bool = false
    ) {
        guard !isSuspended, !readLock() else { return }
        if throttleByteUpdate {
            let now = Date()
            if now.timeIntervalSince(lastByteProgressEmitAt) < 0.25,
               let downloaded = downloadedBytes,
               let totalBytes,
               downloaded < totalBytes {
                return
            }
            lastByteProgressEmitAt = now
        }
        telemetry.syncProgress = SyncProgress(
            phase: phase,
            step: step,
            total: total,
            detail: detail,
            totalBytes: totalBytes,
            downloadedBytes: downloadedBytes
        )
    }

    private func appendSyncHistory(
        status: String,
        message: String,
        startedAt: Date,
        uploadedFile: String?,
        downloadedFiles: [String],
        localChanges: [CardChangeDetail],
        remoteChanges: [CardChangeDetail]
    ) {
        let entry = SyncHistoryEntry(
            startedAt: startedAt,
            status: status,
            message: message,
            durationSeconds: currentSyncDuration(),
            uploadedFile: uploadedFile,
            downloadedFiles: downloadedFiles,
            localChanges: Array(localChanges.prefix(20)),
            remoteChanges: Array(remoteChanges.prefix(20))
        )
        syncHistory.insert(entry, at: 0)
        if syncHistory.count > 40 {
            syncHistory.removeLast(syncHistory.count - 40)
        }
        saveSyncHistory()
    }

    private var historyWriteTask: Task<Void, Never>?
    private var historyAvailable = false
    private func saveSyncHistory() {
        guard historyAvailable, accepts(session) else { return }
        let entries = syncHistory, writer = writeHistory, token = session
        let previous = historyWriteTask
        historyWriteTask = Task { [weak self] in
            await previous?.value
            guard let self else { return }
            do { try await self.storage.perform { try token.check(); try writer(entries) } }
            catch {
                if self.accepts(token) { self.historyAvailable = false }
            }
        }
    }

    private nonisolated static func snapshotDate(fromFilename filename: String) -> Date? {
        let prefix = filename.components(separatedBy: "---").first ?? filename
        let utcFormatter = DateFormatter()
        utcFormatter.locale = Locale(identifier: "en_US_POSIX")
        utcFormatter.timeZone = TimeZone(secondsFromGMT: 0)
        utcFormatter.dateFormat = "yyyy-MM-dd'T'HH-mm-ss-SSS'Z'"
        if let date = utcFormatter.date(from: prefix) {
            return date
        }

        let localFormatter = DateFormatter()
        localFormatter.locale = Locale(identifier: "en_US_POSIX")
        localFormatter.dateFormat = "yyyy-MM-dd-HH-mm-ss-SSS"
        return localFormatter.date(from: prefix)
    }

    private nonisolated static func recentLocalChanges(records: [CardSyncRecord], since: Date?) -> [CardChangeDetail] {
        let cutoff = since ?? .distantPast
        let latestRecords = records.reduce(into: [String: CardSyncRecord]()) { result, record in
            guard !record.cardId.isEmpty else { return }
            if let existing = result[record.cardId] {
                result[record.cardId] = CardSyncMergeEngine.winner(existing, record)
            } else {
                result[record.cardId] = record
            }
        }

        return latestRecords.values.compactMap { record in
            let changedAt = SyncTimestamp.date(from: record.changedAt) ?? .distantPast
            guard changedAt > cutoff else { return nil }
            switch record.state {
            case .active:
                guard let card = record.card else { return nil }
                let fields = [
                    FieldChangeDetail(label: "发卡行", oldValue: "云端旧值", newValue: displayValue(card.bank)),
                    FieldChangeDetail(label: "别名", oldValue: "云端旧值", newValue: displayValue(card.alias)),
                    FieldChangeDetail(label: "卡号", oldValue: "云端旧值", newValue: maskedCardNumber(card.cardNumber))
                ]
                return CardChangeDetail(kind: "本机修改", cardId: record.cardId, cardName: cardDisplayName(card), fields: fields)
            case .deleted:
                return CardChangeDetail(
                    kind: "本机删除",
                    cardId: record.cardId,
                    cardName: record.cardId,
                    fields: [FieldChangeDetail(label: "状态", oldValue: "已存在", newValue: "已删除")]
                )
            }
        }
        .sorted { $0.cardName < $1.cardName }
    }

    private nonisolated static func cardChanges(before: [SharedCard], after: [SharedCard], kind: String) -> [CardChangeDetail] {
        let beforeByID = Dictionary(uniqueKeysWithValues: before.map { ($0.id, $0) })
        let afterByID = Dictionary(uniqueKeysWithValues: after.map { ($0.id, $0) })
        let ids = Set(beforeByID.keys).union(afterByID.keys)

        return ids.compactMap { id in
            let oldCard = beforeByID[id]
            let newCard = afterByID[id]
            if oldCard == nil, let newCard {
                return CardChangeDetail(
                    kind: kind,
                    cardId: id,
                    cardName: cardDisplayName(newCard),
                    fields: [FieldChangeDetail(label: "状态", oldValue: "无", newValue: "新增")]
                )
            }
            if newCard == nil, let oldCard {
                return CardChangeDetail(
                    kind: kind,
                    cardId: id,
                    cardName: cardDisplayName(oldCard),
                    fields: [FieldChangeDetail(label: "状态", oldValue: "已存在", newValue: "已删除")]
                )
            }
            guard let oldCard, let newCard else { return nil }
            let fields = fieldChanges(from: oldCard, to: newCard)
            guard !fields.isEmpty else { return nil }
            return CardChangeDetail(kind: kind, cardId: id, cardName: cardDisplayName(newCard), fields: fields)
        }
        .sorted { $0.cardName < $1.cardName }
    }

    private nonisolated static func fieldChanges(from oldCard: SharedCard, to newCard: SharedCard) -> [FieldChangeDetail] {
        var fields: [FieldChangeDetail] = []
        appendField(&fields, label: "发卡行", oldValue: oldCard.bank, newValue: newCard.bank)
        appendField(&fields, label: "别名", oldValue: oldCard.alias, newValue: newCard.alias)
        appendField(&fields, label: "卡类别", oldValue: categoryText(oldCard.cardCategory), newValue: categoryText(newCard.cardCategory))
        appendField(&fields, label: "发卡国家", oldValue: oldCard.country, newValue: newCard.country)
        appendField(&fields, label: "卡号", oldValue: maskedCardNumber(oldCard.cardNumber), newValue: maskedCardNumber(newCard.cardNumber))
        appendField(&fields, label: "卡级别", oldValue: oldCard.level, newValue: newCard.level)
        appendField(&fields, label: "币种", oldValue: oldCard.type, newValue: newCard.type)
        appendField(&fields, label: "额度", oldValue: amountText(oldCard.limit), newValue: amountText(newCard.limit))
        appendField(&fields, label: "有效期", oldValue: oldCard.valid, newValue: newCard.valid)
        appendField(&fields, label: "年费", oldValue: amountText(oldCard.annualFee), newValue: amountText(newCard.annualFee))
        appendField(&fields, label: "共享额度", oldValue: oldCard.isSharedLimit ? "是" : "否", newValue: newCard.isSharedLimit ? "是" : "否")
        appendField(&fields, label: "收藏", oldValue: oldCard.isFavorite ? "已收藏" : "未收藏", newValue: newCard.isFavorite ? "已收藏" : "未收藏")
        return Array(fields.prefix(9))
    }

    private nonisolated static func appendField(
        _ fields: inout [FieldChangeDetail],
        label: String,
        oldValue: String?,
        newValue: String?
    ) {
        let old = displayValue(oldValue)
        let new = displayValue(newValue)
        guard old != new else { return }
        fields.append(FieldChangeDetail(label: label, oldValue: old, newValue: new))
    }

    private nonisolated static func displayValue(_ value: String?) -> String {
        let trimmed = (value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "空" : trimmed
    }

    private nonisolated static func amountText(_ value: Double?) -> String {
        guard let value, value.isFinite else { return "空" }
        if value.rounded() == value && value >= Double(Int64.min) && value < Double(Int64.max) {
            return String(Int64(value))
        }
        return String(format: "%.2f", value)
    }

    private nonisolated static func categoryText(_ value: String) -> String {
        value == "debit" ? "储蓄卡" : "信用卡"
    }

    private nonisolated static func maskedCardNumber(_ value: String) -> String {
        let digits = value.filter(\.isNumber)
        guard !digits.isEmpty else { return "空" }
        return "•••• \(digits.suffix(4))"
    }

    private nonisolated static func cardDisplayName(_ card: SharedCard) -> String {
        let bank = displayValue(card.bank)
        let alias = displayValue(card.alias)
        if alias == "空" {
            return "\(bank) / \(maskedCardNumber(card.cardNumber))"
        }
        return "\(bank) / \(alias)"
    }

    private func getBackupList(allowsCellularAccess: Bool) async throws -> [WebDAVBackupFile] {
        try await withCheckedThrowingContinuation { continuation in
            WebDAVClient.shared.getBackupList(allowsCellularAccess: allowsCellularAccess) { result in
                continuation.resume(with: result)
            }
        }
    }

    private func canSkipSnapshotDownload(automaticFiles: [WebDAVBackupFile], forceUpload: Bool) -> Bool {
        guard !forceUpload,
              !ledger.pendingWebDAVUpload,
              !ledger.records.isEmpty,
              let newestFilename = automaticFiles.first?.filename else {
            return false
        }
        let recent = automaticFiles.prefix(Self.maxSnapshotsToMerge)
        let processedSet = Set(ledger.processedWebDAVSnapshotFilenames)
        if recent.allSatisfy({ processedSet.contains($0.filename) }) {
            return true
        }
        return newestFilename == ledger.lastWebDAVSnapshotFilename
    }

    private nonisolated static let concurrentSnapshotWindowSeconds: TimeInterval = 15 * 60
    private nonisolated static let maxConcurrentDownloads = 2

    enum SnapshotReadFailure: Error, Sendable {
        case download(Error)
        case decrypt
        case format
    }

    private struct SnapshotSyncError: LocalizedError, Sendable {
        let message: String
        var errorDescription: String? { message }
    }

    /// 每份 SyncV4 都是全量快照；无论空库恢复还是增量同步，均仅读取最新未读快照
    /// 以及 15 分钟并发窗口内来自不同端的未读快照，避免重复下载历史大快照。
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

    private nonisolated static func downloadSnapshots(
        files: [WebDAVBackupFile],
        syncPassword: String,
        allowsCellularAccess: Bool,
        onProgress: @escaping @Sendable (Int64) -> Void
    ) async -> (snapshots: [WebDAVSyncSnapshotV4], failures: [SnapshotReadFailure]) {
        await withTaskGroup(of: Result<WebDAVSyncSnapshotV4, SnapshotReadFailure>.self) { group in
            var nextIndex = 0
            let initialCount = min(Self.maxConcurrentDownloads, files.count)

            func enqueueNext() {
                guard nextIndex < files.count else { return }
                let file = files[nextIndex]
                nextIndex += 1
                group.addTask(priority: .utility) {
                    let downloadedForThisFile = ProgressBox(value: 0)
                    let fileProgress: @Sendable (Int64) -> Void = { delta in
                        downloadedForThisFile.value += delta
                        onProgress(delta)
                    }
                    let result = await downloadSnapshot(
                        file: file,
                        syncPassword: syncPassword,
                        allowsCellularAccess: allowsCellularAccess,
                        onProgress: fileProgress
                    )
                    if case .success = result {
                        let remaining = file.size - downloadedForThisFile.value
                        if remaining > 0 {
                            onProgress(remaining)
                        }
                    }
                    return result
                }
            }

            for _ in 0..<initialCount {
                enqueueNext()
            }

            var snapshots: [WebDAVSyncSnapshotV4] = []
            var failures: [SnapshotReadFailure] = []
            for await result in group {
                switch result {
                case .success(let snapshot):
                    snapshots.append(snapshot)
                case .failure(let failure):
                    failures.append(failure)
                }
                enqueueNext()
            }
            return (snapshots, failures)
        }
    }

    private nonisolated static func downloadSnapshot(
        file: WebDAVBackupFile,
        syncPassword: String,
        allowsCellularAccess: Bool,
        onProgress: (@Sendable (Int64) -> Void)? = nil
    ) async -> Result<WebDAVSyncSnapshotV4, SnapshotReadFailure> {
        let cipherText: String
        do {
            cipherText = try await withCheckedThrowingContinuation { continuation in
                WebDAVClient.shared.downloadBackup(
                    filename: file.filename,
                    allowsCellularAccess: allowsCellularAccess,
                    onProgress: onProgress
                ) { result in
                    continuation.resume(with: result)
                }
            }
        } catch {
            return .failure(.download(error))
        }
        do {
            try WalletSession.current?.check()
            try Task.checkCancellation()
        } catch {
            return .failure(.download(error))
        }
        return await Self.decodeSnapshot(cipherText: cipherText, syncPassword: syncPassword)
    }

    private func uploadConsolidatedSnapshot(
        records: [CardSyncRecord],
        downloadedSnapshots: [WebDAVSyncSnapshotV4],
        downloadedFilenames: [String],
        syncPassword: String,
        allowsCellularAccess: Bool
    ) async throws -> String {
        guard let token = WalletSession.current, accepts(token) else { throw CancellationError() }
        let prepared = try await Self.prepareUploadSnapshot(records: records, syncPassword: syncPassword)
        try ensureSyncNotCancelled()
        let uploadSize = Int64(prepared.cipherText.data(using: .utf8)?.count ?? 0)

        let progressBox = ProgressBox()
        updateProgress(
            "上传合并快照",
            step: 5,
            total: 6,
            detail: "正在写入 WebDAV 加密快照",
            totalBytes: uploadSize,
            downloadedBytes: progressBox.value
        )

        try await withCheckedThrowingContinuation { continuation in
            WebDAVClient.shared.uploadBackup(
                filename: prepared.filename,
                cipherText: prepared.cipherText,
                allowsCellularAccess: allowsCellularAccess,
                onProgress: { [weak self] bytesSent in
                    guard let self else { return }
                    DispatchQueue.main.async {
                        guard self.accepts(token) else { return }
                        progressBox.value = bytesSent
                        self.updateProgress(
                            "上传合并快照",
                            step: 5,
                            total: 6,
                            detail: "正在写入 WebDAV 加密快照",
                            totalBytes: uploadSize,
                            downloadedBytes: progressBox.value,
                            throttleByteUpdate: true
                        )
                    }
                }
            ) { result in
                continuation.resume(with: result)
            }
        }

        updateProgress(
            "上传合并快照",
            step: 5,
            total: 6,
            detail: "正在写入 WebDAV 加密快照",
            totalBytes: uploadSize,
            downloadedBytes: uploadSize
        )

        try ensureSyncNotCancelled()
        try await updateLedger { candidate in
            candidate.processedWebDAVSnapshotIDs.formUnion(downloadedSnapshots.map(\.snapshotId))
            candidate.processedWebDAVSnapshotIDs.insert(prepared.snapshot.snapshotId)
            candidate.rememberProcessedSnapshotFilenames(downloadedFilenames + [prepared.filename])
            candidate.lastWebDAVSnapshotFilename = prepared.filename
            candidate.pendingWebDAVUpload = CardSyncMergeEngine.merge([candidate.records]) != CardSyncMergeEngine.merge([records])
        }
        try ensureSyncNotCancelled()
        print("[SyncCoordinator] 已上传 WebDAV 快照: \(prepared.filename), pending=\(ledger.pendingWebDAVUpload)")
        return prepared.filename
    }

    private func recordProcessedSnapshots(
        _ snapshots: [WebDAVSyncSnapshotV4],
        downloadedFilenames: [String],
        newestFilename: String?,
        snapshotRevision: Int,
        allowUpdatingLastFilename: Bool = false
    ) async throws {
        try await updateLedger { candidate in
            candidate.processedWebDAVSnapshotIDs.formUnion(snapshots.map(\.snapshotId))
            candidate.rememberProcessedSnapshotFilenames(downloadedFilenames)
            if allowUpdatingLastFilename { candidate.lastWebDAVSnapshotFilename = newestFilename }
            candidate.pendingWebDAVUpload = localRevision != snapshotRevision
        }
        try ensureSyncNotCancelled()
        if ledger.pendingWebDAVUpload { queuedForceUpload = true }
    }

    private nonisolated static func decodeSnapshot(
        cipherText: String,
        syncPassword: String
    ) async -> Result<WebDAVSyncSnapshotV4, SnapshotReadFailure> {
        let token = WalletSession.current
        return await Task.detached(priority: .utility) {
            do {
                try token?.check()
            } catch {
                return .failure(.download(error))
            }
            let json: String
            do {
                json = try CryptoManager.decryptSyncEnvelopeV4(envelopeText: cipherText, password: syncPassword)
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
            do {
                try token?.check()
            } catch {
                return .failure(.download(error))
            }
            return .success(snapshot)
        }.value
    }

    private nonisolated static func prepareMerge(localRecords: [CardSyncRecord], remoteRecords: [CardSyncRecord]) async -> PreparedSyncMerge {
        await Task.detached(priority: .utility) {
            let mergedRecords = CardSyncMergeEngine.merge([localRecords, remoteRecords])
            let localMergedRecords = CardSyncMergeEngine.merge([localRecords])
            return PreparedSyncMerge(mergedRecords: mergedRecords, changedByRemote: mergedRecords != localMergedRecords)
        }.value
    }

    private nonisolated static func prepareUploadSnapshot(records: [CardSyncRecord], syncPassword: String) async throws -> PreparedWebDAVUpload {
        let token = WalletSession.current
        return try await Task.detached(priority: .utility) {
            try token?.check()
            let snapshot = WebDAVSyncSnapshotV4(source: "ios", records: records)
            let data = try JSONEncoder().encode(snapshot)
            guard let json = String(data: data, encoding: .utf8) else { throw WebDAVError.xmlParsingFailed }
            let cipherText = try CryptoManager.encryptSyncEnvelopeV4(plainText: json, password: syncPassword)
            try token?.check()
            let filename = syncSnapshotFilename(recordCount: CardSyncMergeEngine.activeCards(from: records).count)
            return PreparedWebDAVUpload(snapshot: snapshot, cipherText: cipherText, filename: filename)
        }.value
    }

    private nonisolated static func syncSnapshotFilename(recordCount: Int) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        // 统一使用 UTC，与 Web/Android 端文件名格式一致，避免多端排序歧义
        formatter.timeZone = TimeZone(secondsFromGMT: 0)
        formatter.dateFormat = "yyyy-MM-dd'T'HH-mm-ss-SSS'Z'"
        return "\(formatter.string(from: Date()))---(\(recordCount))[SyncV4][iOS][自].json"
    }

    private func pruneAutomaticSnapshots(from files: [WebDAVBackupFile], excluding protectedFilename: String) {
        let otherAutomaticFiles = files
            .filter { $0.filename != protectedFilename && $0.filename.contains("[SyncV4]") && $0.filename.contains("[自]") }
            .sorted {
                let leftDate = $0.lastModifiedDate ?? .distantPast
                let rightDate = $1.lastModifiedDate ?? .distantPast
                if leftDate != rightDate { return leftDate > rightDate }
                return $0.filename > $1.filename
            }
        guard otherAutomaticFiles.count > 4 else { return }
        for file in otherAutomaticFiles.dropFirst(4) {
            WebDAVClient.shared.deleteBackup(filename: file.filename) { _ in }
        }
    }

    private func startSyncTiming() {
        syncStartedAt = Date()
        telemetry.syncElapsedSeconds = 0
        lastSyncDurationSeconds = nil
        lastByteProgressEmitAt = .distantPast
        elapsedTimer?.invalidate()
        let token = session
        elapsedTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self, self.accepts(token) else { return }
                guard let startedAt = self.syncStartedAt else { return }
                self.telemetry.syncElapsedSeconds = max(0, Date().timeIntervalSince(startedAt))
            }
        }
    }

    private func currentSyncDuration() -> TimeInterval {
        syncStartedAt.map { max(0, Date().timeIntervalSince($0)) } ?? telemetry.syncElapsedSeconds
    }

    @discardableResult
    private func finishSyncTiming() -> TimeInterval {
        let duration = currentSyncDuration()
        elapsedTimer?.invalidate()
        elapsedTimer = nil
        syncStartedAt = nil
        telemetry.syncElapsedSeconds = 0
        lastSyncDurationSeconds = duration
        return duration
    }

    private func finishSync(status: SyncStatus, markSuccess: Bool, continueQueued: Bool = true) {
        let duration = finishSyncTiming()
        isSynchronizing = false
        syncStatus = status
        if markSuccess {
            let now = Date()
            lastSyncAt = now
            persistLastSyncMetadata(date: now, duration: duration)
        }

        let shouldContinue = continueQueued && markSuccess && !isSuspended && (queuedForceUpload || ledger.pendingWebDAVUpload)
        let shouldContinueOnCellular = queuedCellularOverride || activeCellularOverride
        queuedForceUpload = false
        queuedCellularOverride = false
        activeCellularOverride = false
        cancelRequested = false
        if shouldContinue {
            let trigger: SyncTrigger = shouldContinueOnCellular
                ? .manual(cellularConfirmed: true)
                : .automatic
            enqueueSync(forceUpload: true, trigger: trigger)
        }
    }

    private func restoreLastSyncMetadata() {
        let timestamp = defaults.double(forKey: Self.lastSyncAtKey)
        if timestamp > 0 {
            lastSyncAt = Date(timeIntervalSince1970: timestamp / 1000)
        }
        let duration = defaults.double(forKey: Self.lastSyncDurationKey)
        if duration > 0 {
            lastSyncDurationSeconds = duration
        }
    }

    private func persistLastSyncMetadata(date: Date, duration: TimeInterval) {
        defaults.set(date.timeIntervalSince1970 * 1000, forKey: Self.lastSyncAtKey)
        defaults.set(duration, forKey: Self.lastSyncDurationKey)
    }
}
