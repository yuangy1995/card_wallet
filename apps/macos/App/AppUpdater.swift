import SwiftUI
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

    private var checkCancellation: (() -> Void)?
    private var downloadCancellation: (() -> Void)?
    private var updateChoiceReply: ((SPUUserUpdateChoice) -> Void)?
    private var installReply: ((SPUUserUpdateChoice) -> Void)?
    private var permissionReply: ((SUUpdatePermissionResponse) -> Void)?
    private var acknowledgementReply: (() -> Void)?
    private var retryTerminationHandler: (() -> Void)?
    private var activeVersion: String?
    private var downloadedBytes: Int64 = 0
    private var expectedBytes: Int64 = 0

    init() {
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

    func checkForUpdates(presentModal: Bool = false) {
        if presentModal { isShowingModal = true }
        updater?.checkForUpdates()
    }

    func cancelCurrentOperation() {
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
            reply(.install)
        } else if let reply = installReply {
            installReply = nil
            reply(.install)
        }
    }

    func skipAvailableUpdate() {
        if let reply = updateChoiceReply {
            updateChoiceReply = nil
            reply(.skip)
            phase = .idle
            isShowingModal = false
        }
    }

    func dismissForNow() {
        if let reply = updateChoiceReply {
            updateChoiceReply = nil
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
        isShowingModal = false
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
        retryTerminationHandler?()
    }

    private func acknowledgeAndDismiss() {
        if let ack = acknowledgementReply {
            acknowledgementReply = nil
            ack()
        }
        phase = .idle
        isShowingModal = false
    }

    // MARK: - 供 WalletSparkleUserDriver 回调的状态更新方法
    fileprivate func handlePermissionRequest(_ reply: @escaping (SUUpdatePermissionResponse) -> Void) {
        permissionReply = reply
        phase = .permissionRequest
        isShowingModal = true
    }

    fileprivate func handleUserInitiatedCheck(cancellation: @escaping () -> Void) {
        clearPendingCallbacks()
        checkCancellation = cancellation
        phase = .checking
    }

    fileprivate func handleUpdateFound(item: SUAppcastItem, state: SPUUserUpdateState, reply: @escaping (SPUUserUpdateChoice) -> Void) {
        checkCancellation = nil
        activeVersion = item.displayVersionString
        updateChoiceReply = reply
        let notes = Self.plainReleaseNotes(from: item.itemDescription)
        phase = .updateAvailable(
            version: item.displayVersionString,
            releaseNotes: notes,
            infoURL: item.infoURL,
            isInformationOnly: item.isInformationOnlyUpdate
        )
        isShowingModal = true
    }

    fileprivate func handleReleaseNotesDownloaded(_ data: SPUDownloadData) {
        guard case let .updateAvailable(version, _, infoURL, isInfoOnly) = phase else { return }
        if let text = String(data: data.data, encoding: .utf8) {
            let cleaned = Self.plainReleaseNotes(from: text)
            if !cleaned.isEmpty {
                phase = .updateAvailable(version: version, releaseNotes: cleaned, infoURL: infoURL, isInformationOnly: isInfoOnly)
            }
        }
    }

    fileprivate func handleUpdateNotFound(error: Error, acknowledgement: @escaping () -> Void) {
        checkCancellation = nil
        acknowledgementReply = acknowledgement
        let latest = (error as NSError).userInfo[SPULatestAppcastItemFoundKey] as? SUAppcastItem
        phase = .upToDate(latestVersion: latest?.displayVersionString)
        // 立刻通知 Sparkle 结束检查会话，保留界面上的「已是最新版本」提示供用户查看
        acknowledgementReply = nil
        acknowledgement()
    }

    fileprivate func handleUpdaterError(_ error: Error, acknowledgement: @escaping () -> Void) {
        checkCancellation = nil
        downloadCancellation = nil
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

    fileprivate func handleDownloadInitiated(cancellation: @escaping () -> Void) {
        downloadCancellation = cancellation
        downloadedBytes = 0
        expectedBytes = 0
        phase = .downloading(received: 0, expected: 0)
        isShowingModal = true
    }

    fileprivate func handleExpectedContentLength(_ length: UInt64) {
        expectedBytes = Int64(min(length, UInt64(Int64.max)))
        phase = .downloading(received: downloadedBytes, expected: expectedBytes)
    }

    fileprivate func handleDownloadReceivedData(_ length: UInt64) {
        downloadedBytes += Int64(min(length, UInt64(Int64.max)))
        phase = .downloading(received: downloadedBytes, expected: expectedBytes)
    }

    fileprivate func handleStartExtracting() {
        downloadCancellation = nil
        phase = .extracting(progress: 0)
    }

    fileprivate func handleExtractionProgress(_ progress: Double) {
        phase = .extracting(progress: min(max(progress, 0), 1))
    }

    fileprivate func handleReadyToInstall(_ reply: @escaping (SPUUserUpdateChoice) -> Void) {
        installReply = reply
        phase = .readyToInstall(version: activeVersion)
        isShowingModal = true
    }

    fileprivate func handleInstalling(retryTerminating: @escaping () -> Void) {
        retryTerminationHandler = retryTerminating
        phase = .installing
    }

    fileprivate func handleInstalled(acknowledgement: @escaping () -> Void) {
        phase = .idle
        isShowingModal = false
        acknowledgement()
    }

    fileprivate func handleDismissInstallation() {
        clearPendingCallbacks()
        if case .upToDate = phase { return }
        if case .error = phase { return }
        phase = .idle
        isShowingModal = false
    }

    fileprivate func handleFocus() {
        if phase != .idle { isShowingModal = true }
    }

    private func clearPendingCallbacks() {
        checkCancellation = nil
        downloadCancellation = nil
        updateChoiceReply = nil
        installReply = nil
        permissionReply = nil
        acknowledgementReply = nil
        retryTerminationHandler = nil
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
        owner?.handleInstalling(retryTerminating: retryTerminatingApplication)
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
