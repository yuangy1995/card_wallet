import Foundation
import UserNotifications

@MainActor
final class CardSystemNotificationCenter {
    static let shared = CardSystemNotificationCenter()

    private let center = UNUserNotificationCenter.current()
    private let defaultsKey = "card_system_notification_daily_v1"
    private static let scheduledPrefix = "card_scheduled_"
    private nonisolated static let dateKeyLock = NSLock()
    private nonisolated static let dateKeyFormatter: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withFullDate]
        return formatter
    }()
    private var pendingRefresh: LockScopedValue<[SharedCard]>?
    private var activeRefresh: LockScopedValue<[SharedCard]>?
    private var refreshTask: Task<Void, Never>?
    private var preparationTask: Task<PreparedRefresh?, Never>?
    private var generation: UInt64 = 0

    private struct PreparedRefresh: Sendable {
        let plans: [PlannedNotification]
        let billingCount: Int
        let annualCount: Int
        let expiryCount: Int
    }

    struct PlannedNotification: Sendable {
        let identifier: String
        let fireDate: Date
        let title: String
        let body: String
        let cardID: String
    }

    private init() {}

    func suspendForLock() {
        generation &+= 1
        pendingRefresh?.invalidate()
        pendingRefresh = nil
        activeRefresh?.invalidate()
        activeRefresh = nil
        preparationTask?.cancel()
        preparationTask = nil
        refreshTask?.cancel()
        refreshTask = nil
        // Existing system reminders are generic and remain scheduled. Do not schedule an empty
        // wallet on lock, which would remove reminders from disk/the notification service.
    }

    func refresh(cards: [SharedCard], locked: Bool) {
        guard !locked else { suspendForLock(); return }
        pendingRefresh?.invalidate()
        pendingRefresh = LockScopedValue(cards)
        guard refreshTask == nil else { return }
        let ticket = generation
        refreshTask = Task { @MainActor [weak self] in
            guard let self else { return }
            defer { if self.generation == ticket { self.refreshTask = nil } }
            while self.isCurrent(ticket), let input = self.pendingRefresh {
                self.pendingRefresh = nil
                self.activeRefresh = input
                let preferences = LocalCardPreferences.reminderPreferences()
                let worker = Task.detached(priority: .utility) { () -> PreparedRefresh? in
                    defer { input.invalidate() }
                    guard !Task.isCancelled, let cards = input.value else { return nil }
                    let plans = Self.buildPlans(cards: cards, now: Date(), preferences: preferences)
                    guard !Task.isCancelled else { return nil }
                    return PreparedRefresh(
                        plans: plans,
                        billingCount: preferences.bill ? DateCalculator.billingCycleReminderItems(for: cards).count : 0,
                        annualCount: preferences.annual ? cards.filter { DateCalculator.annualFeeDetection(for: $0) != nil }.count : 0,
                        expiryCount: preferences.expiry ? cards.filter {
                            let status = DateCalculator.cardExpiryStatus(valid: $0.valid)
                            return status == .expired || status == .soonExpiring
                        }.count : 0
                    )
                }
                self.preparationTask = worker
                let prepared = await worker.value
                guard self.isCurrent(ticket), let prepared else { return }
                self.activeRefresh = nil
                self.preparationTask = nil
                // Only dates, opaque IDs and reminder counts cross notification permission awaits;
                // no card numbers, CVVs, attachment data or complete records are retained here.
                await self.performRefresh(prepared, ticket: ticket)
            }
        }
    }

    private func isCurrent(_ ticket: UInt64) -> Bool {
        generation == ticket && !Task.isCancelled
    }

    private func performRefresh(_ prepared: PreparedRefresh, ticket: UInt64) async {
        guard isCurrent(ticket) else { return }
        if prepared.plans.isEmpty && prepared.billingCount + prepared.annualCount + prepared.expiryCount == 0 {
            await replaceScheduledNotifications(plans: [], ticket: ticket)
            return
        }
        guard await requestAuthorizationIfNeeded(), isCurrent(ticket) else { return }
        await replaceScheduledNotifications(plans: prepared.plans, ticket: ticket)
        guard isCurrent(ticket), pendingRefresh == nil else { return }
        let billingCount = prepared.billingCount
        let annualCount = prepared.annualCount
        let expiryCount = prepared.expiryCount
        let total = billingCount + annualCount + expiryCount
        guard total > 0 else { return }

        let todayKey = DateCalculator.formatDate(Date())
        let fingerprint = "\(todayKey)|\(billingCount)|\(annualCount)|\(expiryCount)"
        guard UserDefaults.standard.string(forKey: defaultsKey) != fingerprint else { return }
        var parts: [String] = []
        if billingCount > 0 { parts.append("还款/账单 \(billingCount) 项") }
        if annualCount > 0 { parts.append("年费 \(annualCount) 项") }
        if expiryCount > 0 { parts.append("有效期 \(expiryCount) 项") }

        let content = UNMutableNotificationContent()
        content.title = "银行卡提醒"
        content.body = "检测到\(parts.joined(separator: "、"))，请打开应用查看。"
        content.sound = .default

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        let request = UNNotificationRequest(
            identifier: "card_daily_summary_\(todayKey)",
            content: content,
            trigger: trigger
        )

        do {
            guard isCurrent(ticket) else { return }
            try await center.add(request)
            guard isCurrent(ticket) else { return }
            UserDefaults.standard.set(fingerprint, forKey: defaultsKey)
        } catch {
            print("发送系统通知失败: \(error.localizedDescription)")
        }
    }

    private func replaceScheduledNotifications(plans preparedPlans: [PlannedNotification], ticket: UInt64) async {
        let pending = await center.pendingNotificationRequests()
        guard isCurrent(ticket) else { return }

        let now = Date()
        let desiredPlans = Array(
            preparedPlans
                .filter { $0.fireDate.timeIntervalSince(now) > 30 }
                .sorted { $0.fireDate < $1.fireDate }
                .prefix(60)
        )
        let desiredByID = Dictionary(uniqueKeysWithValues: desiredPlans.map { ($0.identifier, $0) })

        var existingByID: [String: UNNotificationRequest] = [:]
        var staleIDs: [String] = []
        for request in pending where request.identifier.hasPrefix(Self.scheduledPrefix) {
            if let desired = desiredByID[request.identifier], Self.matchesPending(request, plan: desired) {
                existingByID[request.identifier] = request
            } else {
                staleIDs.append(request.identifier)
            }
        }
        if !staleIDs.isEmpty {
            center.removePendingNotificationRequests(withIdentifiers: staleIDs)
        }

        // 仅新增缺失或已变更的排程通知，避免每次编辑全量重建 60 条通知
        for plan in desiredPlans where existingByID[plan.identifier] == nil {
            guard isCurrent(ticket) else { return }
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
                try await center.add(request)
            } catch {
                print("排程系统通知失败: \(error.localizedDescription)")
            }
        }
    }

    private static func matchesPending(_ request: UNNotificationRequest, plan: PlannedNotification) -> Bool {
        guard request.content.title == plan.title,
              request.content.body == plan.body,
              let trigger = request.trigger as? UNCalendarNotificationTrigger else {
            return false
        }
        let expected = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: plan.fireDate)
        return trigger.dateComponents.year == expected.year &&
            trigger.dateComponents.month == expected.month &&
            trigger.dateComponents.day == expected.day &&
            trigger.dateComponents.hour == expected.hour &&
            trigger.dateComponents.minute == expected.minute
    }

    nonisolated static func buildPlans(
        cards: [SharedCard],
        now: Date,
        preferences: ReminderPreferences = .allEnabled
    ) -> [PlannedNotification] {
        var plans: [PlannedNotification] = []
        let calendar = Calendar.current

        for card in cards where card.cardCategory != "debit" {
            guard !Task.isCancelled else { return [] }
            if preferences.bill, let billDay = Self.dayNumber(card.accountBillDate) {
                for monthOffset in 0..<13 {
                    guard let target = Self.monthlyDate(day: billDay, monthOffset: monthOffset, from: now),
                          let fireDate = calendar.date(byAdding: .day, value: -DateCalculator.billWarningDays, to: target) else { continue }
                    plans.append(
                        Self.plan(
                            card: card,
                            kind: "bill",
                            target: target,
                            fireDate: Self.notificationTime(fireDate),
                            title: "信用卡账单日提醒",
                            body: "\(DateCalculator.billWarningDays) 天后是账单日，请留意本期账单。"
                        )
                    )
                }
            }

            if preferences.bill, let dueDay = Self.dayNumber(card.dueDate) {
                for monthOffset in 0..<13 {
                    guard let target = Self.monthlyDate(day: dueDay, monthOffset: monthOffset, from: now),
                          let fireDate = calendar.date(byAdding: .day, value: -DateCalculator.repaymentWarningDays, to: target) else { continue }
                    plans.append(
                        Self.plan(
                            card: card,
                            kind: "repayment",
                            target: target,
                            fireDate: Self.notificationTime(fireDate),
                            title: "信用卡还款提醒",
                            body: "\(DateCalculator.repaymentWarningDays) 天后是还款日，请及时核对并安排还款。"
                        )
                    )
                }
            }

            if preferences.annual,
               card.isQualified != "3",
               let annualTarget = DateCalculator.date(fromTimestamp: card.nextAnnualFeeCollectionTime),
               let fireDate = calendar.date(byAdding: .day, value: -60, to: annualTarget) {
                plans.append(
                    Self.plan(
                        card: card,
                        kind: "annual",
                        target: annualTarget,
                        fireDate: Self.notificationTime(fireDate),
                        title: "信用卡年费提醒",
                        body: "距离下次年费收取约 60 天，请确认本周期达标情况。"
                    )
                )
            }

            if preferences.expiry,
               let expiryTarget = Self.expiryDate(card.valid),
               let fireDate = calendar.date(byAdding: .month, value: -6, to: expiryTarget) {
                plans.append(
                    Self.plan(
                        card: card,
                        kind: "expiry",
                        target: expiryTarget,
                        fireDate: Self.notificationTime(fireDate),
                        title: "银行卡有效期提醒",
                        body: "卡片将在约 6 个月后到期，请提前联系发卡行换卡。"
                    )
                )
            }
        }
        return plans
    }

    nonisolated private static func plan(
        card: SharedCard,
        kind: String,
        target: Date,
        fireDate: Date,
        title: String,
        body: String
    ) -> PlannedNotification {
        dateKeyLock.lock()
        let dateKey = dateKeyFormatter.string(from: target)
        dateKeyLock.unlock()
        return PlannedNotification(
            identifier: "card_scheduled_\(kind)_\(card.id)_\(dateKey)",
            fireDate: fireDate,
            title: title,
            body: body,
            cardID: card.id
        )
    }

    nonisolated private static func monthlyDate(day: Int, monthOffset: Int, from now: Date) -> Date? {
        let calendar = Calendar.current
        guard let month = calendar.date(byAdding: .month, value: monthOffset, to: now),
              let range = calendar.range(of: .day, in: .month, for: month) else { return nil }
        var components = calendar.dateComponents([.year, .month], from: month)
        components.day = min(day, range.count)
        components.hour = 9
        return calendar.date(from: components)
    }

    nonisolated private static func notificationTime(_ date: Date) -> Date {
        var components = Calendar.current.dateComponents([.year, .month, .day], from: date)
        components.hour = 9
        components.minute = 0
        return Calendar.current.date(from: components) ?? date
    }

    nonisolated private static func expiryDate(_ value: String?) -> Date? {
        let parts = (value ?? "").split(separator: "/")
        guard parts.count == 2,
              let month = Int(parts[0]),
              let year = Int(parts[1]),
              (1...12).contains(month) else { return nil }
        return Calendar.current.date(from: DateComponents(year: 2000 + year, month: month, day: 1, hour: 9))
    }

    nonisolated private static func dayNumber(_ value: String?) -> Int? {
        guard let value,
              let day = Int(value.trimmingCharacters(in: .whitespacesAndNewlines)),
              (1...31).contains(day) else { return nil }
        return day
    }

    private func requestAuthorizationIfNeeded() async -> Bool {
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .authorized, .provisional:
            return true
        case .notDetermined:
            return (try? await center.requestAuthorization(options: [.alert, .sound])) ?? false
        default:
            return false
        }
    }
}
