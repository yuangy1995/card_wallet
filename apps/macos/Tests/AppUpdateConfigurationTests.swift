import XCTest
import Sparkle
@testable import CreditCardMac

final class AppUpdateConfigurationTests: XCTestCase {
    func testUpdatesAreAvailableInSettingsNavigation() {
        XCTAssertTrue(WalletSettingsSection.allCases.contains(.updates))
        XCTAssertEqual(WalletSettingsSection.updates.rawValue, "软件更新")
        XCTAssertEqual(WalletSettingsSection.updates.icon, "arrow.down.circle")
    }
    func testReleaseFeedAndSigningKey() {
        let bundle = Bundle(for: AppUpdater.self)
        XCTAssertEqual(bundle.object(forInfoDictionaryKey: "SUFeedURL") as? String,
                       "https://github.com/yuangy1995/card_wallet/releases/latest/download/appcast.xml")
        let key = bundle.object(forInfoDictionaryKey: "SUPublicEDKey") as? String
        XCTAssertEqual(key.flatMap { Data(base64Encoded: $0) }?.count, 32)
    }

    func testChecksAreAutomaticButInstallationRequiresConfirmation() {
        let bundle = Bundle(for: AppUpdater.self)
        XCTAssertEqual(bundle.object(forInfoDictionaryKey: "SUEnableAutomaticChecks") as? Bool, true)
        XCTAssertEqual(bundle.object(forInfoDictionaryKey: "SUAutomaticallyUpdate") as? Bool, false)
        XCTAssertEqual(bundle.object(forInfoDictionaryKey: "SUEnableInstallerLauncherService") as? Bool, true)
    }

    @MainActor
    func testInstallReadyUpdateDismissesSheetsBeforeReplyingToSparkle() {
        var events: [String] = []
        let updater = AppUpdater(
            startSparkle: false,
            dismissAttachedSheets: { events.append("dismissSheets") },
            requestTermination: { events.append("terminate") },
            terminationFallbackDelay: .milliseconds(20)
        )

        updater.handleReadyToInstall { choice in
            events.append("reply:\(choice.rawValue)")
        }
        XCTAssertTrue(updater.isShowingModal)

        updater.installAvailableUpdate()
        // 即使系统同步回调 onDismiss，也不应重复发送 dismiss 取消安装。
        updater.handleModalDismissed()

        XCTAssertFalse(updater.isShowingModal)
        XCTAssertEqual(updater.phase, .installing)
        XCTAssertEqual(events, ["dismissSheets", "reply:\(SPUUserUpdateChoice.install.rawValue)"])
    }

    @MainActor
    func testInstallFoundUpdateInInstallingStageDismissesSheetsFirst() {
        var events: [String] = []
        let updater = AppUpdater(
            startSparkle: false,
            dismissAttachedSheets: { events.append("dismissSheets") },
            requestTermination: { events.append("terminate") },
            terminationFallbackDelay: .milliseconds(20)
        )

        updater.handleUpdateFound(
            version: "1.2.1",
            rawReleaseNotes: "修复升级",
            infoURL: nil,
            isInformationOnly: false,
            stage: .installing
        ) { choice in
            events.append("reply:\(choice.rawValue)")
        }
        XCTAssertTrue(updater.isShowingModal)

        updater.installAvailableUpdate()

        XCTAssertFalse(updater.isShowingModal)
        XCTAssertEqual(updater.phase, .installing)
        XCTAssertEqual(events, ["dismissSheets", "reply:\(SPUUserUpdateChoice.install.rawValue)"])
    }

    @MainActor
    func testHandleInstallingClosesModalAndTriggersFallbackTermination() async throws {
        var dismissCount = 0
        var terminateCount = 0
        let updater = AppUpdater(
            startSparkle: false,
            dismissAttachedSheets: { dismissCount += 1 },
            requestTermination: { terminateCount += 1 },
            terminationFallbackDelay: .milliseconds(20)
        )
        updater.isShowingModal = true

        updater.handleInstalling(applicationTerminated: false) {}

        XCTAssertFalse(updater.isShowingModal)
        XCTAssertEqual(updater.phase, .installing)
        XCTAssertGreaterThanOrEqual(dismissCount, 1)

        try await Task.sleep(for: .milliseconds(80))
        XCTAssertEqual(terminateCount, 1)
    }

    @MainActor
    func testHandleDismissInstallationCancelsFallbackTermination() async throws {
        var terminateCount = 0
        let updater = AppUpdater(
            startSparkle: false,
            dismissAttachedSheets: {},
            requestTermination: { terminateCount += 1 },
            terminationFallbackDelay: .milliseconds(60)
        )

        updater.handleInstalling(applicationTerminated: false) {}
        updater.handleDismissInstallation()

        try await Task.sleep(for: .milliseconds(100))
        XCTAssertEqual(terminateCount, 0)
        XCTAssertEqual(updater.phase, .idle)
    }

    @MainActor
    func testRetryTerminationAndFocusDuringInstallingDismissSheetsAndTerminate() async throws {
        var dismissCount = 0
        var sparkleRetryCount = 0
        var terminateCount = 0
        let updater = AppUpdater(
            startSparkle: false,
            dismissAttachedSheets: { dismissCount += 1 },
            requestTermination: { terminateCount += 1 },
            terminationFallbackDelay: .milliseconds(20)
        )

        updater.handleInstalling(applicationTerminated: false) {
            sparkleRetryCount += 1
        }
        updater.isShowingModal = true
        updater.handleFocus()

        XCTAssertFalse(updater.isShowingModal)
        XCTAssertEqual(sparkleRetryCount, 1)
        XCTAssertGreaterThanOrEqual(dismissCount, 2)

        try await Task.sleep(for: .milliseconds(80))
        XCTAssertEqual(terminateCount, 1)
    }

    @MainActor
    func testInlineSettingsPreventsDuplicateModalSheet() {
        let updater = AppUpdater(startSparkle: false)
        updater.setInlineSettingsVisible(true)

        updater.checkForUpdates(presentModal: true)
        XCTAssertFalse(updater.isShowingModal)

        updater.handleUpdateFound(
            version: "1.2.1",
            rawReleaseNotes: "修复升级",
            infoURL: nil,
            isInformationOnly: false,
            stage: .notDownloaded
        ) { _ in }
        XCTAssertFalse(updater.isShowingModal)

        updater.handleDownloadInitiated(cancellation: {})
        XCTAssertFalse(updater.isShowingModal)

        updater.handleReadyToInstall { _ in }
        XCTAssertFalse(updater.isShowingModal)

        updater.setInlineSettingsVisible(false)
        updater.handleReadyToInstall { _ in }
        XCTAssertTrue(updater.isShowingModal)
    }

    @MainActor
    func testExternalModalDismissalReturnsDismissChoiceToSparkle() {
        var receivedChoice: SPUUserUpdateChoice?
        let updater = AppUpdater(startSparkle: false)

        updater.handleReadyToInstall { choice in
            receivedChoice = choice
        }
        XCTAssertTrue(updater.isShowingModal)

        updater.isShowingModal = false
        updater.handleModalDismissed()

        XCTAssertEqual(receivedChoice, .dismiss)
    }
}
