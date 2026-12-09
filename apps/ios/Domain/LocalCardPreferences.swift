import Foundation
import SwiftUI

extension Notification.Name {
    static let walletReminderPreferencesDidChange = Notification.Name("walletReminderPreferencesDidChange")
}

/// 三项独立卡片提醒开关（仅本地偏好，不进入 SyncV4 云端同步字段）。
struct ReminderPreferences: Equatable, Sendable {
    var bill: Bool
    var annual: Bool
    var expiry: Bool

    static let defaults = ReminderPreferences(bill: false, annual: true, expiry: true)
    static let allEnabled = ReminderPreferences(bill: true, annual: true, expiry: true)

    var anyEnabled: Bool { bill || annual || expiry }
}

/// 主题配色皮肤（兼容浅色/深色系统外观）。
enum WalletSkin: String, CaseIterable, Identifiable, Sendable {
    case classicBlue = "classicBlue"
    case iceBlue = "iceBlue"
    case forestGreen = "forestGreen"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .classicBlue: return "经典蓝"
        case .iceBlue: return "冰蓝"
        case .forestGreen: return "森林绿"
        }
    }

    var accentColor: Color {
        switch self {
        case .classicBlue: return .blue
        case .iceBlue: return Color(red: 0.08, green: 0.52, blue: 0.80)
        case .forestGreen: return Color(red: 0.14, green: 0.56, blue: 0.36)
        }
    }

    var secondaryAccentColor: Color {
        switch self {
        case .classicBlue: return .purple
        case .iceBlue: return Color(red: 0.25, green: 0.72, blue: 0.90)
        case .forestGreen: return Color(red: 0.22, green: 0.72, blue: 0.50)
        }
    }
}

/// Local display preferences. They never change card records, timestamps or SyncV4.
enum LocalCardPreferences {
    static let favoritesKey = "wallet_favorite_card_ids_v1"
    static let onlyFavoritesKey = "wallet_only_favorites_v1"
    static let startupReminderPopupKey = "wallet_startup_reminder_popup_v1"
    static let reminderBillKey = "wallet_reminder_bill_v1"
    static let reminderAnnualKey = "wallet_reminder_annual_v1"
    static let reminderExpiryKey = "wallet_reminder_expiry_v1"
    static let compactListKey = "wallet_compact_list_v1"
    static let walletSkinKey = "wallet_skin_v1"

    static func startupReminderPopupEnabled(defaults: UserDefaults = .standard) -> Bool {
        defaults.bool(forKey: startupReminderPopupKey)
    }

    static func setStartupReminderPopupEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        defaults.set(enabled, forKey: startupReminderPopupKey)
    }

    /// 读取三项独立提醒开关；默认关闭账单提醒，开启年费和卡片过期提醒。
    /// 若旧版本曾显式关闭过旧的单一开关，则沿用全部关闭作为兼容迁移。
    static func reminderPreferences(defaults: UserDefaults = .standard) -> ReminderPreferences {
        let hasNew = defaults.object(forKey: reminderBillKey) != nil
            || defaults.object(forKey: reminderAnnualKey) != nil
            || defaults.object(forKey: reminderExpiryKey) != nil
        if !hasNew,
           defaults.object(forKey: startupReminderPopupKey) != nil,
           !defaults.bool(forKey: startupReminderPopupKey) {
            return ReminderPreferences(bill: false, annual: false, expiry: false)
        }
        let bill = defaults.object(forKey: reminderBillKey) != nil
            ? defaults.bool(forKey: reminderBillKey)
            : ReminderPreferences.defaults.bill
        let annual = defaults.object(forKey: reminderAnnualKey) != nil
            ? defaults.bool(forKey: reminderAnnualKey)
            : ReminderPreferences.defaults.annual
        let expiry = defaults.object(forKey: reminderExpiryKey) != nil
            ? defaults.bool(forKey: reminderExpiryKey)
            : ReminderPreferences.defaults.expiry
        return ReminderPreferences(bill: bill, annual: annual, expiry: expiry)
    }

    static func setReminderPreferences(_ prefs: ReminderPreferences, defaults: UserDefaults = .standard) {
        defaults.set(prefs.bill, forKey: reminderBillKey)
        defaults.set(prefs.annual, forKey: reminderAnnualKey)
        defaults.set(prefs.expiry, forKey: reminderExpiryKey)
        NotificationCenter.default.post(name: .walletReminderPreferencesDidChange, object: nil)
    }

    static func setReminderBillEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        var current = reminderPreferences(defaults: defaults)
        current.bill = enabled
        setReminderPreferences(current, defaults: defaults)
    }

    static func setReminderAnnualEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        var current = reminderPreferences(defaults: defaults)
        current.annual = enabled
        setReminderPreferences(current, defaults: defaults)
    }

    static func setReminderExpiryEnabled(_ enabled: Bool, defaults: UserDefaults = .standard) {
        var current = reminderPreferences(defaults: defaults)
        current.expiry = enabled
        setReminderPreferences(current, defaults: defaults)
    }

    static func currentSkin(rawValue: String) -> WalletSkin {
        WalletSkin(rawValue: rawValue) ?? .classicBlue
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
