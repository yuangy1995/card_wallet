import SwiftUI

struct AllCardsView: View {
    let cards: [SharedCard]
    @Binding var searchText: String
    @Binding var selectedCardID: String?
    @Binding var selectedBank: String
    let searchFocusRequest: Int
    @Binding var cardCategoryFilter: CardCategoryFilter
    @Binding var groupBy: GroupOption
    @Binding var sortBy: SortOption
    @Binding var cardEditRequest: CardEditRequest?
    @Binding var detailCard: SharedCard?
    var onOpenReminders: (() -> Void)? = nil
    let onDelete: (SharedCard) -> Void
    let onUpdateStatus: (SharedCard, String) -> Void
    let onBatchUpdate: (Set<String>, BatchUpdateRequest) -> Void
    let onBatchDelete: (Set<String>) -> Void

    @EnvironmentObject private var appearance: WalletAppearance
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @AppStorage("wallet_favorite_card_ids_v1") private var favoriteStorage = ""
    @AppStorage("wallet_only_favorites_v1") private var onlyFavorites = false
    private var favoriteIDs: Set<String> { LocalCardPreferences.favoriteIDs(favoriteStorage) }
    @AppStorage("wallet_card_layout") private var layout = "list"
    @State private var preparedCards: [CardCatalogItem] = []
    @State private var groups: [CardCatalogGroup] = []
    @State private var catalogTask: Task<Void, Never>?
    @State private var needsPreparation = true
    @State private var isPreparingCatalog = true
    @State private var collapsedGroups: Set<String> = []
    @State private var selectedCardIDs: Set<String> = []
    @State private var isSelectionMode = false
    @State private var showingBatchEditor = false
    @State private var showingBatchDeleteConfirmation = false
    @FocusState private var searchFocused: Bool
    @FocusState private var focusedCard: String?

    private var query: CardCatalogQuery {
        CardCatalogQuery(search: searchText, bank: selectedBank, category: cardCategoryFilter, group: groupBy, sort: sortBy)
    }
    private var visibleItems: [CardCatalogItem] { groups.flatMap(\.items) }
    private var selectedCard: SharedCard? { cards.first { $0.id == selectedCardID } }
    private var reminderCount: Int { preparedCards.filter(\.needsAnnualReview).count }
    private var hasActiveFilterBadges: Bool { !selectedBank.isEmpty || onlyFavorites }

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 14) {
                header
                unifiedToolbar
                if hasActiveFilterBadges { activeFilterStrip }
                if isSelectionMode { batchBar }

                if groups.isEmpty && isPreparingCatalog && !cards.isEmpty {
                    ProgressView("正在整理卡片…").frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if groups.isEmpty {
                    ContentUnavailableView {
                        Label(cards.isEmpty ? "还没有卡片" : "没有找到卡片", systemImage: "creditcard")
                    } description: {
                        Text(cards.isEmpty ? "添加第一张卡片，开始整理你的卡包。" : "试试其他银行名称或卡号后四位。")
                    } actions: {
                        if cards.isEmpty {
                            Button("添加卡片", action: addCard).buttonStyle(.borderedProminent)
                        } else {
                            Button("清除筛选") { searchText = ""; selectedBank = ""; cardCategoryFilter = .all; onlyFavorites = false }
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    catalog
                }

                footerBar
            }
            .padding(.horizontal, 24)
            .padding(.top, 22)
            .padding(.bottom, 16)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

            if let card = selectedCard {
                palette.line.frame(width: 1)
                WalletCardInspector(
                    card: card,
                    isFavorite: favoriteIDs.contains(card.id),
                    onToggleFavorite: { LocalCardPreferences.toggle(card.id) },
                    onEdit: { edit(card) },
                    onViewDetails: { detailCard = card },
                    onUpdateStatus: { onUpdateStatus(card, $0) }
                )
                .frame(width: 296)
                .background(WalletBackground(palette: palette))
            }
        }
        .onAppear(perform: prepare)
        .onChange(of: cards) { _, _ in prepare() }
        .onReceive(NotificationCenter.default.publisher(for: .NSCalendarDayChanged)) { _ in prepare() }
        .onChange(of: query) { _, _ in refreshGroups() }
        .onChange(of: favoriteStorage) { _, _ in refreshGroups() }
        .onChange(of: onlyFavorites) { _, _ in refreshGroups() }
        .onDisappear { catalogTask?.cancel() }
        .task(id: searchFocusRequest) { if searchFocusRequest > 0 { searchFocused = true } }
        .sheet(isPresented: $showingBatchEditor) {
            MacBatchEditView(selectedCount: selectedCardIDs.count) { request in
                onBatchUpdate(selectedCardIDs, request)
                selectedCardIDs.removeAll()
                isSelectionMode = false
            }
            .modifier(WalletThemeModifier())
        }
        .alert("删除所选卡片？", isPresented: $showingBatchDeleteConfirmation) {
            Button("取消", role: .cancel) {}
            Button("删除 \(selectedCardIDs.count) 张卡片", role: .destructive) {
                onBatchDelete(selectedCardIDs)
                selectedCardIDs.removeAll()
                isSelectionMode = false
            }
        } message: {
            Text("卡片及关联提醒将被删除；同步后，其他设备也会删除这些卡片。此操作无法撤销。")
        }
    }

    private var header: some View {
        let bankCount = Set(cards.map { BankNameNormalizer.normalizedKey($0.bank) }.filter { !$0.isEmpty }).count
        let subtitle = selectedBank.isEmpty
            ? String(localized: "\(cards.count) 张卡片 · \(bankCount) 家银行")
            : String(localized: "已筛选：\(selectedBank) · 共 \(visibleItems.count) 张")
        return WalletPageHeader(title: "我的卡包", subtitle: subtitle) {
            HStack(spacing: 10) {
                if reminderCount > 0 {
                    Button {
                        onOpenReminders?()
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "calendar.badge.exclamationmark")
                                .font(.system(size: 11.5, weight: .medium))
                            Text("\(reminderCount) 张年费待留意")
                                .font(.system(size: 12, weight: .medium))
                        }
                        .foregroundStyle(palette.warning)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(palette.warning.opacity(0.11), in: Capsule())
                        .overlay(Capsule().stroke(palette.warning.opacity(0.24), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .help("前往卡片提醒查看年费详情")
                }
                Button(action: addCard) { Label("添加卡片", systemImage: "plus") }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.regular)
            }
        }
    }

    /// 一体化搜索与筛选控制带，消除多层松散堆叠
    private var unifiedToolbar: some View {
        HStack(spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 12.5))
                    .foregroundStyle(.secondary)
                TextField("搜索银行、卡名或尾号", text: $searchText)
                    .textFieldStyle(.plain)
                    .font(.system(size: 13))
                    .focused($searchFocused)
                if !searchText.isEmpty {
                    Button { searchText = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 12))
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清除搜索")
                } else {
                    Text("⌘F")
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundStyle(.tertiary)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 2)
                        .background(palette.line.opacity(0.5), in: RoundedRectangle(cornerRadius: 4))
                }
            }
            .padding(.horizontal, 10)
            .frame(minWidth: 180, maxWidth: .infinity, minHeight: 32)
            .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.line, lineWidth: 1))

            palette.line.frame(width: 1, height: 20)

            WalletChoiceBar(
                title: "卡片类别",
                selection: $cardCategoryFilter,
                choices: CardCategoryFilter.allCases.map { WalletChoice(value: $0, title: LocalizedStringKey($0.rawValue)) }
            )

            palette.line.frame(width: 1, height: 20)

            HStack(spacing: 4) {
                Button {
                    withAnimation(animation) { onlyFavorites.toggle() }
                } label: {
                    Image(systemName: onlyFavorites ? "star.fill" : "star")
                        .font(.system(size: 12.5, weight: .medium))
                        .foregroundStyle(onlyFavorites ? palette.accent : Color.secondary)
                        .frame(width: 30, height: 30)
                        .background(onlyFavorites ? palette.selection : .clear, in: RoundedRectangle(cornerRadius: 8))
                        .contentShape(RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
                .help(onlyFavorites ? "显示全部卡片" : "只看收藏")
                .accessibilityLabel(onlyFavorites ? "显示全部卡片" : "只看收藏")

                WalletChoiceBar(title: "排列方式", selection: $layout, choices: [
                    WalletChoice(value: "list", title: "列表视图", icon: "list.bullet"),
                    WalletChoice(value: "grid", title: "卡片视图", icon: "square.grid.2x2")
                ], iconOnly: true)

                Menu {
                    Picker("分组", selection: $groupBy) {
                        ForEach(GroupOption.allCases) { option in Label(LocalizedStringKey(option.rawValue), systemImage: option.icon).tag(option) }
                    }
                    Picker("排序", selection: $sortBy) {
                        ForEach(SortOption.allCases) { option in Label(LocalizedStringKey(option.rawValue), systemImage: option.icon).tag(option) }
                    }
                    if groupBy != .none {
                        Divider()
                        Button("展开所有分组") { collapsedGroups.removeAll() }
                        Button("收起所有分组") { collapsedGroups = Set(groups.map(\.id)) }
                    }
                } label: {
                    Image(systemName: "slider.horizontal.3")
                        .font(.system(size: 12.5, weight: .medium))
                        .foregroundStyle(groupBy != .none ? palette.accent : Color.secondary)
                        .frame(width: 30, height: 30)
                        .background(groupBy != .none ? palette.selection : .clear, in: RoundedRectangle(cornerRadius: 8))
                        .contentShape(RoundedRectangle(cornerRadius: 8))
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .help("分组与排序")
                .accessibilityLabel("分组与排序")
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(palette.surface.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(palette.edge, lineWidth: 1))
    }

    private var activeFilterStrip: some View {
        HStack(spacing: 8) {
            if !selectedBank.isEmpty {
                HStack(spacing: 6) {
                    WalletBankLogo(bank: selectedBank, width: 15, height: 15).accessibilityHidden(true)
                    Text(selectedBank).font(.system(size: 11.5, weight: .medium))
                    Button { withAnimation(animation) { selectedBank = "" } } label: {
                        Image(systemName: "xmark.circle.fill").font(.system(size: 11))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清除银行筛选")
                }
                .foregroundStyle(palette.accent)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(palette.selection, in: Capsule())
            }
            if onlyFavorites {
                HStack(spacing: 5) {
                    Image(systemName: "star.fill").font(.system(size: 10.5))
                    Text("只看收藏").font(.system(size: 11.5, weight: .medium))
                    Button { withAnimation(animation) { onlyFavorites = false } } label: {
                        Image(systemName: "xmark.circle.fill").font(.system(size: 11))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("取消只看收藏")
                }
                .foregroundStyle(palette.accent)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(palette.selection, in: Capsule())
            }
            Spacer(minLength: 0)
            Button("清除筛选") {
                withAnimation(animation) {
                    selectedBank = ""
                    onlyFavorites = false
                    cardCategoryFilter = .all
                    searchText = ""
                }
            }
            .buttonStyle(.borderless)
            .font(.caption)
        }
    }

    private var batchBar: some View {
        HStack(spacing: 12) {
            Label("已选 \(selectedCardIDs.count) 张", systemImage: "checkmark.circle.fill")
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(palette.accent)
            Button(selectedCardIDs.isSuperset(of: Set(visibleItems.map(\.id))) ? "取消全选" : "全选当前结果") {
                let ids = Set(visibleItems.map(\.id))
                if selectedCardIDs.isSuperset(of: ids) { selectedCardIDs.subtract(ids) } else { selectedCardIDs.formUnion(ids) }
            }
            .buttonStyle(.borderless)
            .font(.caption)
            Spacer(minLength: 0)
            Button("批量修改") { showingBatchEditor = true }
                .disabled(selectedCardIDs.isEmpty)
            Button("批量删除", role: .destructive) { showingBatchDeleteConfirmation = true }
                .disabled(selectedCardIDs.isEmpty)
        }
        .controlSize(.small)
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(palette.selection, in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.accent.opacity(0.22), lineWidth: 1))
    }

    private var footerBar: some View {
        VStack(spacing: 10) {
            palette.line.frame(height: 1)
            HStack {
                Text("共显示 \(visibleItems.count) 张卡片")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
                Spacer()
                Button {
                    withAnimation(animation) {
                        isSelectionMode.toggle()
                        if !isSelectionMode { selectedCardIDs.removeAll() }
                    }
                } label: {
                    Label(isSelectionMode ? "完成选择" : "批量操作", systemImage: isSelectionMode ? "checkmark" : "checklist")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(isSelectionMode ? palette.accent : Color.secondary)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var catalog: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: layout == "grid" ? 14 : 6) {
                    ForEach(groups) { group in
                        if groupBy != .none {
                            Button {
                                withAnimation(animation) {
                                    if collapsedGroups.contains(group.id) { collapsedGroups.remove(group.id) } else { collapsedGroups.insert(group.id) }
                                }
                            } label: {
                                HStack(spacing: 8) {
                                    Image(systemName: collapsedGroups.contains(group.id) ? "chevron.right" : "chevron.down")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundStyle(.secondary)
                                        .frame(width: 12)
                                    Text(group.title)
                                        .font(.system(size: 12.5, weight: .semibold))
                                        .lineLimit(1)
                                    Text("\(group.items.count) 张")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(palette.selection, in: Capsule())
                                    Spacer()
                                    if !group.limits.isEmpty {
                                        let summary = group.limits.keys.sorted().compactMap { code in
                                            group.limits[code].map { WalletFormat.amount($0, currency: code) }
                                        }.joined(separator: " · ")
                                        Text(summary)
                                            .font(.caption2)
                                            .monospacedDigit()
                                            .foregroundStyle(.secondary)
                                            .lineLimit(1)
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(palette.surface.opacity(0.5), in: RoundedRectangle(cornerRadius: 8))
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                        if !collapsedGroups.contains(group.id) {
                            if layout == "grid" {
                                LazyVGrid(columns: [GridItem(.adaptive(minimum: 232, maximum: 320), spacing: 14)], spacing: 14) {
                                    ForEach(group.items) { item in
                                        entry(item, grid: true, scrollTo: { proxy.scrollTo($0, anchor: .center) })
                                            .id(item.id)
                                    }
                                }
                            } else {
                                ForEach(group.items) { item in
                                    entry(item, grid: false, scrollTo: { proxy.scrollTo($0, anchor: .center) })
                                        .id(item.id)
                                }
                            }
                        }
                    }
                }
                .padding(.vertical, 2)
                .padding(.trailing, 4)
                .walletTracklessScroll()
            }
            .scrollContentBackground(.hidden)
        }
    }

    private func entry(_ item: CardCatalogItem, grid: Bool, scrollTo: @escaping (String) -> Void) -> some View {
        let isSelected = isSelectionMode ? selectedCardIDs.contains(item.id) : selectedCardID == item.id
        return Button {
            focusedCard = item.id
            if isSelectionMode {
                if selectedCardIDs.contains(item.id) { selectedCardIDs.remove(item.id) } else { selectedCardIDs.insert(item.id) }
            } else {
                withAnimation(animation) { selectedCardID = item.id }
            }
        } label: {
            WalletCatalogRow(
                item: item,
                grid: grid,
                selected: isSelected,
                selectionMode: isSelectionMode,
                isFavorite: favoriteIDs.contains(item.id),
                compact: appearance.compactList
            )
        }
        .buttonStyle(.plain)
        .focusable()
        .focusEffectDisabled()
        .focused($focusedCard, equals: item.id)
        .overlay(
            RoundedRectangle(cornerRadius: 13)
                .stroke(focusedCard == item.id && !isSelected ? palette.accent.opacity(0.45) : .clear, lineWidth: 1)
                .allowsHitTesting(false)
        )
        .onKeyPress(.upArrow) { moveSelection(from: item.id, step: -1, scrollTo: scrollTo); return .handled }
        .onKeyPress(.downArrow) { moveSelection(from: item.id, step: 1, scrollTo: scrollTo); return .handled }
        .contextMenu {
            Button { LocalCardPreferences.toggle(item.id) } label: {
                Label(favoriteIDs.contains(item.id) ? "取消收藏" : "收藏卡片", systemImage: favoriteIDs.contains(item.id) ? "star.slash" : "star")
            }
            Button("查看完整详情") { detailCard = item.card }
            Button("编辑卡片") { edit(item.card) }
            if item.card.cardCategory != "debit" {
                Divider()
                Button("确认本周期已达标") { onUpdateStatus(item.card, "1") }
                Button("标记为未达标") { onUpdateStatus(item.card, "2") }
                Button("终免年费") { onUpdateStatus(item.card, "3") }
            }
            Divider()
            Button("删除卡片", role: .destructive) { onDelete(item.card) }
        }
    }

    private func moveSelection(from id: String, step: Int, scrollTo: (String) -> Void) {
        let navigationItems = groups.filter { !collapsedGroups.contains($0.id) }.flatMap(\.items)
        guard let current = navigationItems.firstIndex(where: { $0.id == id }) else { return }
        let next = current + step
        guard navigationItems.indices.contains(next) else { return }
        focusedCard = navigationItems[next].id
        if !isSelectionMode { selectedCardID = navigationItems[next].id }
        scrollTo(navigationItems[next].id)
    }

    private func prepare() {
        needsPreparation = true
        selectedCardIDs.formIntersection(Set(cards.map(\.id)))
        refreshGroups()
    }
    private func refreshGroups() {
        catalogTask?.cancel()
        isPreparingCatalog = true
        let cardsSnapshot = cards
        let cachedItems = preparedCards
        let querySnapshot = query
        let favorites = favoriteIDs
        let favoritesOnly = onlyFavorites
        let rebuildItems = needsPreparation
        catalogTask = Task { @MainActor in
            let result = await Task.detached(priority: .userInitiated) {
                let items = rebuildItems ? cardsSnapshot.map(CardCatalogItem.init) : cachedItems
                return (items, CardCatalog.groups(items: favoritesOnly ? items.filter { favorites.contains($0.id) } : items, query: querySnapshot))
            }.value
            guard !Task.isCancelled else { return }
            preparedCards = result.0
            groups = result.1
            needsPreparation = false
            isPreparingCatalog = false
            collapsedGroups.formIntersection(Set(groups.map(\.id)))
            if !visibleItems.contains(where: { $0.id == selectedCardID }) { selectedCardID = visibleItems.first?.id }
        }
    }
    private func addCard() { cardEditRequest = CardEditRequest(mode: "add", card: nil, cardCategory: cardCategoryFilter == .debit ? "debit" : "credit") }
    private func edit(_ card: SharedCard) { cardEditRequest = CardEditRequest(mode: "edit", card: card) }
}

struct WalletCatalogRow: View {
    let item: CardCatalogItem
    let grid: Bool
    let selected: Bool
    let selectionMode: Bool
    var isFavorite: Bool = false
    let compact: Bool
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var hovered = false

    private var displayTitle: String {
        if let alias = item.card.alias, !alias.isEmpty { return alias }
        return item.card.bank
    }

    var body: some View {
        Group {
            if grid {
                VStack(alignment: .leading, spacing: 10) {
                    ZStack(alignment: .topLeading) {
                        WalletCardFace(card: item.card).frame(height: 140)
                        if selectionMode {
                            Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundStyle(selected ? palette.accent : .white)
                                .padding(4)
                                .background(.ultraThinMaterial, in: Circle())
                                .padding(8)
                        }
                    }
                    HStack(alignment: .center, spacing: 8) {
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 4) {
                                if isFavorite {
                                    Image(systemName: "star.fill")
                                        .font(.system(size: 10))
                                        .foregroundStyle(palette.accent)
                                        .accessibilityLabel("已收藏")
                                }
                                Text(displayTitle)
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                            }
                            Text(item.card.cardCategory == "debit"
                                 ? "\(item.card.bank) · \(String(localized: "储蓄卡"))"
                                 : (item.card.isSharedLimit
                                    ? "\(WalletFormat.amount(item.card.limit, currency: item.card.type)) · \(String(localized: "共享"))"
                                    : WalletFormat.amount(item.card.limit, currency: item.card.type)))
                                .font(.system(size: 11))
                                .foregroundStyle(.secondary)
                                .monospacedDigit()
                                .lineLimit(1)
                        }
                        Spacer(minLength: 4)
                        WalletAnnualBadge(card: item.card)
                    }
                    .padding(.horizontal, 2)
                }
                .padding(10)
                .background(
                    selected ? palette.surface : hovered ? palette.surface.opacity(0.84) : palette.surface.opacity(0.58),
                    in: RoundedRectangle(cornerRadius: 14)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 14)
                        .stroke(selected ? palette.accent.opacity(0.65) : palette.edge, lineWidth: selected ? 1.5 : 1)
                )
                .shadow(color: selected ? palette.accent.opacity(0.12) : .clear, radius: 8, y: 3)
            } else {
                HStack(spacing: 12) {
                    if selectionMode {
                        Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(selected ? palette.accent : Color.secondary)
                    }
                    WalletBankLogo(bank: item.card.bank, country: item.card.country, width: 32, height: 32)
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 5) {
                            if isFavorite {
                                Image(systemName: "star.fill")
                                    .font(.system(size: 10))
                                    .foregroundStyle(palette.accent)
                                    .accessibilityLabel("已收藏")
                            }
                            Text(item.card.bank)
                                .font(.system(size: 13, weight: .semibold))
                                .lineLimit(1)
                        }
                        Text("\(item.card.alias?.isEmpty == false ? item.card.alias! : (item.card.level ?? "")) · 尾号 \(String(item.card.cardNumber.suffix(4)))")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    CardBrandIcon(brand: item.brand, width: 34, height: 22)
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(item.card.cardCategory == "debit" ? "—" : WalletFormat.amount(item.card.limit, currency: item.card.type))
                            .font(.system(size: 12.5, weight: .medium))
                            .monospacedDigit()
                        if item.card.isSharedLimit && item.card.cardCategory != "debit" {
                            Text("同行共享").font(.system(size: 10)).foregroundStyle(.secondary)
                        }
                    }
                    .frame(minWidth: 78, alignment: .trailing)
                    WalletAnnualBadge(card: item.card).frame(width: 76, alignment: .trailing)
                }
                .padding(.horizontal, 12)
                .frame(minHeight: compact ? 58 : 72)
                .background(
                    selected ? palette.surface : hovered ? palette.surface.opacity(0.75) : palette.surface.opacity(0.42),
                    in: RoundedRectangle(cornerRadius: 11)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 11)
                        .stroke(selected ? palette.accent.opacity(0.55) : palette.edge.opacity(hovered ? 0.9 : 0.55), lineWidth: selected ? 1.25 : 1)
                )
            }
        }
        .contentShape(Rectangle())
        .onHover { hovered = $0 }
        .animation(animation, value: hovered)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

private struct WalletCardInspector: View {
    let card: SharedCard
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onViewDetails: () -> Void
    let onUpdateStatus: (String) -> Void
    @Environment(\.walletPalette) private var palette
    @State private var copied = false

    private var titleText: String {
        if let alias = card.alias, !alias.isEmpty { return alias }
        return card.bank
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // 顶栏标题与快捷动作
                HStack(spacing: 8) {
                    Text("卡片详情")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Button(action: onToggleFavorite) {
                        Image(systemName: isFavorite ? "star.fill" : "star")
                            .font(.system(size: 12.5))
                            .foregroundStyle(isFavorite ? palette.accent : Color.secondary)
                            .frame(width: 26, height: 26)
                            .background(palette.surface.opacity(0.7), in: RoundedRectangle(cornerRadius: 7))
                    }
                    .buttonStyle(.plain)
                    .help(isFavorite ? "取消收藏" : "收藏卡片")
                    .accessibilityLabel(isFavorite ? "取消收藏" : "收藏卡片")

                    Button(action: onViewDetails) {
                        Image(systemName: "arrow.up.left.and.arrow.down.right")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                            .frame(width: 26, height: 26)
                            .background(palette.surface.opacity(0.7), in: RoundedRectangle(cornerRadius: 7))
                    }
                    .buttonStyle(.plain)
                    .help("查看完整详情")
                    .accessibilityLabel("查看完整详情")
                }

                WalletCardFace(card: card).frame(height: 152)
                CardAttachmentStrip(images: card.cardImages)

                // 卡片名称、元信息与核心操作
                VStack(alignment: .leading, spacing: 10) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(titleText)
                            .font(.system(size: 16.5, weight: .semibold))
                            .fixedSize(horizontal: false, vertical: true)
                        HStack(spacing: 6) {
                            Text("\(card.bank) · 尾号 \(String(card.cardNumber.suffix(4)))")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                            Spacer(minLength: 4)
                            if let currency = card.type, !currency.isEmpty {
                                Text("\(card.country) · \(currency)")
                                    .font(.system(size: 10, weight: .medium))
                                    .foregroundStyle(.secondary)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(palette.selection, in: Capsule())
                            }
                        }
                    }

                    HStack(spacing: 8) {
                        Button {
                            SensitivePasteboard.copy(card.cardNumber)
                            copied = true
                        } label: {
                            Label(copied ? "已复制" : "复制卡号", systemImage: copied ? "checkmark" : "doc.on.doc")
                                .font(.system(size: 12, weight: .medium))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 7)
                                .foregroundStyle(copied ? palette.success : palette.accent)
                                .background(palette.selection, in: RoundedRectangle(cornerRadius: 8))
                        }
                        .buttonStyle(.plain)

                        Button(action: onEdit) {
                            Label("编辑卡片", systemImage: "pencil")
                                .font(.system(size: 12, weight: .medium))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 7)
                                .foregroundStyle(.primary)
                                .background(palette.surface.opacity(0.85), in: RoundedRectangle(cornerRadius: 8))
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.line, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }

                // 核心参数统一结构化卡片
                VStack(alignment: .leading, spacing: 12) {
                    if card.cardCategory != "debit" {
                        HStack(alignment: .top, spacing: 12) {
                            WalletFieldValue(title: "信用额度", value: WalletFormat.amount(card.limit, currency: card.type))
                            WalletFieldValue(title: "额度类型", value: card.isSharedLimit ? String(localized: "同行共享") : String(localized: "独立额度"))
                        }
                        palette.line.frame(height: 1)
                        HStack(alignment: .top, spacing: 12) {
                            WalletFieldValue(title: "账单日", value: WalletFormat.day(card.accountBillDate))
                            WalletFieldValue(title: "还款日", value: WalletFormat.day(card.dueDate))
                        }
                    } else {
                        HStack(alignment: .top, spacing: 12) {
                            WalletFieldValue(title: "卡片类别", value: String(localized: "储蓄卡"))
                            WalletFieldValue(title: "有效期", value: card.valid ?? String(localized: "未填写"))
                        }
                    }
                }
                .modifier(WalletSurface(padding: 13))

                // 年费管理卡片
                if card.cardCategory != "debit" {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("年费管理").font(.system(size: 12.5, weight: .semibold))
                            Spacer()
                            WalletAnnualBadge(card: card)
                        }
                        if card.isQualified != "3" {
                            HStack(alignment: .firstTextBaseline) {
                                Text(WalletFormat.amount(card.annualFee, currency: card.type))
                                    .font(.system(size: 14, weight: .semibold))
                                    .monospacedDigit()
                                Spacer()
                                Text("下次：\(WalletFormat.date(card.nextAnnualFeeCollectionTime))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            if card.isQualified != "1" || DateCalculator.annualFeeDetection(for: card) != nil {
                                Button { onUpdateStatus("1") } label: {
                                    Label("确认本周期已达标", systemImage: "checkmark.circle")
                                        .font(.system(size: 11.5, weight: .medium))
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 6)
                                        .foregroundStyle(palette.accent)
                                        .background(palette.selection, in: RoundedRectangle(cornerRadius: 7))
                                }
                                .buttonStyle(.plain)
                            }
                        } else {
                            Text("此卡片已设为终免年费")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .modifier(WalletSurface(padding: 13))
                }

                // 权益与备注卡片
                VStack(alignment: .leading, spacing: 8) {
                    Text("权益与备注")
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(.primary)
                    Text(card.equity?.isEmpty == false ? card.equity! : String(localized: "暂无权益说明"))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                    if let remark = card.remark, !remark.isEmpty {
                        palette.line.frame(height: 1)
                        Text(remark)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .textSelection(.enabled)
                .modifier(WalletSurface(padding: 13))

                Button(action: onViewDetails) {
                    HStack {
                        Label("查看完整信息", systemImage: "info.circle")
                        Spacer()
                        Image(systemName: "chevron.right").font(.system(size: 10, weight: .semibold))
                    }
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(palette.accent)
                    .padding(.horizontal, 13)
                    .padding(.vertical, 9)
                    .background(palette.surface.opacity(0.7), in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.edge, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
            .padding(18)
            .walletTracklessScroll()
        }
        .scrollContentBackground(.hidden)
        .onChange(of: card.id) { _, _ in copied = false }
        .onChange(of: card.cardNumber) { _, _ in copied = false }
        .task(id: copied) {
            guard copied else { return }
            try? await Task.sleep(for: .seconds(2))
            guard !Task.isCancelled else { return }
            copied = false
        }
    }
}
