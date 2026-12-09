import Foundation

/// 独立提醒开关配置（纯本机显示偏好，不参与 SyncV4 同步）
public struct ReminderPreferences: Equatable, Sendable {
    public var bill: Bool
    public var annual: Bool
    public var expiry: Bool

    public static let allEnabled = ReminderPreferences(bill: true, annual: true, expiry: true)

    public init(bill: Bool = false, annual: Bool = true, expiry: Bool = true) {
        self.bill = bill
        self.annual = annual
        self.expiry = expiry
    }

    public var anyEnabled: Bool { bill || annual || expiry }
}

extension Notification.Name {
    static let walletReminderPreferencesDidChange = Notification.Name("WalletReminderPreferencesDidChange")
}

/// Local display preferences. They never change card records, timestamps or SyncV4.
enum LocalCardPreferences {
    static let favoritesKey = "wallet_favorite_card_ids_v1"
    static let onlyFavoritesKey = "wallet_only_favorites_v1"
    static let startupReminderPopupKey = "wallet_startup_reminder_popup_v1"
    static let billReminderKey = "wallet_reminder_bill_v1"
    static let annualFeeReminderKey = "wallet_reminder_annual_v1"
    static let expiryReminderKey = "wallet_reminder_expiry_v1"

    static func startupReminderPopupEnabled(defaults: UserDefaults = .standard) -> Bool {
        guard defaults.object(forKey: startupReminderPopupKey) != nil else { return true }
        return defaults.bool(forKey: startupReminderPopupKey)
    }

    static func setStartupReminderPopupEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        defaults.set(enabled, forKey: startupReminderPopupKey)
    }

    static func billReminderEnabled(defaults: UserDefaults = .standard) -> Bool {
        guard defaults.object(forKey: billReminderKey) != nil else { return false }
        return defaults.bool(forKey: billReminderKey)
    }

    static func annualFeeReminderEnabled(defaults: UserDefaults = .standard) -> Bool {
        if defaults.object(forKey: annualFeeReminderKey) != nil {
            return defaults.bool(forKey: annualFeeReminderKey)
        }
        return startupReminderPopupEnabled(defaults: defaults)
    }

    static func expiryReminderEnabled(defaults: UserDefaults = .standard) -> Bool {
        if defaults.object(forKey: expiryReminderKey) != nil {
            return defaults.bool(forKey: expiryReminderKey)
        }
        return startupReminderPopupEnabled(defaults: defaults)
    }

    static func reminderPreferences(defaults: UserDefaults = .standard) -> ReminderPreferences {
        ReminderPreferences(
            bill: billReminderEnabled(defaults: defaults),
            annual: annualFeeReminderEnabled(defaults: defaults),
            expiry: expiryReminderEnabled(defaults: defaults)
        )
    }

    static func setBillReminderEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        defaults.set(enabled, forKey: billReminderKey)
    }

    static func setAnnualFeeReminderEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        defaults.set(enabled, forKey: annualFeeReminderKey)
    }

    static func setExpiryReminderEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        defaults.set(enabled, forKey: expiryReminderKey)
    }

    static func consumeLegacyFavoriteIDs(defaults: UserDefaults = .standard) -> Set<String> {
        let ids = favoriteIDs(defaults.string(forKey: favoritesKey) ?? "")
        if defaults.object(forKey: favoritesKey) != nil {
            defaults.removeObject(forKey: favoritesKey)
        }
        return ids
    }

    static func favoriteIDs(_ value: String) -> Set<String> {
        guard let data = value.data(using: .utf8),
              let ids = try? JSONDecoder().decode([String].self, from: data) else { return [] }
        return Set(ids.filter { !$0.isEmpty })
    }

    static func toggle(_ id: String, defaults: UserDefaults = .standard) {
        guard !id.isEmpty else { return }
        var ids = favoriteIDs(defaults.string(forKey: favoritesKey) ?? "")
        if ids.contains(id) { ids.remove(id) } else { ids.insert(id) }
        save(ids, defaults: defaults)
    }

    static func retain(_ validIDs: Set<String>, defaults: UserDefaults = .standard) {
        let ids = favoriteIDs(defaults.string(forKey: favoritesKey) ?? "")
        let valid = ids.intersection(validIDs)
        if ids != valid { save(valid, defaults: defaults) }
    }

    private static func save(_ ids: Set<String>, defaults: UserDefaults) {
        guard let data = try? JSONEncoder().encode(ids.sorted()),
              let text = String(data: data, encoding: .utf8) else { return }
        defaults.set(text, forKey: favoritesKey)
    }
}
