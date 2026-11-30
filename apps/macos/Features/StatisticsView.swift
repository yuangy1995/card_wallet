import SwiftUI
import UniformTypeIdentifiers

public struct StatisticsView: View {
    public let cards: [SharedCard]
    public var onShowCard: ((SharedCard) -> Void)?
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var snapshot = CardStatistics(cards: [])
    @State private var activeTab: StatsTab = .limits
    @State private var currency = "CNY"
    @State private var feeStatus = "2"
    @State private var expandedBankKey: String?
    @State private var exportFailed = false
    @State private var feeReviewExpanded = true
    @State private var limitReviewExpanded = true
    @State private var lowLimitReviewExpanded = false
    private let statuses = [("2", "待确认"), ("1", "已达标"), ("3", "终免年费")]

    private enum StatsTab: String, CaseIterable, Identifiable {
        case limits = "额度分布"
        case health = "年费与有效期"
        case review = "深度体检"
        var id: String { rawValue }
        var icon: String {
            switch self {
            case .limits: return "chart.bar.xaxis"
            case .health: return "checkmark.shield"
            case .review: return "stethoscope"
            }
        }
    }

    public init(cards: [SharedCard], onShowCard: ((SharedCard) -> Void)? = nil) {
        self.cards = cards
        self.onShowCard = onShowCard
    }

    public var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 18) {
                WalletPageHeader(title: "卡片统计", subtitle: String(localized: "额度分布、年费达标与卡片健康度一览。")) {
                    Button(action: exportReport) { Label("导出报告", systemImage: "square.and.arrow.up") }
                        .disabled(cards.isEmpty)
                }

                if cards.isEmpty {
                    ContentUnavailableView("还没有统计数据", systemImage: "chart.bar.xaxis", description: Text("添加卡片后，这里会显示额度与年费概况。"))
                        .frame(maxWidth: .infinity, minHeight: 320)
                } else {
                    kpiStrip
                    tabBar
                    switch activeTab {
                    case .limits:
                        limitsDashboard
                    case .health:
                        healthDashboard
                    case .review:
                        reviewDashboard
                    }
                }
            }
            .padding(24)
            .walletTracklessScroll()
        }
        .scrollContentBackground(.hidden)
        .onAppear(perform: refresh)
        .onChange(of: cards) { _, _ in refresh() }
        .onReceive(NotificationCenter.default.publisher(for: .NSCalendarDayChanged)) { _ in refresh() }
        .alert("报告未能保存", isPresented: $exportFailed) { Button("好", role: .cancel) {} } message: {
            Text("请选择可写入的位置后重试。")
        }
    }

    /// 顶部 4 列紧凑等高核心指标卡
    private var kpiStrip: some View {
        let totalCount = max(cards.count, 1)
        let creditRatio = CGFloat(snapshot.creditCards.count) / CGFloat(totalCount)
        let pendingCount = snapshot.cards(withFeeStatus: "2").count
        let expiry = DateCalculator.cardExpiryStats(for: cards)
        let attentionCount = pendingCount + expiry.expiredCards + expiry.soonExpiring
        let activeTotalLimit = snapshot.totalLimits[currency]

        return HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("全部卡片").font(.caption).foregroundStyle(.secondary)
                    Spacer()
                    Image(systemName: "rectangle.stack").font(.caption).foregroundStyle(palette.accent)
                }
                Text("\(cards.count) 张")
                    .font(.system(size: 24, weight: .semibold))
                    .monospacedDigit()
                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule().fill(palette.line)
                        Capsule().fill(palette.accent.opacity(0.82)).frame(width: proxy.size.width * creditRatio)
                    }
                }
                .frame(height: 5)
                .accessibilityHidden(true)
                Text("\(snapshot.creditCards.count) 信用 · \(snapshot.debitCards.count) 储蓄")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .modifier(WalletSurface(padding: 14))

            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("发卡银行").font(.caption).foregroundStyle(.secondary)
                    Spacer()
                    Image(systemName: "building.columns").font(.caption).foregroundStyle(palette.accent)
                }
                Text("\(snapshot.bankCount) 家")
                    .font(.system(size: 24, weight: .semibold))
                    .monospacedDigit()
                Spacer(minLength: 2)
                Text("还款日分布于 \(snapshot.dueDates.count) 个日期")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .modifier(WalletSurface(padding: 14))

            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(currency.isEmpty ? "信用总额" : "\(currency) 总额度")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Spacer()
                    if snapshot.currencies.count > 1 {
                        Text("\(snapshot.currencies.count) 币种")
                            .font(.system(size: 10, weight: .medium))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(palette.selection, in: Capsule())
                    }
                }
                Text(activeTotalLimit.map { WalletFormat.amount($0, currency: currency) } ?? "—")
                    .font(.system(size: 22, weight: .semibold))
                    .monospacedDigit()
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Spacer(minLength: 2)
                Text("共享额度自动去重统计")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .modifier(WalletSurface(padding: 14))

            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("卡片健康度").font(.caption).foregroundStyle(.secondary)
                    Spacer()
                    Image(systemName: attentionCount > 0 ? "exclamationmark.triangle" : "checkmark.seal.fill")
                        .font(.caption)
                        .foregroundStyle(attentionCount > 0 ? palette.warning : palette.success)
                }
                Text(attentionCount > 0 ? "\(attentionCount) 项待留意" : "状态良好")
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundStyle(attentionCount > 0 ? palette.warning : palette.success)
                    .monospacedDigit()
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Spacer(minLength: 2)
                Text(attentionCount > 0 ? "年费 \(pendingCount) · 有效期 \(expiry.expiredCards + expiry.soonExpiring)" : "年费与有效期均正常")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .modifier(WalletSurface(padding: 14))
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    /// 看板视角切换栏
    private var tabBar: some View {
        let reviewTotal = snapshot.pendingFees.count + snapshot.oldLimitUpdates.count + snapshot.lowLimitCards.count
        return HStack(spacing: 6) {
            ForEach(StatsTab.allCases) { tab in
                let isSelected = activeTab == tab
                Button {
                    withAnimation(animation) { activeTab = tab }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: tab.icon).font(.system(size: 12))
                        Text(LocalizedStringKey(tab.rawValue)).font(.system(size: 12.5, weight: isSelected ? .semibold : .medium))
                        if tab == .review && reviewTotal > 0 {
                            Text("\(reviewTotal)")
                                .font(.system(size: 10, weight: .semibold))
                                .monospacedDigit()
                                .padding(.horizontal, 5.5)
                                .padding(.vertical, 1)
                                .background(isSelected ? palette.selection : palette.line.opacity(0.6), in: Capsule())
                        }
                    }
                    .foregroundStyle(isSelected ? palette.accent : Color.secondary)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(isSelected ? palette.surface.opacity(0.96) : .clear, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(isSelected ? palette.accent.opacity(0.28) : .clear, lineWidth: 1))
                    .contentShape(RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
            }
            Spacer(minLength: 0)
        }
        .padding(5)
        .background(palette.surface.opacity(0.65), in: RoundedRectangle(cornerRadius: 11))
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.edge, lineWidth: 1))
    }

    // MARK: - 视角一：额度分布（多币种切换 + 双栏交互看板）
    private var limitsDashboard: some View {
        VStack(alignment: .leading, spacing: 16) {
            currencySummary

            HStack(alignment: .top, spacing: 16) {
                bankDistribution
                    .frame(maxWidth: .infinity)
                VStack(spacing: 16) {
                    cardBrandDistributionCard
                    debitCoverageCard
                }
                .frame(width: 268)
            }
        }
    }

    private var currencySummary: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                Text("多币种额度切换").font(.system(size: 14, weight: .semibold))
                Spacer()
                Text("点击币种卡片可切换下方银行排行")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            if snapshot.currencies.isEmpty {
                Text("暂无已填写的信用额度。")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } else {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 175), spacing: 10)], spacing: 10) {
                    ForEach(snapshot.currencies, id: \.self) { code in
                        let isSelected = currency == code
                        let bankCountForCurrency = snapshot.bankLimits.filter { $0.currency == code }.count
                        Button {
                            withAnimation(animation) {
                                currency = code
                                expandedBankKey = nil
                            }
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(code.isEmpty ? String(localized: "未设置币种") : code)
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(isSelected ? palette.accent : Color.secondary)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(isSelected ? palette.selection : palette.line.opacity(0.6), in: Capsule())
                                    Spacer()
                                    Text("\(bankCountForCurrency) 家银行")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                                Text(WalletFormat.amount(snapshot.totalLimits[code], currency: code))
                                    .font(.system(size: 19, weight: .semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.75)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                isSelected ? palette.surface : palette.background.opacity(0.55),
                                in: RoundedRectangle(cornerRadius: 10)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(isSelected ? palette.accent.opacity(0.55) : palette.line, lineWidth: isSelected ? 1.35 : 1)
                            )
                            .contentShape(RoundedRectangle(cornerRadius: 10))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .modifier(WalletSurface(padding: 16))
    }

    private var bankDistribution: some View {
        let limits = snapshot.bankLimits.filter { $0.currency == currency }
        let maximum = limits.map(\.amount).max() ?? 1
        let total = max(limits.reduce(0) { $0 + $1.amount }, 1)

        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("银行信用额度排行").font(.system(size: 14, weight: .semibold))
                    Text("点击任意银行行可展开查看名下卡片")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Text("\(limits.count) 家银行")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }

            if limits.isEmpty {
                Text("暂无已填写的信用额度。").font(.caption).foregroundStyle(.secondary)
            } else {
                VStack(spacing: 6) {
                    ForEach(Array(limits.enumerated()), id: \.element.id) { index, item in
                        let share = Int((item.amount / total * 100).rounded())
                        let bankKey = BankNameNormalizer.normalizedKey(item.bank)
                        let isExpanded = expandedBankKey == item.id
                        let bankCards = snapshot.creditCards.filter {
                            BankNameNormalizer.normalizedKey($0.bank) == bankKey
                            && (($0.type ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased() == currency)
                        }

                        VStack(alignment: .leading, spacing: 8) {
                            Button {
                                withAnimation(animation) {
                                    expandedBankKey = isExpanded ? nil : item.id
                                }
                            } label: {
                                HStack(spacing: 10) {
                                    Text("\(index + 1)")
                                        .font(.system(size: 11, weight: .semibold))
                                        .monospacedDigit()
                                        .foregroundStyle(index < 3 ? palette.accent : Color.secondary)
                                        .frame(width: 18, alignment: .trailing)
                                    WalletBankLogo(bank: item.bank, width: 20, height: 20)
                                        .accessibilityHidden(true)
                                    Text(item.bank)
                                        .font(.system(size: 12.5, weight: .medium))
                                        .frame(width: 94, alignment: .leading)
                                        .lineLimit(1)
                                    GeometryReader { proxy in
                                        ZStack(alignment: .leading) {
                                            Capsule().fill(palette.line)
                                            Capsule()
                                                .fill(palette.accent.opacity(index < 3 ? 0.88 : 0.65))
                                                .frame(width: max(6, proxy.size.width * CGFloat(item.amount / maximum)))
                                        }
                                    }
                                    .frame(height: 8)
                                    .accessibilityHidden(true)
                                    Text("\(share)%")
                                        .font(.system(size: 11))
                                        .monospacedDigit()
                                        .foregroundStyle(.secondary)
                                        .frame(width: 30, alignment: .trailing)
                                    Text(WalletFormat.amount(item.amount, currency: currency))
                                        .font(.system(size: 12.5, weight: .semibold))
                                        .monospacedDigit()
                                        .frame(width: 98, alignment: .trailing)
                                    Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                                        .font(.system(size: 9.5, weight: .semibold))
                                        .foregroundStyle(.secondary)
                                        .frame(width: 12)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(isExpanded ? palette.selection : .clear, in: RoundedRectangle(cornerRadius: 8))
                                .contentShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)

                            if isExpanded && !bankCards.isEmpty {
                                VStack(spacing: 6) {
                                    ForEach(bankCards) { card in
                                        HStack(spacing: 8) {
                                            Text(card.alias?.isEmpty == false ? card.alias! : card.bank)
                                                .font(.system(size: 12, weight: .medium))
                                                .lineLimit(1)
                                            Text("尾号 \(String(card.cardNumber.suffix(4)))")
                                                .font(.caption2)
                                                .foregroundStyle(.secondary)
                                                .monospacedDigit()
                                            if card.isSharedLimit {
                                                Text("共享")
                                                    .font(.system(size: 9.5, weight: .medium))
                                                    .foregroundStyle(palette.accent)
                                                    .padding(.horizontal, 5)
                                                    .padding(.vertical, 1)
                                                    .background(palette.selection, in: Capsule())
                                            }
                                            Spacer()
                                            Text(WalletFormat.amount(card.limit, currency: card.type))
                                                .font(.caption)
                                                .monospacedDigit()
                                                .foregroundStyle(.secondary)
                                            if let onShowCard {
                                                Button("查看") { onShowCard(card) }
                                                    .buttonStyle(.borderless)
                                                    .font(.caption2)
                                            }
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(palette.background.opacity(0.5), in: RoundedRectangle(cornerRadius: 8))
                                    }
                                }
                                .padding(.leading, 28)
                                .padding(.bottom, 4)
                            }
                        }
                    }
                }
            }
        }
        .modifier(WalletSurface(padding: 16))
    }

    private struct BrandCount: Identifiable {
        let brand: CardBrand
        let count: Int
        var id: CardBrand { brand }
    }

    private var cardBrandDistributionCard: some View {
        let grouped = Dictionary(grouping: snapshot.creditCards) { CardBrand.detect(from: $0.cardNumber, level: $0.level) }
        let sorted: [BrandCount] = grouped.map { BrandCount(brand: $0.key, count: $0.value.count) }
            .sorted { lhs, rhs in
                lhs.count == rhs.count ? lhs.brand.displayName < rhs.brand.displayName : lhs.count > rhs.count
            }
        let maxCount = max(sorted.first?.count ?? 1, 1)

        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("信用卡组织").font(.system(size: 14, weight: .semibold))
                Spacer()
                Text("\(snapshot.creditCards.count) 张").font(.caption).foregroundStyle(.secondary).monospacedDigit()
            }
            if sorted.isEmpty {
                Text("暂无信用卡记录。").font(.caption).foregroundStyle(.secondary)
            } else {
                VStack(spacing: 10) {
                    ForEach(sorted) { entry in
                        VStack(alignment: .leading, spacing: 5) {
                            HStack(spacing: 8) {
                                CardBrandIcon(brand: entry.brand, width: 26, height: 16)
                                Text(entry.brand.displayName).font(.system(size: 12, weight: .medium))
                                Spacer()
                                Text("\(entry.count) 张")
                                    .font(.system(size: 12, weight: .semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(.secondary)
                            }
                            GeometryReader { proxy in
                                ZStack(alignment: .leading) {
                                    Capsule().fill(palette.line)
                                    Capsule()
                                        .fill(palette.accent.opacity(0.75))
                                        .frame(width: max(6, proxy.size.width * CGFloat(Double(entry.count) / Double(maxCount))))
                                }
                            }
                            .frame(height: 5)
                            .accessibilityHidden(true)
                        }
                    }
                }
            }
        }
        .modifier(WalletSurface(padding: 16))
    }

    private var debitCoverageCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("储蓄卡覆盖").font(.system(size: 14, weight: .semibold))
            HStack(spacing: 10) {
                miniStat("地区", value: "\(snapshot.debitCountries)")
                miniStat("银行", value: "\(snapshot.debitBanks)")
                miniStat("币种", value: "\(snapshot.debitCurrencies)")
            }
            Text("共持有 \(snapshot.debitCards.count) 张储蓄卡，不计入信用额度汇总。")
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .modifier(WalletSurface(padding: 16))
    }

    private func miniStat(_ label: LocalizedStringKey, value: String) -> some View {
        VStack(spacing: 4) {
            Text(value)
                .font(.system(size: 18, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(palette.accent)
            Text(label)
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(palette.background.opacity(0.55), in: RoundedRectangle(cornerRadius: 9))
        .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
    }

    // MARK: - 视角二：年费与有效期
    private var healthDashboard: some View {
        let expiry = DateCalculator.cardExpiryStats(for: cards)
        let expiredOrSoonCards = cards.filter {
            let state = DateCalculator.cardExpiryStatus(valid: $0.valid)
            return state == .expired || state == .soonExpiring
        }

        return HStack(alignment: .top, spacing: 16) {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("年费达标情况").font(.system(size: 14, weight: .semibold))
                    Spacer()
                    Text("仅统计信用卡").font(.caption).foregroundStyle(.secondary)
                }
                HStack(spacing: 10) {
                    ForEach(statuses, id: \.0) { status in
                        let isSelected = feeStatus == status.0
                        let count = snapshot.cards(withFeeStatus: status.0).count
                        Button { withAnimation(animation) { feeStatus = status.0 } } label: {
                            VStack(alignment: .leading, spacing: 5) {
                                Text(LocalizedStringKey(status.1)).font(.caption)
                                Text("\(count) 张")
                                    .font(.system(size: 20, weight: .semibold))
                                    .monospacedDigit()
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(12)
                            .foregroundStyle(isSelected ? palette.accent : .primary)
                            .background(isSelected ? palette.selection : palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 10))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(isSelected ? palette.accent.opacity(0.4) : palette.line, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }
                palette.line.frame(height: 1)
                let matchingCards = snapshot.cards(withFeeStatus: feeStatus)
                if matchingCards.isEmpty {
                    Text("这个分类暂时没有卡片。").font(.caption).foregroundStyle(.secondary).padding(.vertical, 8)
                } else {
                    VStack(spacing: 8) {
                        ForEach(matchingCards) { card in
                            cardRow(card, detail: card.isQualified == "3"
                                    ? String(localized: "终免年费")
                                    : String(localized: "年费 \(WalletFormat.amount(card.annualFee, currency: card.type)) · 下次 \(WalletFormat.date(card.nextAnnualFeeCollectionTime))"))
                        }
                    }
                }
            }
            .frame(maxWidth: .infinity)
            .modifier(WalletSurface(padding: 18))

            VStack(alignment: .leading, spacing: 14) {
                Text("卡片有效期健康度").font(.system(size: 14, weight: .semibold))
                HStack(spacing: 10) {
                    expiryPill("已过期", count: expiry.expiredCards, color: .red)
                    expiryPill("即将到期", count: expiry.soonExpiring, color: palette.warning)
                    expiryPill("正常", count: expiry.normalCards, color: palette.success)
                }
                palette.line.frame(height: 1)
                if expiredOrSoonCards.isEmpty {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill").foregroundStyle(palette.success)
                        Text("所有已填有效期的卡片均处于正常状态。").font(.caption).foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 8)
                } else {
                    VStack(spacing: 8) {
                        ForEach(expiredOrSoonCards) { card in
                            let isExpired = DateCalculator.cardExpiryStatus(valid: card.valid) == .expired
                            cardRow(card, detail: "\(card.valid ?? "—") · \(isExpired ? String(localized: "已过期") : String(localized: "即将到期"))")
                        }
                    }
                }
            }
            .frame(width: 310)
            .modifier(WalletSurface(padding: 18))
        }
    }

    private func expiryPill(_ title: LocalizedStringKey, count: Int, color: Color) -> some View {
        VStack(spacing: 4) {
            Text("\(count)")
                .font(.system(size: 20, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(count > 0 ? color : .secondary)
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(palette.background.opacity(0.5), in: RoundedRectangle(cornerRadius: 9))
        .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
    }

    // MARK: - 视角三：深度体检
    private var reviewDashboard: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("依据已填写的卡片信息自动整理，便于核对年费、提额周期与低额度卡。")
                .font(.caption)
                .foregroundStyle(.secondary)

            reviewPanel("年费待确认", subtitle: String(localized: "未来六十天内需要留意的年费"), icon: "calendar.badge.exclamationmark", count: snapshot.pendingFees.count, expanded: $feeReviewExpanded) {
                VStack(alignment: .leading, spacing: 10) {
                    if snapshot.pendingFees.isEmpty { Text("暂时没有需要留意的年费。").font(.caption).foregroundStyle(.secondary) }
                    ForEach(snapshot.pendingFees) { item in
                        cardRow(item.card, detail: String(localized: "\(item.days) 天后收取 · \(WalletFormat.amount(item.card.annualFee, currency: item.card.type))"))
                    }
                    let fees = snapshot.annualFees.filter { $0.value > 0 }.sorted { $0.key < $1.key }.map { WalletFormat.amount($0.value, currency: $0.key) }.joined(separator: " / ")
                    if !fees.isEmpty { Text("所有待确认卡片的年费合计：\(fees)").font(.caption).foregroundStyle(.secondary) }
                }.padding(.top, 12)
            }
            reviewPanel("提额记录", subtitle: String(localized: "距上次记录已满一百八十天"), icon: "clock.arrow.circlepath", count: snapshot.oldLimitUpdates.count, expanded: $limitReviewExpanded) {
                VStack(spacing: 10) {
                    if snapshot.oldLimitUpdates.isEmpty { Text("暂无符合条件的记录。").font(.caption).foregroundStyle(.secondary) }
                    ForEach(snapshot.oldLimitUpdates) { item in cardRow(item.card, detail: String(localized: "距上次提额 \(item.days) 天")) }
                }.padding(.top, 12)
            }
            reviewPanel("低额度卡片", subtitle: String(localized: "按已填写的额度筛选，未填写的不计入"), icon: "creditcard", count: snapshot.lowLimitCards.count, expanded: $lowLimitReviewExpanded) {
                VStack(alignment: .leading, spacing: 10) {
                    Text("人民币低于 5,000 元、美元或欧元低于 800、港币低于 6,000、日元低于 100,000；其他币种按 5,000 筛选。未填写额度的卡片不计入。")
                        .font(.caption).foregroundStyle(.secondary)
                    ForEach(snapshot.lowLimitCards) { card in cardRow(card, detail: WalletFormat.amount(card.limit, currency: card.type)) }
                    if snapshot.lowLimitCards.isEmpty { Text("暂无符合条件的卡片。").font(.caption).foregroundStyle(.secondary) }
                }.padding(.top, 12)
            }
        }
    }

    private func reviewPanel<Content: View>(_ title: LocalizedStringKey, subtitle: String, icon: String, count: Int, expanded: Binding<Bool>, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Button { withAnimation(animation) { expanded.wrappedValue.toggle() } } label: {
                HStack(spacing: 12) {
                    Image(systemName: icon).font(.system(size: 16)).foregroundStyle(palette.accent)
                        .frame(width: 36, height: 36).background(palette.selection, in: RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 3) {
                        Text(title).font(.system(size: 14, weight: .semibold))
                        Text(subtitle).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 10)
                    Text("\(count) 张").font(.system(size: 12, weight: .medium)).monospacedDigit()
                        .foregroundStyle(palette.accent).padding(.horizontal, 10).padding(.vertical, 4)
                        .background(palette.selection, in: Capsule())
                    Image(systemName: expanded.wrappedValue ? "chevron.up" : "chevron.down").font(.caption).foregroundStyle(.secondary)
                }.contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityValue(expanded.wrappedValue ? "已展开" : "已收起")
            if expanded.wrappedValue {
                palette.line.frame(height: 1).padding(.top, 14)
                content().frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .modifier(WalletSurface(padding: 16))
    }

    private func cardRow(_ card: SharedCard, detail: String) -> some View {
        HStack(spacing: 10) {
            WalletBankLogo(bank: card.bank, country: card.country, width: 28, height: 28)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(card.bank) · \(String(card.cardNumber.suffix(4)))").font(.system(size: 12.5, weight: .semibold))
                if let alias = card.alias, !alias.isEmpty { Text(alias).font(.caption).foregroundStyle(.secondary).lineLimit(1) }
            }
            Spacer(minLength: 8)
            Text(detail)
                .font(.caption)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.trailing)
                .lineLimit(2)
            if let onShowCard {
                Button { onShowCard(card) } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(palette.accent)
                }
                .buttonStyle(.plain)
                .help("查看卡片")
                .accessibilityLabel("查看卡片")
            }
        }
        .padding(.horizontal, 11)
        .padding(.vertical, 9)
        .background(palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.line, lineWidth: 1))
        .contentShape(RoundedRectangle(cornerRadius: 10))
        .onTapGesture { onShowCard?(card) }
    }

    private func refresh() {
        snapshot = CardStatistics(cards: cards)
        if !snapshot.currencies.contains(currency) { currency = snapshot.currencies.first ?? "CNY" }
    }

    private func exportReport() {
        let panel = NSSavePanel()
        panel.allowedContentTypes = [.commaSeparatedText]
        panel.nameFieldStringValue = "卡片统计_\(Date().ISO8601Format().prefix(10)).csv"
        panel.begin { response in
            guard response == .OK, let url = panel.url, !AutoLockManager.shared.isLocked else { return }
            var rows = [
                [String(localized: "全部卡片"), String(localized: "信用卡"), String(localized: "储蓄卡"), String(localized: "发卡银行")],
                ["\(snapshot.cards.count)", "\(snapshot.creditCards.count)", "\(snapshot.debitCards.count)", "\(snapshot.bankCount)"],
                [], [String(localized: "银行"), String(localized: "币种"), String(localized: "信用额度")]
            ]
            rows += snapshot.bankLimits.map { [$0.bank, $0.currency, String($0.amount)] }
            rows += [[], [String(localized: "年费状态"), String(localized: "卡片数量")]]
            rows += statuses.map { [NSLocalizedString($0.1, comment: ""), String(snapshot.cards(withFeeStatus: $0.0).count)] }
            rows += [[], [String(localized: "储蓄卡地区"), String(localized: "储蓄卡银行"), String(localized: "储蓄卡币种")], ["\(snapshot.debitCountries)", "\(snapshot.debitBanks)", "\(snapshot.debitCurrencies)"]]
            do { try ("\u{FEFF}" + rows.map(CardStatistics.csvRow).joined()).write(to: url, atomically: true, encoding: .utf8) }
            catch { exportFailed = true }
        }
    }
}
