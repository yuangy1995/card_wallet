import SwiftUI

public enum NavigationSection: Hashable {
    case allCards, annualFeeAlert, bestUsage, statistics, cardCheck, sync, settings
}

public struct SidebarView: View {
    @Binding public var selection: NavigationSection?
    @Binding public var selectedBank: String
    public let cards: [SharedCard]
    public let hasPassword: Bool
    public let onLock: () -> Void
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var reminderCount = 0
    @State private var issueCount = 0
    @State private var banks: [BankShortcut] = []
    @State private var banksExpanded = true

    public init(selection: Binding<NavigationSection?>, selectedBank: Binding<String>, cards: [SharedCard], hasPassword: Bool, onLock: @escaping () -> Void) {
        _selection = selection
        _selectedBank = selectedBank
        self.cards = cards
        self.hasPassword = hasPassword
        self.onLock = onLock
    }

    public var body: some View {
        VStack(spacing: 0) {
            brandHeader

            // 固定主功能导航区，不随底部长银行列表滚走
            VStack(alignment: .leading, spacing: 3) {
                sectionTitle("卡包")
                item("全部卡片", icon: "rectangle.stack", section: .allCards, count: cards.count)
                item("卡片提醒", icon: "calendar.badge.clock", section: .annualFeeAlert, count: reminderCount, emphasizeCount: reminderCount > 0)
                item("优惠用卡", icon: "sparkles", section: .bestUsage)

                sectionTitle("工具")
                    .padding(.top, 10)
                item("卡片统计", icon: "chart.bar.xaxis", section: .statistics)
                item("检查卡片", icon: "checkmark.shield", section: .cardCheck, count: issueCount, emphasizeCount: issueCount > 0)
                item("设置", icon: "slider.horizontal.3", section: .settings)
            }
            .padding(.horizontal, 12)
            .padding(.bottom, 12)

            if !banks.isEmpty {
                palette.line.frame(height: 1)
                    .padding(.horizontal, 14)

                bankSectionHeader

                if banksExpanded {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 2) {
                            ForEach(banks) { bank in
                                bankRow(bank)
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 4)
                        .walletTracklessScroll()
                    }
                    .scrollContentBackground(.hidden)
                    .frame(maxHeight: .infinity)
                } else {
                    Spacer(minLength: 0)
                }
            } else {
                Spacer(minLength: 0)
            }

            bottomDock
        }
        .background(WalletBackground(palette: palette))
        .navigationSplitViewColumnWidth(min: 196, ideal: 212, max: 256)
        .onAppear(perform: refresh)
        .onChange(of: cards) { _, _ in refresh() }
        .onReceive(NotificationCenter.default.publisher(for: .NSCalendarDayChanged)) { _ in refresh() }
    }

    private var brandHeader: some View {
        HStack(spacing: 10) {
            Image("WalletLogo")
                .resizable()
                .scaledToFit()
                .frame(width: 34, height: 34)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("卡包").font(.system(size: 18, weight: .semibold))
                Text("卡片整理助手").font(.system(size: 10.5)).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
        .padding(.bottom, 14)
    }

    private func sectionTitle(_ title: LocalizedStringKey) -> some View {
        Text(title)
            .font(.system(size: 10.5, weight: .medium))
            .foregroundStyle(.secondary.opacity(0.85))
            .padding(.horizontal, 10)
            .padding(.bottom, 3)
    }

    private var bankSectionHeader: some View {
        HStack(spacing: 6) {
            Button {
                withAnimation(animation) { banksExpanded.toggle() }
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: banksExpanded ? "chevron.down" : "chevron.right")
                        .font(.system(size: 9, weight: .semibold))
                        .frame(width: 10)
                    Text("按银行")
                        .font(.system(size: 11, weight: .medium))
                    Text("\(banks.count)")
                        .font(.system(size: 10, weight: .medium))
                        .monospacedDigit()
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(palette.selection, in: Capsule())
                }
                .foregroundStyle(.secondary)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Spacer(minLength: 4)

            if selection == .allCards && !selectedBank.isEmpty {
                Button {
                    withAnimation(animation) { selectedBank = "" }
                } label: {
                    Text("全部")
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundStyle(palette.accent)
                }
                .buttonStyle(.plain)
                .help("清除银行筛选")
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 11)
        .padding(.bottom, 6)
    }

    private func bankRow(_ bank: BankShortcut) -> some View {
        let isActive = selection == .allCards && selectedBank == bank.name
        return Button {
            withAnimation(animation) {
                selectedBank = isActive ? "" : bank.name
                selection = .allCards
            }
        } label: {
            HStack(spacing: 8) {
                WalletBankLogo(bank: bank.name, width: 18, height: 18).accessibilityHidden(true)
                Text(bank.name)
                    .font(.system(size: 12, weight: isActive ? .semibold : .regular))
                    .lineLimit(1)
                Spacer(minLength: 4)
                Text(bank.count.formatted())
                    .font(.system(size: 10.5, weight: isActive ? .semibold : .regular))
                    .monospacedDigit()
                    .foregroundStyle(isActive ? palette.accent : Color.secondary.opacity(0.85))
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6.5)
            .foregroundStyle(isActive ? palette.accent : Color.primary.opacity(0.78))
            .background(isActive ? palette.surface.opacity(0.95) : .clear, in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(isActive ? palette.accent.opacity(0.28) : .clear, lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("筛选银行：\(bank.name)"))
        .accessibilityAddTraits(isActive ? [.isSelected] : [])
    }

    private var bottomDock: some View {
        VStack(spacing: 10) {
            palette.line.frame(height: 1)
            Button { selection = .sync } label: { WalletSidebarSyncStatus(selected: selection == .sync) }
                .buttonStyle(.plain)
                .accessibilityAddTraits(selection == .sync ? [.isSelected] : [])
            HStack(spacing: 8) {
                Label("本机卡片已加密", systemImage: "shield.lefthalf.filled")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                Spacer(minLength: 0)
                if hasPassword {
                    Button(action: onLock) {
                        Image(systemName: "lock")
                            .font(.system(size: 11.5))
                            .frame(width: 24, height: 24)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .foregroundStyle(.secondary)
                    .help("锁定卡包")
                    .accessibilityLabel("锁定卡包")
                }
                Button { NSApplication.shared.terminate(nil) } label: {
                    Image(systemName: "power")
                        .font(.system(size: 11.5))
                        .frame(width: 24, height: 24)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .foregroundStyle(.secondary)
                .help("退出卡包")
                .accessibilityLabel("退出卡包")
            }
            .padding(.horizontal, 2)
        }
        .padding(.horizontal, 12)
        .padding(.bottom, 12)
        .padding(.top, 6)
    }

    private func item(_ title: LocalizedStringKey, icon: String, section: NavigationSection, count: Int = 0, emphasizeCount: Bool = false) -> some View {
        let isSelected = selection == section && (section != .allCards || selectedBank.isEmpty)
        return Button {
            withAnimation(animation) {
                if section == .allCards { selectedBank = "" }
                selection = section
            }
        } label: {
            HStack(spacing: 9) {
                Image(systemName: icon)
                    .font(.system(size: 13))
                    .frame(width: 18)
                    .accessibilityHidden(true)
                Text(title)
                    .lineLimit(1)
                Spacer(minLength: 4)
                if count > 0 {
                    Text(count.formatted())
                        .font(.system(size: 10.5, weight: .medium))
                        .monospacedDigit()
                        .foregroundStyle(emphasizeCount ? palette.warning : (isSelected ? palette.accent : Color.secondary))
                        .padding(.horizontal, 6.5)
                        .padding(.vertical, 2)
                        .background(
                            (emphasizeCount ? palette.warning.opacity(0.12) : (isSelected ? palette.selection : palette.line.opacity(0.55))),
                            in: Capsule()
                        )
                }
            }
            .font(.system(size: 13, weight: isSelected ? .semibold : .regular))
            .foregroundStyle(isSelected ? palette.accent : Color.primary.opacity(0.78))
            .padding(.horizontal, 10)
            .frame(minHeight: 34)
            .background(isSelected ? palette.surface.opacity(0.95) : .clear, in: RoundedRectangle(cornerRadius: 9))
            .overlay(RoundedRectangle(cornerRadius: 9).stroke(isSelected ? palette.edge : .clear, lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
    }

    private func refresh() {
        let groups = Dictionary(grouping: cards) { BankNameNormalizer.normalizedKey($0.bank) }
        banks = groups.filter { !$0.key.isEmpty }.map { BankShortcut(name: BankNameNormalizer.groupDisplayName($0.value.map(\.bank)), count: $0.value.count) }.sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
        reminderCount = DateCalculator.billingCycleReminderItems(for: cards).count
            + cards.filter { DateCalculator.annualFeeDetection(for: $0) != nil }.count
            + cards.filter { let state = DateCalculator.cardExpiryStatus(valid: $0.valid); return state == .expired || state == .soonExpiring }.count
        issueCount = DateCalculator.analyzeDataQuality(cards: cards).count
    }

    private struct BankShortcut: Identifiable {
        var id: String { name }
        let name: String
        let count: Int
    }
}

private struct WalletSidebarSyncStatus: View {
    let selected: Bool
    @ObservedObject private var bridge = WebDAVBridgeService.shared
    @Environment(\.walletPalette) private var palette
    var body: some View {
        HStack(spacing: 9) {
            WalletSyncSpinIcon(
                systemName: bridge.isSyncing ? "arrow.triangle.2.circlepath" : "icloud",
                isSpinning: bridge.isSyncing
            )
            .font(.system(size: 14))
            .foregroundStyle(palette.accent)
            .frame(width: 28, height: 28)
            .background(palette.selection, in: RoundedRectangle(cornerRadius: 8))
            VStack(alignment: .leading, spacing: 2) {
                Text("云端同步").font(.system(size: 12, weight: .semibold)).foregroundStyle(.primary)
                Text(bridge.isSyncing ? "正在同步" : "查看状态与记录").font(.system(size: 10)).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
            Image(systemName: "chevron.right").font(.system(size: 9, weight: .semibold)).foregroundStyle(.secondary)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 9)
        .background(palette.surface.opacity(selected ? 0.96 : 0.72), in: RoundedRectangle(cornerRadius: 11))
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(selected ? palette.accent.opacity(0.45) : palette.edge, lineWidth: 1))
        .contentShape(RoundedRectangle(cornerRadius: 11))
    }
}

/// 同步状态图标：同步进行中时顺时针平滑持续旋转，非同步状态立即静止。
struct WalletSyncSpinIcon: View {
    let systemName: String
    let isSpinning: Bool
    @State private var rotated = false
    @Environment(\.walletAnimation) private var walletAnimation

    var body: some View {
        if isSpinning {
            Image(systemName: systemName)
                .rotationEffect(.degrees(rotated ? 360 : 0))
                .onAppear(perform: startSpinIfAllowed)
                .onDisappear { rotated = false }
                .onChange(of: walletAnimation == nil) { _, disabled in
                    if disabled {
                        rotated = false
                    } else {
                        startSpinIfAllowed()
                    }
                }
        } else {
            Image(systemName: systemName)
        }
    }

    private func startSpinIfAllowed() {
        guard walletAnimation != nil else { return }
        rotated = false
        DispatchQueue.main.async {
            guard isSpinning, walletAnimation != nil else { return }
            withAnimation(.linear(duration: 1.05).repeatForever(autoreverses: false)) {
                rotated = true
            }
        }
    }
}
