import SwiftUI
import UIKit
import UserNotifications

struct RootView: View {
    @EnvironmentObject private var lockManager: AutoLockManager
    @EnvironmentObject private var syncCoordinator: SyncCoordinator
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage(LocalCardPreferences.walletSkinKey) private var walletSkinRaw = WalletSkin.classicBlue.rawValue
    @State private var selectedTab: AppTab = .cards
    @State private var notificationTask: Task<Void, Never>?

    private var currentSkin: WalletSkin {
        LocalCardPreferences.currentSkin(rawValue: walletSkinRaw)
    }

    var body: some View {
        ZStack {
            if !lockManager.isLocked {
                if syncCoordinator.localLoadState == .ready {
                    mainTabView.id(syncCoordinator.sessionID)
                } else {
                    VStack(spacing: 16) {
                        if syncCoordinator.localLoadState == .error {
                            Text("未能读取本机卡片，请重试；已有数据没有被更改")
                                .foregroundStyle(.secondary).multilineTextAlignment(.center)
                            Button("重试") { syncCoordinator.bootstrap() }.buttonStyle(.borderedProminent)
                        } else {
                            ProgressView("正在读取本机卡片…")
                        }
                    }.padding(24)
                }
            }

            // 切后台或应用切换器截图时遮罩敏感卡片内容
            if scenePhase != .active && !lockManager.isLocked {
                Rectangle()
                    .fill(.ultraThinMaterial)
                    .ignoresSafeArea()
                    .overlay {
                        VStack(spacing: 12) {
                            Image(systemName: "lock.shield.fill")
                                .font(.system(size: 40, weight: .semibold))
                                .foregroundStyle(currentSkin.accentColor)
                            Text("卡包隐私保护中")
                                .font(.headline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .zIndex(90)
            }

            if lockManager.isLocked {
                LockScreenView()
                    .zIndex(100)
            }
        }
        .transaction { if lockManager.isLocked { $0.disablesAnimations = true } }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willResignActiveNotification)) { _ in
            lockManager.appWillResignActive()
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
            refreshNotifications()
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletReminderPreferencesDidChange)) { _ in
            refreshNotifications()
        }
        .onReceive(syncCoordinator.$cards) { _ in
            refreshNotifications()
        }
        .onChange(of: syncCoordinator.localLoadState) { _, _ in refreshNotifications() }
        .task(id: lockManager.isLocked) {
            syncCoordinator.setSuspended(isLocked: lockManager.isLocked)
            refreshNotifications()
        }
        .onDisappear { notificationTask?.cancel() }
        .background {
            WindowTapObserver {
                lockManager.userInteracted()
            }
        }
        .alert(
            "当前将使用移动数据进行同步",
            isPresented: Binding(
                get: { syncCoordinator.needsCellularSyncConfirmation },
                set: { if !$0 { syncCoordinator.cancelCellularSyncConfirmation() } }
            )
        ) {
            Button("取消", role: .cancel) {
                syncCoordinator.cancelCellularSyncConfirmation()
            }
            Button("继续") {
                syncCoordinator.confirmCellularSync()
            }
        } message: {
            Text("同步可能会产生流量费用，请确保流量充足！")
        }
    }

    private func refreshNotifications() {
        notificationTask?.cancel()
        guard !lockManager.isLocked, syncCoordinator.localLoadState == .ready else {
            CardSystemNotificationCenter.shared.suspendForLock()
            return
        }
        let cardsSnapshot = syncCoordinator.cards
        let preferences = LocalCardPreferences.reminderPreferences()
        notificationTask = Task {
            // 防抖 400ms，避免启动加载、同步与多字段编辑连续触发重复排程
            try? await Task.sleep(for: .milliseconds(400))
            guard !Task.isCancelled, !lockManager.isLocked, syncCoordinator.localLoadState == .ready else { return }
            await CardSystemNotificationCenter.shared.scheduleRefresh(cards: cardsSnapshot, preferences: preferences)
        }
    }

    private var mainTabView: some View {
        TabView(selection: $selectedTab) {
            HomeView()
                .tabItem {
                    Label("卡包", systemImage: selectedTab == .cards ? "wallet.bifold.fill" : "wallet.bifold")
                }
                .tag(AppTab.cards)

            ToolsView()
                .tabItem {
                    Label("工具", systemImage: selectedTab == .tools ? "wrench.and.screwdriver.fill" : "wrench.and.screwdriver")
                }
                .tag(AppTab.tools)

            SettingsView()
                .tabItem {
                    Label("设置", systemImage: selectedTab == .settings ? "gear.circle.fill" : "gear.circle")
                }
                .tag(AppTab.settings)
        }
        .tint(currentSkin.accentColor)
    }
}

private enum AppTab: Hashable {
    case cards
    case tools
    case settings
}

private struct WindowTapObserver: UIViewRepresentable {
    let onTap: () -> Void

    func makeUIView(context: Context) -> UIView {
        let view = UIView(frame: .zero)
        view.isUserInteractionEnabled = false
        context.coordinator.onTap = onTap
        DispatchQueue.main.async {
            context.coordinator.attach(to: view.window)
        }
        return view
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.onTap = onTap
        DispatchQueue.main.async {
            context.coordinator.attach(to: uiView.window)
        }
    }

    static func dismantleUIView(_ uiView: UIView, coordinator: Coordinator) {
        coordinator.detach()
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(onTap: onTap)
    }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var onTap: () -> Void
        private weak var window: UIWindow?
        private weak var recognizer: UITapGestureRecognizer?

        init(onTap: @escaping () -> Void) {
            self.onTap = onTap
        }

        func attach(to window: UIWindow?) {
            guard let window, self.window !== window else { return }
            detach()

            let recognizer = UITapGestureRecognizer(target: self, action: #selector(handleTap))
            recognizer.cancelsTouchesInView = false
            recognizer.delaysTouchesBegan = false
            recognizer.delaysTouchesEnded = false
            recognizer.delegate = self
            window.addGestureRecognizer(recognizer)
            self.window = window
            self.recognizer = recognizer
        }

        func detach() {
            if let recognizer, let window {
                window.removeGestureRecognizer(recognizer)
            }
            recognizer = nil
            window = nil
        }

        @objc private func handleTap() {
            onTap()
        }

        func gestureRecognizer(
            _ gestureRecognizer: UIGestureRecognizer,
            shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
        ) -> Bool {
            true
        }
    }
}

@MainActor
final class CardSystemNotificationCenter {
    static let shared = CardSystemNotificationCenter()

    private let center = UNUserNotificationCenter.current()
    private let notificationKey = "card_system_notification_daily_v1"
    private nonisolated static let scheduledPrefix = "card_scheduled_"
    private nonisolated static let dateFormatterLock = NSLock()
    private nonisolated(unsafe) static let isoDateFormatter = ISO8601DateFormatter()
    private typealias Summary = (repayment: Int, bill: Int, annual: Int, expiry: Int, total: Int)
    private var pendingRefresh: (plans: [PlannedNotification], summary: Summary, session: WalletSession)?
    private var session = WalletSession()
    private var isRefreshing = false

    private struct PlannedNotification: Sendable {
        let identifier: String
        let fireDate: Date
        let title: String
        let body: String
        let cardID: String
    }

    private init() {}

    func suspendForLock() {
        session.revoke()
        pendingRefresh = nil
        CardImageCache.shared.suspendForLock()
    }

    func prepare(cards: [SharedCard], locked: Bool, preferences: ReminderPreferences = LocalCardPreferences.reminderPreferences()) {
        guard !locked else { suspendForLock(); return }
        if !session.isValid { session = WalletSession() }
        // This synchronous projection releases its card argument before any system await.
        pendingRefresh = (
            Self.buildPlans(cards: cards, now: Date(), preferences: preferences),
            Self.reminderSummary(cards: cards, preferences: preferences),
            session
        )
    }

    /// 后台线程计算提醒计划与摘要，避免主线程卡顿。
    func scheduleRefresh(cards: [SharedCard], preferences: ReminderPreferences) async {
        if !session.isValid { session = WalletSession() }
        let token = session
        let now = Date()
        let computed = await Task.detached(priority: .utility) { () -> ([PlannedNotification], Summary) in
            let plans = Self.buildPlans(cards: cards, now: now, preferences: preferences)
            let summary = Self.reminderSummary(cards: cards, preferences: preferences)
            return (plans, summary)
        }.value
        guard token.isValid, !Task.isCancelled else { return }
        pendingRefresh = (computed.0, computed.1, token)
        await refresh()
    }

    func refresh() async {
        guard !isRefreshing, !Task.isCancelled else { return }
        isRefreshing = true
        defer { isRefreshing = false }
        while !Task.isCancelled, let request = pendingRefresh {
            pendingRefresh = nil
            await performRefresh(plans: request.plans, summary: request.summary, token: request.session)
        }
    }

    private func performRefresh(plans: [PlannedNotification], summary: Summary, token: WalletSession) async {
        guard token.isValid, !Task.isCancelled else { return }
        if plans.isEmpty && summary.total == 0 {
            await replaceScheduledNotifications(plans: [], token: token)
            return
        }
        guard await requestAuthorizationIfNeeded(), token.isValid, !Task.isCancelled else { return }
        await replaceScheduledNotifications(plans: plans, token: token)
        guard pendingRefresh == nil, token.isValid, !Task.isCancelled else { return }
        guard summary.total > 0 else { return }

        let today = Self.dayKey(from: Date())
        let fingerprint = "\(today)|\(summary.repayment)|\(summary.bill)|\(summary.annual)|\(summary.expiry)"
        guard UserDefaults.standard.string(forKey: notificationKey) != fingerprint else { return }

        let content = UNMutableNotificationContent()
        content.title = "卡片提醒"
        content.body = [
            summary.repayment > 0 ? "还款 \(summary.repayment) 项" : nil,
            summary.bill > 0 ? "账单 \(summary.bill) 项" : nil,
            summary.annual > 0 ? "年费 \(summary.annual) 项" : nil,
            summary.expiry > 0 ? "有效期 \(summary.expiry) 项" : nil
        ].compactMap { $0 }.joined(separator: " / ")
        content.sound = .default

        let request = UNNotificationRequest(
            identifier: "card-reminder-\(fingerprint)",
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        )
        do {
            try await addNotification(request)
            guard token.isValid, !Task.isCancelled else { return }
            UserDefaults.standard.set(fingerprint, forKey: notificationKey)
        } catch {
            print("发送系统通知失败: \(error.localizedDescription)")
        }
    }

    private func replaceScheduledNotifications(plans inputPlans: [PlannedNotification], token: WalletSession) async {
        let identifiers: [String] = await withCheckedContinuation { continuation in
            center.getPendingNotificationRequests { requests in
                continuation.resume(returning: requests.map(\.identifier))
            }
        }
        guard token.isValid, !Task.isCancelled else { return }

        let now = Date()
        // iOS 对单个应用的待处理本地通知数量有限，优先保留最近的 60 条。
        let desiredPlans = Array(
            inputPlans
                .filter { $0.fireDate.timeIntervalSince(now) > 30 }
                .sorted { $0.fireDate < $1.fireDate }
                .prefix(60)
        )
        let existingScheduled = Set(identifiers.filter { $0.hasPrefix(Self.scheduledPrefix) })
        let desiredIdentifiers = Set(desiredPlans.map(\.identifier))

        // 差量更新：仅移除失效通知并新增缺失通知，避免每次全删全加。
        let staleIDs = Array(existingScheduled.subtracting(desiredIdentifiers))
        if !staleIDs.isEmpty {
            center.removePendingNotificationRequests(withIdentifiers: staleIDs)
        }

        for plan in desiredPlans where !existingScheduled.contains(plan.identifier) {
            guard token.isValid, !Task.isCancelled else { return }
            let content = UNMutableNotificationContent()
            content.title = plan.title
            content.body = plan.body
            content.sound = .default
            content.userInfo = ["cardID": plan.cardID]

            let components = Calendar.current.dateComponents(
                [.year, .month, .day, .hour, .minute],
                from: plan.fireDate
            )
            let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            let request = UNNotificationRequest(identifier: plan.identifier, content: content, trigger: trigger)
            do {
                try await addNotification(request)
            } catch {
                print("排程系统通知失败: \(error.localizedDescription)")
            }
        }
    }

    private nonisolated static func dayKey(from date: Date) -> String {
        dateFormatterLock.lock()
        defer { dateFormatterLock.unlock() }
        return String(isoDateFormatter.string(from: date).prefix(10))
    }

    private nonisolated static func buildPlans(cards: [SharedCard], now: Date, preferences: ReminderPreferences) -> [PlannedNotification] {
        guard preferences.anyEnabled else { return [] }
        var plans: [PlannedNotification] = []
        let calendar = Calendar.current
        let billWarningDays = 3
        let repaymentWarningDays = 7

        for card in cards {
            if preferences.bill, card.cardCategory != "debit" {
                if let billDay = dayNumber(card.accountBillDate) {
                    for monthOffset in 0..<13 {
                        guard let target = monthlyDate(day: billDay, monthOffset: monthOffset, from: now),
                              let fireDate = calendar.date(byAdding: .day, value: -billWarningDays, to: target) else { continue }
                        plans.append(
                            plan(
                                card: card,
                                kind: "bill",
                                target: target,
                                fireDate: notificationTime(fireDate),
                                title: "信用卡账单日提醒",
                                body: "\(billWarningDays) 天后是账单日，请留意本期账单。"
                            )
                        )
                    }
                }

                if let dueDay = dayNumber(card.dueDate) {
                    for monthOffset in 0..<13 {
                        guard let target = monthlyDate(day: dueDay, monthOffset: monthOffset, from: now),
                              let fireDate = calendar.date(byAdding: .day, value: -repaymentWarningDays, to: target) else { continue }
                        plans.append(
                            plan(
                                card: card,
                                kind: "repayment",
                                target: target,
                                fireDate: notificationTime(fireDate),
                                title: "信用卡还款提醒",
                                body: "\(repaymentWarningDays) 天后是还款日，请及时核对并安排还款。"
                            )
                        )
                    }
                }
            }

            if preferences.annual,
               card.cardCategory != "debit",
               card.isQualified != "3",
               let annualTarget = DateCalculator.date(fromTimestamp: card.nextAnnualFeeCollectionTime),
               let fireDate = calendar.date(byAdding: .day, value: -60, to: annualTarget) {
                plans.append(
                    plan(
                        card: card,
                        kind: "annual",
                        target: annualTarget,
                        fireDate: notificationTime(fireDate),
                        title: "信用卡年费提醒",
                        body: "距离下次年费收取约 60 天，请确认本周期达标情况。"
                    )
                )
            }

            if preferences.expiry,
               let expiryTarget = expiryDate(card.valid),
               let fireDate = calendar.date(byAdding: .month, value: -6, to: expiryTarget) {
                plans.append(
                    plan(
                        card: card,
                        kind: "expiry",
                        target: expiryTarget,
                        fireDate: notificationTime(fireDate),
                        title: "银行卡有效期提醒",
                        body: "卡片将在约 6 个月后到期，请提前联系发卡行换卡。"
                    )
                )
            }
        }
        return plans
    }

    private nonisolated static func plan(
        card: SharedCard,
        kind: String,
        target: Date,
        fireDate: Date,
        title: String,
        body: String
    ) -> PlannedNotification {
        let dateKey = dayKey(from: target)
        return PlannedNotification(
            identifier: "\(scheduledPrefix)\(kind)_\(card.id)_\(dateKey)",
            fireDate: fireDate,
            title: title,
            body: body,
            cardID: card.id
        )
    }

    private nonisolated static func monthlyDate(day: Int, monthOffset: Int, from now: Date) -> Date? {
        let calendar = Calendar.current
        guard let month = calendar.date(byAdding: .month, value: monthOffset, to: now),
              let range = calendar.range(of: .day, in: .month, for: month) else { return nil }
        var components = calendar.dateComponents([.year, .month], from: month)
        components.day = min(day, range.count)
        components.hour = 9
        components.minute = 0
        return calendar.date(from: components)
    }

    private nonisolated static func notificationTime(_ date: Date) -> Date {
        var components = Calendar.current.dateComponents([.year, .month, .day], from: date)
        components.hour = 9
        components.minute = 0
        return Calendar.current.date(from: components) ?? date
    }

    private nonisolated static func expiryDate(_ value: String?) -> Date? {
        let normalized = DataMigrationManager.convertValidToMMYY(value)
        let parts = normalized.split(separator: "/")
        guard parts.count == 2,
              let month = Int(parts[0]),
              let year = Int(parts[1]),
              (1...12).contains(month) else { return nil }
        return Calendar.current.date(from: DateComponents(year: 2000 + year, month: month, day: 1, hour: 9))
    }

    private nonisolated static func dayNumber(_ value: String?) -> Int? {
        guard let value,
              let day = Int(value.trimmingCharacters(in: .whitespacesAndNewlines)),
              (1...31).contains(day) else { return nil }
        return day
    }

    private func addNotification(_ request: UNNotificationRequest) async throws {
        try Task.checkCancellation()
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            center.add(request) { error in
                if let error { continuation.resume(throwing: error) }
                else { continuation.resume(returning: ()) }
            }
        }
    }

    private func requestAuthorizationIfNeeded() async -> Bool {
        let status: Int = await withCheckedContinuation { continuation in
            center.getNotificationSettings { settings in
                continuation.resume(returning: settings.authorizationStatus.rawValue)
            }
        }
        guard let authorization = UNAuthorizationStatus(rawValue: status) else { return false }
        switch authorization {
        case .authorized, .provisional, .ephemeral:
            return true
        case .denied:
            return false
        case .notDetermined:
            return await withCheckedContinuation { continuation in
                center.requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
                    continuation.resume(returning: granted)
                }
            }
        default:
            return false
        }
    }

    private nonisolated static func reminderSummary(cards: [SharedCard], preferences: ReminderPreferences) -> Summary {
        let billingItems = preferences.bill ? DateCalculator.billingCycleReminderItems(for: cards) : []
        let repayment = billingItems.filter { $0.reminder.kind == .repayment }.count
        let bill = billingItems.filter { $0.reminder.kind == .bill }.count
        let annual = preferences.annual ? cards.filter { DateCalculator.annualFeeDetection(for: $0) != nil }.count : 0
        let expiry = preferences.expiry ? cards.filter { card in
            guard let status = DateCalculator.cardExpiryStatus(valid: card.valid) else { return false }
            return status == .expired || status == .soonExpiring
        }.count : 0
        return (repayment, bill, annual, expiry, repayment + bill + annual + expiry)
    }
}
