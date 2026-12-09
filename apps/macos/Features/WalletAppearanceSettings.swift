import SwiftUI

struct WalletAppearanceSettings: View {
    @EnvironmentObject private var appearance: WalletAppearance
    @Environment(\.walletPalette) private var palette
    @Environment(\.colorScheme) private var colorScheme
    @State private var billReminderEnabled = LocalCardPreferences.billReminderEnabled()
    @State private var annualFeeReminderEnabled = LocalCardPreferences.annualFeeReminderEnabled()
    @State private var expiryReminderEnabled = LocalCardPreferences.expiryReminderEnabled()

    var body: some View {
        Group {
            WalletFormSection(title: "配色皮肤", icon: "paintpalette") {
                HStack(spacing: 14) {
                    ForEach(WalletSkin.allCases) { skin in
                        skinOption(skin)
                    }
                }
                Text("皮肤只改变配色，不会改变布局、卡片或同步设置。")
                    .font(.caption).foregroundStyle(.secondary)
            }
            WalletFormSection(title: "应用图标", icon: "app.badge") {
                HStack(spacing: 12) {
                    ForEach(WalletAppIcon.allCases) { icon in
                        iconOption(icon)
                    }
                }
                Text("切换后立即更新侧边栏和程序坞图标，无需重启应用。")
                    .font(.caption).foregroundStyle(.secondary)
            }
            WalletFormSection(title: "显示与体验", icon: "slider.horizontal.3") {
                HStack(alignment: .center, spacing: 16) {
                    VStack(alignment: .leading, spacing: 5) {
                        Text("外观").font(.system(size: 13, weight: .medium))
                        Text("选择浅色、深色，或跟随系统。").font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 10)
                    WalletChoiceBar(title: "外观", selection: $appearance.colorMode,
                        choices: WalletColorMode.allCases.map { WalletChoice(value: $0, title: $0.title) })
                }
                Divider()
                WalletSettingsToggle(title: "灵动效果", detail: "选卡和切换页面时使用轻盈过渡；系统的“减少动态效果”设置优先。", icon: "sparkles", isOn: $appearance.animationsEnabled)
                Divider()
                WalletSettingsToggle(title: "紧凑列表", detail: "缩小卡片行间距，在一屏内查看更多卡片。", icon: "list.bullet", isOn: $appearance.compactList)
                Divider()
                WalletSettingsToggle(title: "减少透明效果", detail: "使用更实的背景，让文字和内容更清晰。", icon: "square.on.square", isOn: $appearance.reduceTransparency)
            }
            WalletFormSection(title: "卡片提醒", icon: "bell.badge") {
                WalletSettingsToggle(title: "账单提醒", detail: "开启后在账单日与还款日前通过弹窗及系统通知提醒。", icon: "doc.text", isOn: $billReminderEnabled)
                    .onChange(of: billReminderEnabled) { _, enabled in
                        LocalCardPreferences.setBillReminderEnabled(enabled)
                        NotificationCenter.default.post(name: .walletReminderPreferencesDidChange, object: nil)
                    }
                Divider()
                WalletSettingsToggle(title: "年费提醒", detail: "在年费考核到期前提醒确认达标情况。", icon: "calendar.badge.exclamationmark", isOn: $annualFeeReminderEnabled)
                    .onChange(of: annualFeeReminderEnabled) { _, enabled in
                        LocalCardPreferences.setAnnualFeeReminderEnabled(enabled)
                        NotificationCenter.default.post(name: .walletReminderPreferencesDidChange, object: nil)
                    }
                Divider()
                WalletSettingsToggle(title: "卡片过期提醒", detail: "卡片临近或已过有效期时提醒联系换卡。", icon: "creditcard", isOn: $expiryReminderEnabled)
                    .onChange(of: expiryReminderEnabled) { _, enabled in
                        LocalCardPreferences.setExpiryReminderEnabled(enabled)
                        NotificationCenter.default.post(name: .walletReminderPreferencesDidChange, object: nil)
                    }
            }
        }
        .onAppear {
            let prefs = LocalCardPreferences.reminderPreferences()
            billReminderEnabled = prefs.bill
            annualFeeReminderEnabled = prefs.annual
            expiryReminderEnabled = prefs.expiry
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletReminderPreferencesDidChange)) { _ in
            let prefs = LocalCardPreferences.reminderPreferences()
            billReminderEnabled = prefs.bill
            annualFeeReminderEnabled = prefs.annual
            expiryReminderEnabled = prefs.expiry
        }
    }

    private func skinOption(_ skin: WalletSkin) -> some View {
        let colors = WalletPalette(skin: skin, scheme: colorScheme)
        let selected = appearance.skin == skin
        return Button { appearance.skin = skin } label: {
            VStack(alignment: .leading, spacing: 12) {
                ZStack(alignment: .leading) {
                    RoundedRectangle(cornerRadius: 9).fill(LinearGradient(colors: colors.cardGradient, startPoint: .topLeading, endPoint: .bottomTrailing))
                    VStack(alignment: .leading, spacing: 8) {
                        Capsule().fill(.white.opacity(0.8)).frame(width: 60, height: 5)
                        Capsule().fill(.white.opacity(0.35)).frame(width: 100, height: 5)
                    }.padding(14)
                }
                .frame(height: 64).accessibilityHidden(true)
                HStack {
                    Text(skin.title).font(.system(size: 13, weight: .semibold))
                    Spacer()
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(selected ? colors.accent : Color.secondary).accessibilityHidden(true)
                }
            }
            .padding(12)
            .foregroundStyle(selected ? palette.accent : Color.primary)
            .background(palette.surface.opacity(selected ? 0.95 : 0.45), in: RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? palette.accent.opacity(0.45) : palette.line, lineWidth: 1))
            .contentShape(RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }

    private func iconOption(_ icon: WalletAppIcon) -> some View {
        let selected = appearance.appIcon == icon
        return Button {
            appearance.appIcon = icon
        } label: {
            VStack(spacing: 10) {
                ZStack(alignment: .topTrailing) {
                    Image(icon.assetName)
                        .resizable()
                        .scaledToFit()
                        .frame(width: 62, height: 62)
                        .accessibilityHidden(true)
                    if selected {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 15))
                            .foregroundStyle(palette.accent)
                            .background(Circle().fill(palette.surface).padding(2))
                            .offset(x: 4, y: -4)
                    }
                }
                Text(icon.title)
                    .font(.system(size: 12.5, weight: selected ? .semibold : .medium))
                    .foregroundStyle(selected ? palette.accent : Color.primary)
                    .lineLimit(1)
            }
            .padding(.vertical, 12)
            .padding(.horizontal, 8)
            .frame(maxWidth: .infinity)
            .background(palette.surface.opacity(selected ? 0.96 : 0.45), in: RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? palette.accent.opacity(0.5) : palette.line, lineWidth: selected ? 1.5 : 1))
            .contentShape(RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}
