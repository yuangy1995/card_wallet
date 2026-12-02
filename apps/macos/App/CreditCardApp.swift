import SwiftUI
import AppKit

/// 统一结束附着在所有窗口上的模态 Sheet，避免 AppKit 拦截退出事件或更新重启。
@MainActor
enum WalletWindowTerminationHelper {
    static func dismissAllAttachedSheets(in application: NSApplication = .shared) {
        for window in application.windows {
            dismissAttachedSheets(of: window)
        }
    }

    private static func dismissAttachedSheets(of window: NSWindow) {
        guard let sheet = window.attachedSheet else { return }
        dismissAttachedSheets(of: sheet)
        window.endSheet(sheet, returnCode: .cancel)
        sheet.orderOut(nil)
    }
}

/// 处理系统退出请求：若当前存在模态弹窗（新建/编辑、详情、帮助等），
/// 先递归结束所有附着在窗口上的 Sheet，确保右键程序坞「退出」或 ⌘Q 立即生效。
final class WalletAppDelegate: NSObject, NSApplicationDelegate {
    func applicationShouldTerminate(_ sender: NSApplication) -> NSApplication.TerminateReply {
        MainActor.assumeIsolated {
            WalletWindowTerminationHelper.dismissAllAttachedSheets(in: sender)
        }
        return .terminateNow
    }
}

@main
struct CreditCardApp: App {
    @NSApplicationDelegateAdaptor(WalletAppDelegate.self) private var appDelegate
    @StateObject private var appearance = WalletAppearance()
    private let updater: AppUpdater?
    private static var isRunningTests: Bool {
        ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil || ProcessInfo.processInfo.environment["WALLET_TEST_HOST"] == "1"
    }

    init() {
        updater = Self.isRunningTests ? nil : AppUpdater()
        // 单元测试宿主不读取卡包、钥匙串或启动云同步。
        guard !Self.isRunningTests else { return }
        NSEvent.addLocalMonitorForEvents(matching: [.mouseMoved, .leftMouseDown, .rightMouseDown, .keyDown]) { event in
            MainActor.assumeIsolated { AutoLockManager.shared.resetActivity() }
            return event
        }
    }
    
    var body: some Scene {
        Window("卡包", id: "wallet") {
            Group {
                if Self.isRunningTests {
                    Color.clear
                } else if let updater {
                    GeometryReader { geometry in
                        ContentView()
                            .environmentObject(updater)
                            .environment(\.walletSheetSize, WalletSheetLayout.size(in: geometry.size))
                            .modifier(WalletThemeModifier())
                    }
                }
            }
            .environmentObject(appearance)
            .preferredColorScheme(appearance.colorMode.colorScheme)
            .onAppear { appearance.applyDockIcon() }
            .frame(minWidth: 980, minHeight: 660)
            .toolbarBackground(.hidden, for: .windowToolbar)
        }
        .windowStyle(.hiddenTitleBar)
        .windowToolbarStyle(.unifiedCompact)
        .defaultSize(width: 1160, height: 800)
        .commands {
            CommandGroup(after: .appInfo) {
                if let updater {
                    CheckForUpdatesMenu(updater: updater)
                }
            }
            CommandGroup(replacing: .newItem) {
                Button("添加卡片") { NotificationCenter.default.post(name: .walletNewCard, object: nil) }
                    .keyboardShortcut("n", modifiers: .command)
                Button("编辑所选卡片") { NotificationCenter.default.post(name: .walletEditCard, object: nil) }
                    .keyboardShortcut("e", modifiers: .command)
            }
            CommandGroup(replacing: .appSettings) {
                Button("设置…") { NotificationCenter.default.post(name: .walletSettings, object: nil) }
                    .keyboardShortcut(",", modifiers: .command)
            }
            CommandGroup(after: .textEditing) {
                Button("查找卡片") { NotificationCenter.default.post(name: .walletFindCard, object: nil) }
                    .keyboardShortcut("f", modifiers: .command)
            }
        }
    }
}

extension Notification.Name {
    static let walletNewCard = Notification.Name("wallet.new-card")
    static let walletEditCard = Notification.Name("wallet.edit-card")
    static let walletFindCard = Notification.Name("wallet.find-card")
    static let walletSettings = Notification.Name("wallet.settings")
}
