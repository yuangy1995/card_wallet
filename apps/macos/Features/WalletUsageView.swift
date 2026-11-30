import SwiftUI

struct MacBestUsageView: View {
    let cards: [SharedCard]
    var onShowCard: ((SharedCard) -> Void)? = nil
    let onEdit: (SharedCard) -> Void
    @Binding var date: Date
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var ranked: [UsageItem] = []
    @State private var incomplete: [SharedCard] = []
    @State private var searchText = ""
    @State private var selectedCurrency = "ALL"
    @State private var showIncomplete = false

    private struct UsageItem: Identifiable {
        var id: String { card.id }
        let card: SharedCard
        let days: Int
        let brand: CardBrand
        let currencyCode: String
    }

    private var availableCurrencies: [String] {
        let set = Set(ranked.map(\.currencyCode).filter { !$0.isEmpty })
        return set.sorted()
    }

    private var filteredRanked: [UsageItem] {
        let keyword = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        return ranked.filter { item in
            let matchesCurrency = selectedCurrency == "ALL" || item.currencyCode == selectedCurrency
            guard matchesCurrency else { return false }
            guard !keyword.isEmpty else { return true }
            return item.card.bank.localizedCaseInsensitiveContains(keyword)
                || (item.card.alias ?? "").localizedCaseInsensitiveContains(keyword)
                || item.card.cardNumber.localizedCaseInsensitiveContains(keyword)
        }
    }

    private var maxDays: Int {
        max(filteredRanked.first?.days ?? 56, 1)
    }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 18) {
                WalletPageHeader(title: "优惠用卡", subtitle: String(localized: "选好消费日期，对比免息时长与额度，快速挑出最划算的信用卡。")) {
                    if let best = filteredRanked.first {
                        HStack(spacing: 6) {
                            Image(systemName: "sparkles").font(.system(size: 11, weight: .semibold))
                            Text("最长可享 \(best.days) 天免息").font(.system(size: 12, weight: .semibold)).monospacedDigit()
                        }
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(palette.selection, in: Capsule())
                        .overlay(Capsule().stroke(palette.accent.opacity(0.25), lineWidth: 1))
                    }
                }

                dateAndFilterConsole

                if ranked.isEmpty {
                    ContentUnavailableView("暂无可比较的信用卡", systemImage: "creditcard", description: Text("填写账单日和还款日后，即可比较免息时间。"))
                        .frame(maxWidth: .infinity, minHeight: 280)
                } else if filteredRanked.isEmpty {
                    ContentUnavailableView {
                        Label("没有符合条件的信用卡", systemImage: "magnifyingglass")
                    } description: {
                        Text("试试更换搜索关键词或切换其他币种。")
                    } actions: {
                        Button("重置筛选") {
                            searchText = ""
                            selectedCurrency = "ALL"
                        }
                    }
                    .frame(maxWidth: .infinity, minHeight: 240)
                } else {
                    topRecommendationsSection
                    allRankedSection
                }

                if !incomplete.isEmpty {
                    incompleteSection
                }

                Text("仅按已填写的账单日、还款日及账单日归属规则估算，实际免息期与优惠请以发卡行为准。")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(24)
            .walletTracklessScroll()
        }
        .scrollContentBackground(.hidden)
        .onAppear(perform: refresh)
        .onChange(of: cards) { _, _ in refresh() }
        .onChange(of: date) { _, _ in refresh() }
        .onReceive(NotificationCenter.default.publisher(for: .NSCalendarDayChanged)) { _ in
            if Calendar.current.isDateInYesterday(date) { date = Date() } else { refresh() }
        }
    }

    /// 快捷消费日期与筛选控制台
    private var dateAndFilterConsole: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                HStack(spacing: 6) {
                    Image(systemName: "calendar")
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(palette.accent)
                    Text("消费日期")
                        .font(.system(size: 12.5, weight: .semibold))
                }

                HStack(spacing: 5) {
                    quickDateChip("今天", target: Calendar.current.startOfDay(for: Date()))
                    quickDateChip("明天", target: Calendar.current.date(byAdding: .day, value: 1, to: Calendar.current.startOfDay(for: Date())) ?? Date())
                    quickDateChip("后天", target: Calendar.current.date(byAdding: .day, value: 2, to: Calendar.current.startOfDay(for: Date())) ?? Date())
                    quickDateChip("本周末", target: upcomingWeekendDate())
                }

                Spacer(minLength: 8)

                WalletDatePickerButton(date: $date, showStepButtons: true)
            }

            palette.line.frame(height: 1)

            HStack(spacing: 10) {
                HStack(spacing: 7) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 12))
                        .foregroundStyle(.secondary)
                    TextField("搜索银行、卡名或尾号", text: $searchText)
                        .textFieldStyle(.plain)
                        .font(.system(size: 12.5))
                    if !searchText.isEmpty {
                        Button { searchText = "" } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 11.5))
                                .foregroundStyle(.secondary)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 10)
                .frame(minWidth: 180, maxWidth: 280, minHeight: 30)
                .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.line, lineWidth: 1))

                if availableCurrencies.count > 1 {
                    palette.line.frame(width: 1, height: 18)
                    WalletChoiceBar(
                        title: "币种筛选",
                        selection: $selectedCurrency,
                        choices: [WalletChoice(value: "ALL", title: "全部币种")] + availableCurrencies.map {
                            WalletChoice(value: $0, title: LocalizedStringKey($0))
                        }
                    )
                }

                Spacer(minLength: 0)

                Text("共 \(filteredRanked.count) 张可比较")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }
        }
        .modifier(WalletSurface(padding: 14))
    }

    private func quickDateChip(_ title: LocalizedStringKey, target: Date) -> some View {
        let isSelected = Calendar.current.isDate(date, inSameDayAs: target)
        return Button {
            withAnimation(animation) { date = target }
        } label: {
            Text(title)
                .font(.system(size: 11.5, weight: isSelected ? .semibold : .medium))
                .foregroundStyle(isSelected ? palette.accent : Color.secondary)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(isSelected ? palette.selection : palette.background.opacity(0.55), in: Capsule())
                .overlay(Capsule().stroke(isSelected ? palette.accent.opacity(0.35) : palette.line, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    /// 顶部焦点推荐卡（Top 1~3 并排呈现）
    private var topRecommendationsSection: some View {
        let topItems = Array(filteredRanked.prefix(3))
        return VStack(alignment: .leading, spacing: 11) {
            HStack {
                Label("优先推荐", systemImage: "crown.fill")
                    .font(.system(size: 13.5, weight: .semibold))
                    .foregroundStyle(.primary)
                Spacer()
                Text("计划消费日：\(date.formatted(date: .abbreviated, time: .omitted))")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            HStack(alignment: .top, spacing: 14) {
                ForEach(Array(topItems.enumerated()), id: \.element.id) { index, item in
                    heroRecommendationCard(item, rank: index + 1)
                }
            }
            .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func heroRecommendationCard(_ item: UsageItem, rank: Int) -> some View {
        let isTop = rank == 1
        let repayDate = Calendar.current.date(byAdding: .day, value: item.days, to: date)
        let ratio = min(max(Double(item.days) / Double(max(maxDays, 56)), 0.15), 1.0)

        return VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Text(isTop ? "最推荐" : "第 \(rank) 推荐")
                    .font(.system(size: 10.5, weight: .semibold))
                    .foregroundStyle(isTop ? .white : palette.accent)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(isTop ? palette.accent : palette.selection, in: Capsule())
                Spacer(minLength: 4)
                CardBrandIcon(brand: item.brand, width: 32, height: 20)
            }

            HStack(spacing: 10) {
                WalletBankLogo(bank: item.card.bank, country: item.card.country, width: 34, height: 34)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text(item.card.alias?.isEmpty == false ? item.card.alias! : item.card.bank)
                        .font(.system(size: 14, weight: .semibold))
                        .lineLimit(1)
                    Text("\(item.card.bank) · 尾号 \(String(item.card.cardNumber.suffix(4)))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }

            HStack(alignment: .firstTextBaseline, spacing: 4) {
                Text(item.days.formatted())
                    .font(.system(size: 32, weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(isTop ? palette.accent : .primary)
                Text("天免息期")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer(minLength: 4)
                if let repayDate {
                    Text("预计 \(repayDate.formatted(.dateTime.month().day())) 还款")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }
            }

            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.line)
                    Capsule()
                        .fill(isTop ? palette.accent : palette.accent.opacity(0.65))
                        .frame(width: proxy.size.width * CGFloat(ratio))
                }
            }
            .frame(height: 6)
            .accessibilityHidden(true)

            palette.line.frame(height: 1)

            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("账单 \(item.card.accountBillDate ?? "—") 日 · 还款 \(item.card.dueDate ?? "—") 日")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    Text("额度 \(WalletFormat.amount(item.card.limit, currency: item.card.type))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }
                Spacer(minLength: 4)
                if let onShowCard {
                    Button { onShowCard(item.card) } label: {
                        Text("详情")
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(palette.selection, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
                Button { onEdit(item.card) } label: {
                    Image(systemName: "slider.horizontal.3")
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                        .frame(width: 24, height: 24)
                        .background(palette.background.opacity(0.6), in: Circle())
                }
                .buttonStyle(.plain)
                .help("调整账单与还款日期")
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(isTop ? palette.surface : palette.surface.opacity(0.75), in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(isTop ? palette.accent.opacity(0.55) : palette.edge, lineWidth: isTop ? 1.5 : 1)
        )
        .shadow(color: isTop ? palette.accent.opacity(0.1) : .clear, radius: 8, y: 3)
    }

    /// 完整免息期排行表（带可视化进度条与快捷操作）
    private var allRankedSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("全部免息期排行")
                    .font(.system(size: 14, weight: .semibold))
                Spacer()
                Text("点击卡片可查看详情")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }

            VStack(spacing: 8) {
                ForEach(Array(filteredRanked.enumerated()), id: \.element.id) { index, item in
                    let repayDate = Calendar.current.date(byAdding: .day, value: item.days, to: date)
                    let barRatio = min(max(Double(item.days) / Double(max(maxDays, 1)), 0.12), 1.0)
                    HStack(spacing: 12) {
                        Text("\(index + 1)")
                            .font(.system(size: 12, weight: .semibold))
                            .monospacedDigit()
                            .foregroundStyle(index < 3 ? palette.accent : Color.secondary)
                            .frame(width: 26, height: 26)
                            .background(index < 3 ? palette.selection : palette.line.opacity(0.5), in: RoundedRectangle(cornerRadius: 7))

                        WalletBankLogo(bank: item.card.bank, country: item.card.country, width: 28, height: 28)
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 6) {
                                Text(item.card.alias?.isEmpty == false ? item.card.alias! : item.card.bank)
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                                Text("\(item.card.bank) · \(String(item.card.cardNumber.suffix(4)))")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                            HStack(spacing: 8) {
                                Text("账单 \(item.card.accountBillDate ?? "—") 日 · 还款 \(item.card.dueDate ?? "—") 日")
                                if let repayDate {
                                    Text("预计 \(repayDate.formatted(.dateTime.month().day())) 还款")
                                }
                            }
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                        }
                        .frame(minWidth: 200, maxWidth: .infinity, alignment: .leading)

                        Text(WalletFormat.amount(item.card.limit, currency: item.card.type))
                            .font(.system(size: 12, weight: .medium))
                            .monospacedDigit()
                            .foregroundStyle(.secondary)
                            .frame(width: 96, alignment: .trailing)

                        GeometryReader { proxy in
                            ZStack(alignment: .leading) {
                                Capsule().fill(palette.line)
                                Capsule()
                                    .fill(palette.accent.opacity(index < 3 ? 0.85 : 0.55))
                                    .frame(width: proxy.size.width * CGFloat(barRatio))
                            }
                        }
                        .frame(width: 84, height: 7)
                        .accessibilityHidden(true)

                        HStack(alignment: .firstTextBaseline, spacing: 2) {
                            Text(item.days.formatted())
                                .font(.system(size: 18, weight: .semibold))
                                .monospacedDigit()
                                .foregroundStyle(index < 3 ? palette.accent : .primary)
                            Text("天")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        .frame(width: 48, alignment: .trailing)

                        Button("调整日期") { onEdit(item.card) }
                            .buttonStyle(.borderless)
                            .font(.caption)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.line, lineWidth: 1))
                    .contentShape(RoundedRectangle(cornerRadius: 10))
                    .onTapGesture { onShowCard?(item.card) }
                }
            }
        }
        .modifier(WalletSurface(padding: 18))
    }

    private var incompleteSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button {
                withAnimation(animation) { showIncomplete.toggle() }
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: "calendar.badge.plus")
                        .font(.system(size: 14))
                        .foregroundStyle(palette.warning)
                        .frame(width: 30, height: 30)
                        .background(palette.warning.opacity(0.12), in: RoundedRectangle(cornerRadius: 8))
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(incomplete.count) 张信用卡尚未参与比较")
                            .font(.system(size: 13, weight: .semibold))
                        Text("补充账单日和还款日后，即可自动加入免息期排行。")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: showIncomplete ? "chevron.up" : "chevron.down")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if showIncomplete {
                palette.line.frame(height: 1).padding(.vertical, 12)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 250), spacing: 10)], spacing: 10) {
                    ForEach(incomplete) { card in
                        HStack(spacing: 10) {
                            WalletBankLogo(bank: card.bank, country: card.country, width: 22, height: 22).accessibilityHidden(true)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(card.alias?.isEmpty == false ? card.alias! : card.bank)
                                    .font(.system(size: 12, weight: .medium))
                                    .lineLimit(1)
                                Text("\(card.bank) · 尾号 \(String(card.cardNumber.suffix(4)))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button("完善") { onEdit(card) }
                                .controlSize(.small)
                        }
                        .padding(10)
                        .background(palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 9))
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
                    }
                }
            }
        }
        .modifier(WalletSurface(padding: 15))
    }

    private func upcomingWeekendDate() -> Date {
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        let weekday = cal.component(.weekday, from: today) // 1=周日, 7=周六
        if weekday == 7 || weekday == 1 { return today }
        return cal.date(byAdding: .day, value: 7 - weekday, to: today) ?? today
    }

    private func refresh() {
        let items = cards.filter { $0.cardCategory != "debit" }.map { card in
            UsageItem(
                card: card,
                days: DateCalculator.calculateInterestFreeDays(card: card, today: date),
                brand: CardBrand.detect(from: card.cardNumber, level: card.level),
                currencyCode: (card.type ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            )
        }
        ranked = items.filter { $0.days >= 0 }.sorted { lhs, rhs in
            if lhs.days != rhs.days { return lhs.days > rhs.days }
            let lhsLimit = lhs.card.limit ?? 0
            let rhsLimit = rhs.card.limit ?? 0
            if lhsLimit != rhsLimit { return lhsLimit > rhsLimit }
            return lhs.id < rhs.id
        }
        incomplete = items.filter { $0.days < 0 }.map(\.card)
        if selectedCurrency != "ALL" && !availableCurrencies.contains(selectedCurrency) {
            selectedCurrency = "ALL"
        }
    }
}

/// 适配当前皮肤配色的自定义日期选择按钮与月历 Popover，替代割裂的系统原生日期框。
struct WalletDatePickerButton: View {
    @Binding var date: Date
    var showStepButtons: Bool = false
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var showingCalendar = false
    @State private var displayedMonth = Date()
    @State private var hoveredDay: Date? = nil

    private let calendar = Calendar.current
    private let weekdaySymbols = ["日", "一", "二", "三", "四", "五", "六"]

    private var formattedDateLabel: String {
        let formatter = DateFormatter()
        formatter.locale = Locale.current
        formatter.dateFormat = Locale.current.language.languageCode?.identifier == "zh" ? "yyyy年M月d日 EEE" : "MMM d, yyyy"
        return formatter.string(from: date)
    }

    private var monthHeaderTitle: String {
        let formatter = DateFormatter()
        formatter.locale = Locale.current
        formatter.dateFormat = Locale.current.language.languageCode?.identifier == "zh" ? "yyyy年M月" : "MMMM yyyy"
        return formatter.string(from: displayedMonth)
    }

    var body: some View {
        HStack(spacing: 4) {
            if showStepButtons {
                Button {
                    shiftDays(-1)
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 26, height: 28)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .help("前一天")
                .accessibilityLabel("前一天")

                palette.line.frame(width: 1, height: 14)
            }

            Button {
                displayedMonth = startOfMonth(for: date)
                showingCalendar.toggle()
            } label: {
                HStack(spacing: 7) {
                    Image(systemName: "calendar")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(palette.accent)
                    Text(formattedDateLabel)
                        .font(.system(size: 12, weight: .medium))
                        .monospacedDigit()
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Image(systemName: "chevron.down")
                        .font(.system(size: 9.5, weight: .semibold))
                        .foregroundStyle(.secondary)
                }
                .padding(.horizontal, 10)
                .frame(height: 28)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .popover(isPresented: $showingCalendar, arrowEdge: .bottom) {
                calendarPopoverContent
            }

            if showStepButtons {
                palette.line.frame(width: 1, height: 14)

                Button {
                    shiftDays(1)
                } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 26, height: 28)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .help("后一天")
                .accessibilityLabel("后一天")
            }
        }
        .padding(.horizontal, 2)
        .background(palette.background.opacity(0.75), in: RoundedRectangle(cornerRadius: 9))
        .overlay(
            RoundedRectangle(cornerRadius: 9)
                .stroke(showingCalendar ? palette.accent.opacity(0.6) : palette.line, lineWidth: 1)
        )
    }

    private var calendarPopoverContent: some View {
        let days = calendarGridDays(for: displayedMonth)
        return VStack(spacing: 12) {
            // 顶部月份导航与今天按钮
            HStack(spacing: 8) {
                Button { shiftMonth(-1) } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 26, height: 26)
                        .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 7))
                }
                .buttonStyle(.plain)
                .help("上个月")

                Text(monthHeaderTitle)
                    .font(.system(size: 13.5, weight: .semibold))
                    .monospacedDigit()
                    .frame(maxWidth: .infinity)

                Button { shiftMonth(1) } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 26, height: 26)
                        .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 7))
                }
                .buttonStyle(.plain)
                .help("下个月")

                Button {
                    let today = calendar.startOfDay(for: Date())
                    withAnimation(animation) {
                        date = today
                        displayedMonth = startOfMonth(for: today)
                    }
                    showingCalendar = false
                } label: {
                    Text("今天")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 5)
                        .background(palette.selection, in: Capsule())
                }
                .buttonStyle(.plain)
            }

            // 星期表头
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 4) {
                ForEach(weekdaySymbols, id: \.self) { symbol in
                    Text(LocalizedStringKey(symbol))
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(.secondary)
                        .frame(height: 22)
                }
            }

            // 日期网格
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 5) {
                ForEach(days, id: \.self) { day in
                    let isSelected = calendar.isDate(day, inSameDayAs: date)
                    let isToday = calendar.isDateInToday(day)
                    let isCurrentMonth = calendar.isDate(day, equalTo: displayedMonth, toGranularity: .month)
                    let isHovered = hoveredDay.map { calendar.isDate($0, inSameDayAs: day) } ?? false

                    Button {
                        withAnimation(animation) {
                            date = day
                        }
                        showingCalendar = false
                    } label: {
                        Text("\(calendar.component(.day, from: day))")
                            .font(.system(size: 12.5, weight: isSelected || isToday ? .semibold : .regular))
                            .monospacedDigit()
                            .foregroundStyle(
                                isSelected ? Color.white :
                                    isToday ? palette.accent :
                                    isCurrentMonth ? Color.primary : Color.secondary.opacity(0.45)
                            )
                            .frame(maxWidth: .infinity)
                            .frame(height: 30)
                            .background(
                                isSelected ? palette.accent :
                                    isHovered ? palette.selection :
                                    isToday ? palette.selection.opacity(0.55) : .clear,
                                in: RoundedRectangle(cornerRadius: 8)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(isToday && !isSelected ? palette.accent.opacity(0.45) : .clear, lineWidth: 1)
                            )
                            .contentShape(RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                    .onHover { hovering in
                        hoveredDay = hovering ? day : (isHovered ? nil : hoveredDay)
                    }
                }
            }
        }
        .padding(14)
        .frame(width: 266)
        .background(palette.surface)
    }

    private func shiftDays(_ offset: Int) {
        if let next = calendar.date(byAdding: .day, value: offset, to: date) {
            withAnimation(animation) { date = next }
        }
    }

    private func shiftMonth(_ offset: Int) {
        if let next = calendar.date(byAdding: .month, value: offset, to: displayedMonth) {
            displayedMonth = startOfMonth(for: next)
        }
    }

    private func startOfMonth(for target: Date) -> Date {
        let components = calendar.dateComponents([.year, .month], from: target)
        return calendar.date(from: components) ?? target
    }

    private func calendarGridDays(for month: Date) -> [Date] {
        let firstOfMonth = startOfMonth(for: month)
        let weekday = calendar.component(.weekday, from: firstOfMonth) // 1=周日
        let leadingDays = weekday - 1
        let gridStart = calendar.date(byAdding: .day, value: -leadingDays, to: firstOfMonth) ?? firstOfMonth
        return (0..<42).compactMap { calendar.date(byAdding: .day, value: $0, to: gridStart) }
    }
}
