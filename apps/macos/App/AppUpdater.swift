import SwiftUI
import AppKit
import Sparkle

/// 跟随当前皮肤与深浅色主题的软件更新状态机与 Sparkle 驱动。
@MainActor
final class AppUpdater: ObservableObject {
    enum Phase: Equatable {
        case idle
        case checking
        case upToDate(latestVersion: String?)
        case updateAvailable(version: String, releaseNotes: String, infoURL: URL?, isInformationOnly: Bool)
        case downloading(received: Int64, expected: Int64)
        case extracting(progress: Double)
        case readyToInstall(version: String?)
        case installing
        case permissionRequest
        case error(String)
    }

    @Published private(set) var canCheckForUpdates = false
    @Published private(set) var phase: Phase = .idle
    @Published var isShowingModal = false

    private var updater: SPUUpdater?
    private var userDriver: WalletSparkleUserDriver?
    private let dismissAttachedSheetsAction: @MainActor () -> Void
    private let requestTerminationAction: @MainActor () -> Void
    private let terminationFallbackDelay: Duration

    private var checkCancellation: (() -> Void)?
    private var downloadCancellation: (() -> Void)?
    private var updateChoiceReply: ((SPUUserUpdateChoice) -> Void)?
    private var installReply: ((SPUUserUpdateChoice) -> Void)?
    private var permissionReply: ((SUUpdatePermissionResponse) -> Void)?
    private var acknowledgementReply: (() -> Void)?
    private var retryTerminationHandler: (() -> Void)?
    private var terminationFallbackTask: Task<Void, Never>?
    private var activeVersion: String?
    private var pendingUpdateStage: SPUUserUpdateStage = .notDownloaded
    private var isInlineSettingsVisible = false
    private var downloadedBytes: Int64 = 0
    private var expectedBytes: Int64 = 0

    convenience init() {
        self.init(startSparkle: true)
    }

    init(
        startSparkle: Bool,
        dismissAttachedSheets: (@MainActor () -> Void)? = nil,
        requestTermination: (@MainActor () -> Void)? = nil,
        terminationFallbackDelay: Duration = .milliseconds(450)
    ) {
        self.dismissAttachedSheetsAction = dismissAttachedSheets ?? { WalletWindowTerminationHelper.dismissAllAttachedSheets() }
        self.requestTerminationAction = requestTermination ?? { NSApplication.shared.terminate(nil) }
        self.terminationFallbackDelay = terminationFallbackDelay

        guard startSparkle else { return }

        let driver = WalletSparkleUserDriver(owner: self)
        self.userDriver = driver
        let updater = SPUUpdater(
            hostBundle: Bundle.main,
            applicationBundle: Bundle.main,
            userDriver: driver,
            delegate: nil
        )
        self.updater = updater
        do {
            try updater.start()
        } catch {
            phase = .error(error.localizedDescription)
        }
        updater.publisher(for: \.canCheckForUpdates)
            .assign(to: &$canCheckForUpdates)
    }

    func setInlineSettingsVisible(_ visible: Bool) {
        isInlineSettingsVisible = visible
    }

    func checkForUpdates(presentModal: Bool = false) {
        if presentModal && !isInlineSettingsVisible { isShowingModal = true }
        updater?.checkForUpdates()
    }

    func cancelCurrentOperation() {
        terminationFallbackTask?.cancel()
        terminationFallbackTask = nil
        if let cancel = checkCancellation {
            checkCancellation = nil
            cancel()
        }
        if let cancel = downloadCancellation {
            downloadCancellation = nil
            cancel()
        }
        acknowledgeAndDismiss()
    }

    func installAvailableUpdate() {
        if let reply = updateChoiceReply {
            updateChoiceReply = nil
            let willTerminateImmediately = pendingUpdateStage == .installing
            pendingUpdateStage = .notDownloaded
            if willTerminateImmediately {
                phase = .installing
                // 必须在通知 Sparkle 退出前先同步关闭所有模态 Sheet，避免 AppKit 拦截 kAEQuitApplication。
                closeModalAndDismissSheets()
            }
            reply(.install)
        } else if let reply = installReply {
            installReply = nil
            phase = .installing
            // 先同步移除附着在主窗口上的 Sheet，再触发 Sparkle Stage 2 退出重启。
            closeModalAndDismissSheets()
            reply(.install)
        }
    }

    func skipAvailableUpdate() {
        if let reply = updateChoiceReply {
            updateChoiceReply = nil
            pendingUpdateStage = .notDownloaded
            reply(.skip)
            phase = .idle
            isShowingModal = false
        }
    }

    func dismissForNow() {
        consumePendingDismissibleCallbacks()
        isShowingModal = false
        if case .error = phase { phase = .idle }
        if case .upToDate = phase { phase = .idle }
    }

    /// 当更新弹窗被 Esc 等方式关闭时，确保挂起的 Sparkle 回调及时返回，避免更新会话锁死。
    func handleModalDismissed() {
        consumePendingDismissibleCallbacks()
        if case .error = phase { phase = .idle }
        if case .upToDate = phase { phase = .idle }
    }

    func respondToPermission(automaticChecks: Bool) {
        if let reply = permissionReply {
            permissionReply = nil
            reply(SUUpdatePermissionResponse(automaticUpdateChecks: automaticChecks, sendSystemProfile: false))
        }
        phase = .idle
        isShowingModal = false
    }

    func retryTermination() {
        scheduleApplicationTermination(triggerSparkleRetry: true)
    }

    private func acknowledgeAndDismiss() {
        if let ack = acknowledgementReply {
            acknowledgementReply = nil
            ack()
        }
        phase = .idle
        isShowingModal = false
    }

    private func consumePendingDismissibleCallbacks() {
        if let reply = updateChoiceReply {
            updateChoiceReply = nil
            pendingUpdateStage = .notDownloaded
            reply(.dismiss)
        } else if let reply = installReply {
            installReply = nil
            reply(.dismiss)
        } else if let ack = acknowledgementReply {
            acknowledgementReply = nil
            ack()
        } else if let perm = permissionReply {
            permissionReply = nil
            perm(SUUpdatePermissionResponse(automaticUpdateChecks: true, sendSystemProfile: false))
        }
    }

    private func closeModalAndDismissSheets() {
        if isShowingModal {
            isShowingModal = false
        }
        dismissAttachedSheetsAction()
    }

    private func scheduleApplicationTermination(triggerSparkleRetry: Bool) {
        terminationFallbackTask?.cancel()
        closeModalAndDismissSheets()
        if triggerSparkleRetry {
            retryTerminationHandler?()
        }
        let delay = triggerSparkleRetry ? min(terminationFallbackDelay, .milliseconds(100)) : terminationFallbackDelay
        terminationFallbackTask = Task { @MainActor [weak self] in
            if delay > .zero {
                try? await Task.sleep(for: delay)
            }
            guard !Task.isCancelled, let self, self.phase == .installing else { return }
            self.closeModalAndDismissSheets()
            self.requestTerminationAction()
        }
    }

    // MARK: - 供 WalletSparkleUserDriver 回调的状态更新方法
    func handlePermissionRequest(_ reply: @escaping (SUUpdatePermissionResponse) -> Void) {
        permissionReply = reply
        phase = .permissionRequest
        if !isInlineSettingsVisible { isShowingModal = true }
    }

    func handleUserInitiatedCheck(cancellation: @escaping () -> Void) {
        clearPendingCallbacks()
        checkCancellation = cancellation
        phase = .checking
    }

    func handleUpdateFound(item: SUAppcastItem, state: SPUUserUpdateState, reply: @escaping (SPUUserUpdateChoice) -> Void) {
        handleUpdateFound(
            version: item.displayVersionString,
            rawReleaseNotes: item.itemDescription,
            infoURL: item.infoURL,
            isInformationOnly: item.isInformationOnlyUpdate,
            stage: state.stage,
            reply: reply
        )
    }

    func handleUpdateFound(
        version: String,
        rawReleaseNotes: String?,
        infoURL: URL?,
        isInformationOnly: Bool,
        stage: SPUUserUpdateStage,
        reply: @escaping (SPUUserUpdateChoice) -> Void
    ) {
        checkCancellation = nil
        activeVersion = version
        pendingUpdateStage = stage
        updateChoiceReply = reply
        let notes = Self.plainReleaseNotes(from: rawReleaseNotes)
        phase = .updateAvailable(
            version: version,
            releaseNotes: notes,
            infoURL: infoURL,
            isInformationOnly: isInformationOnly
        )
        if !isInlineSettingsVisible { isShowingModal = true }
    }

    func handleReleaseNotesDownloaded(_ data: SPUDownloadData) {
        guard case let .updateAvailable(version, _, infoURL, isInfoOnly) = phase else { return }
        if let text = String(data: data.data, encoding: .utf8) {
            let cleaned = Self.plainReleaseNotes(from: text)
            if !cleaned.isEmpty {
                phase = .updateAvailable(version: version, releaseNotes: cleaned, infoURL: infoURL, isInformationOnly: isInfoOnly)
            }
        }
    }

    func handleUpdateNotFound(error: Error, acknowledgement: @escaping () -> Void) {
        checkCancellation = nil
        acknowledgementReply = acknowledgement
        let latest = (error as NSError).userInfo[SPULatestAppcastItemFoundKey] as? SUAppcastItem
        phase = .upToDate(latestVersion: latest?.displayVersionString)
        // 立刻通知 Sparkle 结束检查会话，保留界面上的「已是最新版本」提示供用户查看
        acknowledgementReply = nil
        acknowledgement()
    }

    func handleUpdaterError(_ error: Error, acknowledgement: @escaping () -> Void) {
        terminationFallbackTask?.cancel()
        terminationFallbackTask = nil
        checkCancellation = nil
        downloadCancellation = nil
        pendingUpdateStage = .notDownloaded
        let nsError = error as NSError
        // 用户主动取消检查不报错误
        if nsError.domain == SUSparkleErrorDomain && nsError.code == Int(SUError.installationCanceledError.rawValue) {
            phase = .idle
            acknowledgement()
            return
        }
        phase = .error(error.localizedDescription)
        acknowledgement()
    }

    func handleDownloadInitiated(cancellation: @escaping () -> Void) {
        downloadCancellation = cancellation
        downloadedBytes = 0
        expectedBytes = 0
        phase = .downloading(received: 0, expected: 0)
        if !isInlineSettingsVisible { isShowingModal = true }
    }

    func handleExpectedContentLength(_ length: UInt64) {
        expectedBytes = Int64(min(length, UInt64(Int64.max)))
        phase = .downloading(received: downloadedBytes, expected: expectedBytes)
    }

    func handleDownloadReceivedData(_ length: UInt64) {
        downloadedBytes += Int64(min(length, UInt64(Int64.max)))
        phase = .downloading(received: downloadedBytes, expected: expectedBytes)
    }

    func handleStartExtracting() {
        downloadCancellation = nil
        phase = .extracting(progress: 0)
    }

    func handleExtractionProgress(_ progress: Double) {
        phase = .extracting(progress: min(max(progress, 0), 1))
    }

    func handleReadyToInstall(_ reply: @escaping (SPUUserUpdateChoice) -> Void) {
        installReply = reply
        phase = .readyToInstall(version: activeVersion)
        if !isInlineSettingsVisible { isShowingModal = true }
    }

    func handleInstalling(applicationTerminated: Bool, retryTerminating: @escaping () -> Void) {
        retryTerminationHandler = applicationTerminated ? nil : retryTerminating
        phase = .installing
        guard !applicationTerminated else { return }
        scheduleApplicationTermination(triggerSparkleRetry: false)
    }

    func handleInstalled(acknowledgement: @escaping () -> Void) {
        terminationFallbackTask?.cancel()
        terminationFallbackTask = nil
        phase = .idle
        isShowingModal = false
        acknowledgement()
    }

    func handleDismissInstallation() {
        clearPendingCallbacks()
        if case .upToDate = phase { return }
        if case .error = phase { return }
        phase = .idle
        isShowingModal = false
    }

    func handleFocus() {
        if phase == .installing {
            retryTermination()
        } else if phase != .idle && !isInlineSettingsVisible {
            isShowingModal = true
        }
    }

    private func clearPendingCallbacks() {
        terminationFallbackTask?.cancel()
        terminationFallbackTask = nil
        checkCancellation = nil
        downloadCancellation = nil
        updateChoiceReply = nil
        installReply = nil
        permissionReply = nil
        acknowledgementReply = nil
        retryTerminationHandler = nil
        pendingUpdateStage = .notDownloaded
    }

    private static func plainReleaseNotes(from raw: String?) -> String {
        guard let raw, !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return "" }
        let stripped = raw
            .replacingOccurrences(of: "<br\\s*/?>", with: "\n", options: .regularExpression)
            .replacingOccurrences(of: "</(p|li|div|h[1-6])>", with: "\n", options: .regularExpression)
            .replacingOccurrences(of: "<li[^>]*>", with: "• ", options: .regularExpression)
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "\n{3,}", with: "\n\n", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return stripped
    }
}

/// Sparkle 自定义 UI 驱动，将所有更新事件转发到跟随主题配色的 SwiftUI 界面，不再弹出系统纯白原生小窗。
@MainActor
private final class WalletSparkleUserDriver: NSObject, SPUUserDriver {
    weak var owner: AppUpdater?

    init(owner: AppUpdater) {
        self.owner = owner
    }

    func show(_ request: SPUUpdatePermissionRequest, reply: @escaping (SUUpdatePermissionResponse) -> Void) {
        owner?.handlePermissionRequest(reply)
    }

    func showUserInitiatedUpdateCheck(cancellation: @escaping () -> Void) {
        owner?.handleUserInitiatedCheck(cancellation: cancellation)
    }

    func showUpdateFound(with appcastItem: SUAppcastItem, state: SPUUserUpdateState, reply: @escaping (SPUUserUpdateChoice) -> Void) {
        owner?.handleUpdateFound(item: appcastItem, state: state, reply: reply)
    }

    func showUpdateReleaseNotes(with downloadData: SPUDownloadData) {
        owner?.handleReleaseNotesDownloaded(downloadData)
    }

    func showUpdateReleaseNotesFailedToDownloadWithError(_ error: Error) {}

    func showUpdateNotFoundWithError(_ error: Error, acknowledgement: @escaping () -> Void) {
        owner?.handleUpdateNotFound(error: error, acknowledgement: acknowledgement)
    }

    func showUpdaterError(_ error: Error, acknowledgement: @escaping () -> Void) {
        owner?.handleUpdaterError(error, acknowledgement: acknowledgement)
    }

    func showDownloadInitiated(cancellation: @escaping () -> Void) {
        owner?.handleDownloadInitiated(cancellation: cancellation)
    }

    func showDownloadDidReceiveExpectedContentLength(_ expectedContentLength: UInt64) {
        owner?.handleExpectedContentLength(expectedContentLength)
    }

    func showDownloadDidReceiveData(ofLength length: UInt64) {
        owner?.handleDownloadReceivedData(length)
    }

    func showDownloadDidStartExtractingUpdate() {
        owner?.handleStartExtracting()
    }

    func showExtractionReceivedProgress(_ progress: Double) {
        owner?.handleExtractionProgress(progress)
    }

    func showReady(toInstallAndRelaunch reply: @escaping (SPUUserUpdateChoice) -> Void) {
        owner?.handleReadyToInstall(reply)
    }

    func showInstallingUpdate(withApplicationTerminated applicationTerminated: Bool, retryTerminatingApplication: @escaping () -> Void) {
        owner?.handleInstalling(applicationTerminated: applicationTerminated, retryTerminating: retryTerminatingApplication)
    }

    func showUpdateInstalledAndRelaunched(_ relaunched: Bool, acknowledgement: @escaping () -> Void) {
        owner?.handleInstalled(acknowledgement: acknowledgement)
    }

    func dismissUpdateInstallation() {
        owner?.handleDismissInstallation()
    }

    func showUpdateInFocus() {
        owner?.handleFocus()
    }
}

struct CheckForUpdatesMenu: View {
    @ObservedObject var updater: AppUpdater

    var body: some View {
        Button("检查更新…") {
            updater.checkForUpdates(presentModal: true)
        }
        .disabled(!updater.canCheckForUpdates)
    }
}
