import SwiftUI

struct CardEditRequest: Identifiable {
    let id = UUID()
    let mode: String
    let card: SharedCard?
    let cardCategory: String
    
    init(mode: String, card: SharedCard?, cardCategory: String = "credit") {
        self.mode = mode
        self.card = card
        self.cardCategory = cardCategory == "debit" ? "debit" : "credit"
    }
}

struct BatchUpdateRequest {
    var status: String?
    var annualFee: Double?
    var nextAnnualFeeDate: Double?
    var valid: String?
    var cardCategory: String?
}


struct ContentView: View {
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var walletAnimation
    @State private var cards: [SharedCard] = []
    @State private var hasLoadedCards = false
    @State private var loadingFailed = false
    @StateObject private var syncCoordinator = SyncCoordinator.shared
    @State private var selection: NavigationSection? = .allCards
    @State private var searchText = ""
    
    // 分组和排序状态管理
    @AppStorage("wallet_card_group") private var groupBy: GroupOption = .none
    @AppStorage("wallet_card_sort") private var sortBy: SortOption = .limitDesc
    @State private var cardCategoryFilter: CardCategoryFilter = .all
    @State private var selectedBank = ""
    @State private var searchFocusRequest = 0
    @State private var settingsSection: WalletSettingsSection = .appearance
    @State private var selectedCardID: String?
    @State private var usageDate = Date()
    
    // 编辑弹窗请求，创建弹窗时一并携带模式和目标卡片
    @State private var cardEditRequest: CardEditRequest?
    @State private var detailCard: SharedCard?
    @State private var hasCheckedAnnualFeeStatus = false
    
    // 💡 优雅的毛玻璃弹窗队列与当前状态
    @State private var alertQueue: [AppAlertType] = []
    @State private var activeAppAlert: AppAlertType? = nil
    @State private var notificationRefreshTask: Task<Void, Never>?
    @State private var localLoadTask: Task<Void, Never>?
    @State private var pendingEditTask: Task<Void, Never>?
    
    // 监听自动锁定状态
    @State private var lockManager = AutoLockManager.shared
    @EnvironmentObject private var appUpdater: AppUpdater
    
    
    
    
    var body: some View {
        ZStack {
            if lockManager.isLocked {
                // 💡 超时防窥锁屏罩层
                LockScreenView()
                    .transition(.opacity)
            } else if loadingFailed {
                ContentUnavailableView {
                    Label("暂时无法打开卡包", systemImage: "lock.doc")
                } description: {
                    Text("未能读取本机卡片。请检查系统授权后重试；已有卡片没有被更改。")
                } actions: {
                    Button("重新读取", action: loadCards).buttonStyle(.borderedProminent)
                }
            } else if !hasLoadedCards {
                ProgressView("正在打开卡包…").frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                // 主导航页面
                NavigationSplitView {
                    SidebarView(selection: $selection, selectedBank: $selectedBank, cards: cards, hasPassword: lockManager.hasPassword, onLock: { lockManager.lock() })
                } detail: {
                    Group {
                        switch selection {
                        case .allCards:
                            AllCardsView(
                                cards: cards,
                                searchText: $searchText,
                                selectedCardID: $selectedCardID,
                                selectedBank: $selectedBank,
                                searchFocusRequest: searchFocusRequest,
                                cardCategoryFilter: $cardCategoryFilter,
                                groupBy: $groupBy,
                                sortBy: $sortBy,
                                cardEditRequest: $cardEditRequest,
                                detailCard: $detailCard,
                                onOpenReminders: { selection = .annualFeeAlert },
                                onDelete: { card in deleteCard(card) },
                                onUpdateStatus: { card, newStatus in updateCardStatus(card, status: newStatus) },
                                onToggleFavorite: { card in toggleFavorite(card) },
                                onBatchUpdate: { ids, request in
                                    applyBatchUpdate(cardIDs: ids, request: request)
                                },
                                onBatchDelete: { ids in
                                    deleteCards(cardIDs: ids)
                                }
                            )
                        case .annualFeeAlert:
                            CardReminderView(
                                cards: cards,
                                onShowCard: { detailCard = $0 },
                                onEditCard: { cardEditRequest = CardEditRequest(mode: "edit", card: $0) },
                                onConfirmAnnualFees: { ids in
                                    syncCoordinator.enqueueEdit { current in
                                        current.map { ids.contains($0.id) ? CardEditing.settingAnnualStatus("1", for: $0) : $0 }
                                    }
                                }
                            )
                        case .statistics:
                            StatisticsView(cards: cards, onShowCard: { detailCard = $0 })
                        case .bestUsage:
                            MacBestUsageView(cards: cards, onShowCard: { detailCard = $0 }, onEdit: { card in
                                cardEditRequest = CardEditRequest(mode: "edit", card: card)
                            }, date: $usageDate)
                        case .sync:
                            SyncDetailView(onBack: { settingsSection = .sync; selection = .settings })
                        case .cardCheck:
                            dataQualityIssuesDetailView
                        case .settings:
                            SettingsView(selectedSection: $settingsSection)
                        case .none:
                            VStack {
                                Image(systemName: "creditcard")
                                    .font(.system(size: 64))
                                    .foregroundColor(.gray.opacity(0.3))
                                Text("请从左侧菜单选择一个视图以开始使用")
                                    .foregroundColor(.secondary)
                            }
                        }
                    }
                    .frame(minWidth: 720, minHeight: 580)
                    .background(WalletBackground(palette: palette))
                }
                .navigationSplitViewStyle(.balanced)
                .disabled(activeAppAlert != nil)
                .accessibilityHidden(activeAppAlert != nil)
                .transition(.opacity)
            }
            
            // 💡 自定义毛玻璃弹窗 Overlay
            if let activeAlert = activeAppAlert, !lockManager.isLocked {
                Color.black.opacity(0.3)
                    .transition(.opacity)
                    .ignoresSafeArea()
                    .onTapGesture {} // 拦截点击穿透
                
                CustomAlertOverlay(
                    activeAlert: activeAlert,
                    onDismiss: { dismissActiveAlert() },
                    onAction: { alert in handleAlertAction(alert) },
                    onDisableStartupReminder: { alert in disableShownReminders(for: alert) }
                )
                .transition(.asymmetric(
                    insertion: .scale(scale: 0.95).combined(with: .opacity),
                    removal: .opacity
                ))
                .zIndex(999)
            }
        }
        .animation(lockManager.isLocked ? nil : walletAnimation, value: lockManager.isLocked)
        .transaction { if lockManager.isLocked { $0.disablesAnimations = true } }
        .onAppear { openUnlockedSession() }
        .onDisappear { clearPrivateViewState() }
        .onChange(of: lockManager.isLocked) { _, isLocked in
            if !isLocked {
                openUnlockedSession()
            } else {
                clearPrivateViewState()
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletNewCard)) { _ in
            guard !lockManager.isLocked, hasLoadedCards, activeAppAlert == nil, cardEditRequest == nil, detailCard == nil else { return }
            cardEditRequest = CardEditRequest(mode: "add", card: nil)
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletFindCard)) { _ in
            guard !lockManager.isLocked, hasLoadedCards, activeAppAlert == nil, cardEditRequest == nil, detailCard == nil else { return }
            selection = .allCards
            searchFocusRequest += 1
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletEditCard)) { _ in
            guard !lockManager.isLocked, hasLoadedCards, activeAppAlert == nil, cardEditRequest == nil else { return }
            guard detailCard != nil || selection == .allCards else { return }
            let id = detailCard?.id ?? selectedCardID
            guard let card = cards.first(where: { $0.id == id }) else { return }
            if detailCard != nil {
                detailCard = nil
                scheduleCardEdit(id: card.id)
            } else { cardEditRequest = CardEditRequest(mode: "edit", card: card) }
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletSettings)) { _ in
            guard !lockManager.isLocked, hasLoadedCards, activeAppAlert == nil, cardEditRequest == nil, detailCard == nil else { return }
            selection = .settings
        }
        .onReceive(NotificationCenter.default.publisher(for: .walletReminderPreferencesDidChange)) { _ in
            guard !lockManager.isLocked, hasLoadedCards else { return }
            refreshSystemNotifications()
        }
        // 请求存在后才创建完整表单，避免首次呈现产生空内容窗口
        .sheet(item: $cardEditRequest) { request in
            let generation = syncCoordinator.currentSessionGeneration
            CardEditView(
                mode: request.mode,
                cardToEdit: request.card,
                initialCardCategory: request.card?.cardCategory ?? request.cardCategory,
                existingCards: cards,
                onSubmit: { submittedCard in
                    guard syncCoordinator.isCurrentSession(generation), hasLoadedCards else { throw CancellationError() }
                    _ = try await syncCoordinator.mutateCards { latest in
                        CardEditing.applySubmission(submittedCard, previous: request.mode == "add" ? nil : request.card, to: latest)
                    }
                    guard syncCoordinator.isCurrentSession(generation) else { throw CancellationError() }
                    if let previous = request.card, !selectedBank.isEmpty, BankNameNormalizer.namesReferToSameBank(selectedBank, previous.bank) {
                        selectedBank = BankNameNormalizer.display(submittedCard.bank)
                    }
                }
            )
        }
        .sheet(item: $detailCard) { card in
            CardDetailView(
                card: card,
                onEdit: {
                    detailCard = nil
                    scheduleCardEdit(id: card.id)
                }
            )
        }
        .sheet(isPresented: $appUpdater.isShowingModal, onDismiss: {
            appUpdater.handleModalDismissed()
        }) {
            WalletUpdateModalSheet()
        }
        .overlay(alignment: .bottom) {
            if hasLoadedCards, !lockManager.isLocked,
               syncCoordinator.pendingStatus.hasPrefix("未能保存") || syncCoordinator.pendingStatus.hasPrefix("卡片已保存，部分") {
                Label {
                    Text(LocalizedStringKey(syncCoordinator.pendingStatus))
                } icon: { Image(systemName: "exclamationmark.triangle") }
                .font(.callout).foregroundStyle(palette.warning).padding(12)
                .background(palette.surface, in: RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(palette.line))
                .padding(16).accessibilityAddTraits(.updatesFrequently)
            }
        }
        .environment(\.walletIsLocked, lockManager.isLocked)
    }
    



    private var dataQualityIssuesDetailView: some View {
        let issues = DateCalculator.analyzeDataQuality(cards: cards)
        
        return VStack(spacing: 0) {
            WalletPageHeader(title: "检查卡片", subtitle: String(localized: "查找重复卡号、缺失信息和日期格式问题。")) {
                Text(issues.isEmpty ? "未发现问题" : "\(issues.count) 项待处理")
                    .font(.caption).foregroundStyle(issues.isEmpty ? palette.success : palette.warning)
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(palette.selection, in: Capsule())
            }
            .padding(24)
            
            if issues.isEmpty {
                VStack(spacing: 16) {
                    Image(systemName: "checkmark.shield.fill")
                        .font(.system(size: 56))
                        .foregroundColor(palette.success.opacity(0.75))
                    Text("检查完成，未发现这些常见问题")
                        .font(.headline)
                    Text("已检查卡号、账单日、还款日、年费及有效期格式。")
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 290, maximum: 420), spacing: 14)], spacing: 14) {
                            ForEach(issues) { issue in
                                let associatedCard = findCard(for: issue.cardName)
                                DataIssueGridItem(
                                    issue: issue,
                                    card: associatedCard,
                                    onAction: {
                                        if let card = associatedCard {
                                            cardEditRequest = CardEditRequest(mode: "edit", card: card)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    .padding(.horizontal, 24)
                    .padding(.bottom, 24)
                    .walletTracklessScroll()
                }
                .scrollContentBackground(.hidden)
            }
        }
    }


    private func findCard(for cardName: String) -> SharedCard? {
        guard !cardName.isEmpty else { return nil }
        return cards.first { card in
            let bank = card.bank.trimmingCharacters(in: .whitespacesAndNewlines)
            let alias = (card.alias ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let name = "\(bank.isEmpty ? "未知银行" : bank) - \(alias.isEmpty ? "未命名卡片" : alias)"
            return name == cardName
        }
    }
    
    private func openUnlockedSession() {
        guard !lockManager.isLocked else { clearPrivateViewState(); return }
        syncCoordinator.setSuspended(isLocked: false)
        syncCoordinator.onCardsChanged = { updatedCards in
            guard !lockManager.isLocked else { clearPrivateViewState(); return }
            cards = updatedCards
            refreshSystemNotifications()
        }
        loadCards()
        runInitialAnnualFeeCheckIfNeeded()
    }

    private func clearPrivateViewState() {
        notificationRefreshTask?.cancel()
        notificationRefreshTask = nil
        pendingEditTask?.cancel()
        pendingEditTask = nil
        localLoadTask?.cancel()
        localLoadTask = nil
        syncCoordinator.onCardsChanged = nil
        cards.removeAll()
        hasLoadedCards = false
        loadingFailed = false
        hasCheckedAnnualFeeStatus = false
        cardEditRequest = nil
        detailCard = nil
        selectedCardID = nil
        selectedBank = ""
        searchText = ""
        activeAppAlert = nil
        alertQueue.removeAll()
    }

    private func scheduleCardEdit(id: String) {
        pendingEditTask?.cancel()
        let generation = syncCoordinator.currentSessionGeneration
        pendingEditTask = Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(150))
            guard !Task.isCancelled, syncCoordinator.isCurrentSession(generation), hasLoadedCards,
                  let card = cards.first(where: { $0.id == id }) else { return }
            cardEditRequest = CardEditRequest(mode: "edit", card: card)
        }
    }

    private func loadCards() {
        guard !lockManager.isLocked, localLoadTask == nil else { return }
        loadingFailed = false
        let generation = syncCoordinator.currentSessionGeneration
        localLoadTask = Task { @MainActor in
            defer {
                if syncCoordinator.currentSessionGeneration == generation { localLoadTask = nil }
            }
            do {
                _ = try await syncCoordinator.bootstrap()
                guard syncCoordinator.isCurrentSession(generation), !Task.isCancelled else { return }
                cards = syncCoordinator.currentCards
                hasLoadedCards = true
                refreshSystemNotifications()
                runInitialAnnualFeeCheckIfNeeded()
            } catch is CancellationError { }
            catch {
                guard !lockManager.isLocked, syncCoordinator.currentSessionGeneration == generation else { return }
                loadingFailed = true
                hasLoadedCards = false
            }
        }
    }

    private func runInitialAnnualFeeCheckIfNeeded() {
        guard hasLoadedCards, !hasCheckedAnnualFeeStatus, !lockManager.isLocked else { return }
        hasCheckedAnnualFeeStatus = true
        let prefs = LocalCardPreferences.reminderPreferences()
        guard prefs.anyEnabled else { return }
        runUnifiedCardRemindersCheck(preferences: prefs)
    }

    private func queueAlert(_ alert: AppAlertType) {
        guard !lockManager.isLocked, hasLoadedCards else { return }
        guard !alertQueue.contains(where: { $0.id == alert.id }) && activeAppAlert?.id != alert.id else {
            return
        }
        alertQueue.append(alert)
        if activeAppAlert == nil {
            withAnimation(.spring(response: 0.35, dampingFraction: 0.75)) {
                activeAppAlert = alertQueue.removeFirst()
            }
        }
    }

    private func dismissActiveAlert() {
        withAnimation(.easeInOut(duration: 0.2)) {
            activeAppAlert = nil
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
            if !alertQueue.isEmpty {
                withAnimation(.spring(response: 0.35, dampingFraction: 0.75)) {
                    activeAppAlert = alertQueue.removeFirst()
                }
            }
        }
    }

    private func handleAlertAction(_ alert: AppAlertType) {
        switch alert {
        case .unifiedReminders:
            selection = .annualFeeAlert
            dismissActiveAlert()
        case .deleteCard(let card):
            syncCoordinator.enqueueEdit(deletedCardIDs: [card.id]) { $0.filter { $0.id != card.id } }
            dismissActiveAlert()
        }
    }

    private func disableShownReminders(for alert: AppAlertType) {
        guard case .unifiedReminders(let billing, let annual, let expiry) = alert else { return }
        if !billing.isEmpty { LocalCardPreferences.setBillReminderEnabled(false) }
        if !annual.isEmpty { LocalCardPreferences.setAnnualFeeReminderEnabled(false) }
        if !expiry.isEmpty { LocalCardPreferences.setExpiryReminderEnabled(false) }
        NotificationCenter.default.post(name: .walletReminderPreferencesDidChange, object: nil)
    }

    private func runUnifiedCardRemindersCheck(preferences: ReminderPreferences) {
        let billingReminders = preferences.bill
            ? DateCalculator.billingCycleReminderItems(for: cards)
            : []

        let annualFeeReminders = preferences.annual
            ? cards.compactMap { card -> (card: SharedCard, detection: DateCalculator.AnnualFeeDetectionResult)? in
                guard let detection = DateCalculator.annualFeeDetection(for: card) else { return nil }
                return (card, detection)
            }.sorted { lhs, rhs in
                let lhsDays = DateCalculator.annualFeeRemainingDays(lhs.card.nextAnnualFeeCollectionTime) ?? Int.max
                let rhsDays = DateCalculator.annualFeeRemainingDays(rhs.card.nextAnnualFeeCollectionTime) ?? Int.max
                if lhsDays != rhsDays { return lhsDays < rhsDays }
                return lhs.card.bank < rhs.card.bank
            }
            : []

        let expiryReminders = preferences.expiry
            ? cards.compactMap { card -> (card: SharedCard, status: DateCalculator.CardExpiryStatus)? in
                guard let status = cardExpiryReminderStatus(for: card) else { return nil }
                return (card, status)
            }.sorted { lhs, rhs in
                let lhsPriority = lhs.status == .expired ? 0 : 1
                let rhsPriority = rhs.status == .expired ? 0 : 1
                if lhsPriority != rhsPriority { return lhsPriority < rhsPriority }
                return lhs.card.bank < rhs.card.bank
            }
            : []
        
        if !billingReminders.isEmpty || !annualFeeReminders.isEmpty || !expiryReminders.isEmpty {
            queueAlert(.unifiedReminders(
                billingReminders: billingReminders,
                annualFeeReminders: annualFeeReminders,
                expiryReminders: expiryReminders
            ))
        }
    }

    private func refreshSystemNotifications() {
        notificationRefreshTask?.cancel()
        let generation = syncCoordinator.currentSessionGeneration
        notificationRefreshTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 400_000_000)
            guard !Task.isCancelled, syncCoordinator.isCurrentSession(generation), hasLoadedCards else { return }
            CardSystemNotificationCenter.shared.refresh(cards: cards, locked: false)
        }
    }

    private func cardExpiryReminderStatus(for card: SharedCard) -> DateCalculator.CardExpiryStatus? {
        guard let status = DateCalculator.cardExpiryStatus(valid: card.valid),
              status == .expired || status == .soonExpiring else {
            return nil
        }
        return status
    }
    
    private func deleteCard(_ card: SharedCard) {
        queueAlert(.deleteCard(card: card))
    }

    
    private func updateCardStatus(_ card: SharedCard, status: String) {
        guard card.cardCategory != "debit" else { return }
        syncCoordinator.enqueueEdit { current in
            current.map { $0.id == card.id ? CardEditing.settingAnnualStatus(status, for: $0) : $0 }
        }
    }

    private func toggleFavorite(_ card: SharedCard) {
        let now = DateCalculator.timestamp(from: Date())
        syncCoordinator.enqueueEdit { current in
            current.map { item in
                guard item.id == card.id else { return item }
                var updated = item
                updated.isFavorite.toggle()
                updated.lastModifyTime = now
                return updated
            }
        }
        if var showing = detailCard, showing.id == card.id {
            showing.isFavorite.toggle()
            showing.lastModifyTime = now
            detailCard = showing
        }
    }

    private func applyBatchUpdate(cardIDs: Set<String>, request: BatchUpdateRequest) {
        guard !cardIDs.isEmpty else { return }
        syncCoordinator.enqueueEdit { current in
        var cards = current
        for index in cards.indices where cardIDs.contains(cards[index].id) {
            if let category = request.cardCategory {
                cards[index].cardCategory = category == "debit" ? "debit" : "credit"
            }
            if cards[index].cardCategory != "debit" {
                if let status = request.status {
                    cards[index] = WalletCardRules.settingAnnualStatus(status, for: cards[index])
                }
                if let annualFee = request.annualFee {
                    cards[index].annualFee = annualFee
                }
                if let nextDate = request.nextAnnualFeeDate, request.status != "3" {
                    cards[index].nextAnnualFeeCollectionTime = nextDate
                }
            }
            if let valid = request.valid {
                cards[index].valid = valid
            }
            cards[index].lastModifyTime = DateCalculator.timestamp(from: Date())
        }
        return cards
        }
    }

    private func deleteCards(cardIDs: Set<String>) {
        guard !cardIDs.isEmpty else { return }
        syncCoordinator.enqueueEdit(deletedCardIDs: cardIDs) { $0.filter { !cardIDs.contains($0.id) } }
    }
}



fileprivate enum AppAlertType: Identifiable, Equatable {
    var id: String {
        switch self {
        case .unifiedReminders: return "unifiedReminders"
        case .deleteCard(let card): return "deleteCard-\(card.id)"
        }
    }
    
    case unifiedReminders(
        billingReminders: [(card: SharedCard, reminder: DateCalculator.BillingCycleReminderResult)],
        annualFeeReminders: [(card: SharedCard, detection: DateCalculator.AnnualFeeDetectionResult)],
        expiryReminders: [(card: SharedCard, status: DateCalculator.CardExpiryStatus)]
    )
    case deleteCard(card: SharedCard)
    
    static func == (lhs: AppAlertType, rhs: AppAlertType) -> Bool {
        return lhs.id == rhs.id
    }
}

fileprivate struct CustomAlertOverlay: View {
    let activeAlert: AppAlertType
    let onDismiss: () -> Void
    let onAction: (AppAlertType) -> Void
    let onDisableStartupReminder: (AppAlertType) -> Void
    @Environment(\.walletPalette) private var palette
    @State private var dontShowAgain = false

    private struct PopupReminderRow: Identifiable {
        let id: String
        let card: SharedCard
        let detail: String
        let tag: String
        let tagColor: Color
        let secondaryTag: String?
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            HStack(spacing: 13) {
                Image(systemName: isDeletion ? "trash" : "calendar.badge.clock")
                    .font(.system(size: 23)).foregroundStyle(isDeletion ? Color.red : palette.accent)
                    .frame(width: 46, height: 46)
                    .background(palette.surface, in: RoundedRectangle(cornerRadius: 13))
                Text(isDeletion ? "删除这张卡片？" : "有需要留意的卡片")
                    .font(.system(size: 19, weight: .semibold))
            }
            switch activeAlert {
            case .deleteCard(let card):
                Text("\(card.bank) · 尾号 \(String(card.cardNumber.suffix(4)))").font(.headline)
                Text("卡片和关联提醒将被删除。同步后，其他设备也会删除这张卡片；此操作无法撤销。")
                    .font(.subheadline).foregroundStyle(.secondary)
            case .unifiedReminders(let billing, let annual, let expiry):
                Text("根据已填写的信息，以下事项需要关注。")
                    .font(.subheadline).foregroundStyle(.secondary)
                ViewThatFits(in: .vertical) {
                    reminderSections(billing: billing, annual: annual, expiry: expiry)
                        .fixedSize(horizontal: false, vertical: true)
                    ScrollView {
                        reminderSections(billing: billing, annual: annual, expiry: expiry)
                            .padding(.trailing, 4)
                            .walletTracklessScroll()
                    }
                    .scrollContentBackground(.hidden)
                    .frame(height: 340)
                }
                .frame(maxHeight: 340)
            }
            HStack(spacing: 12) {
                if !isDeletion {
                    Toggle("以后不再弹出", isOn: $dontShowAgain)
                        .toggleStyle(.checkbox)
                        .font(.system(size: 12.5))
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button(isDeletion ? "取消" : "稍后查看") {
                    if !isDeletion && dontShowAgain { onDisableStartupReminder(activeAlert) }
                    onDismiss()
                }.keyboardShortcut(.cancelAction)
                if isDeletion {
                    Button("删除卡片", role: .destructive) { onAction(activeAlert) }
                } else {
                    Button("查看提醒") {
                        if dontShowAgain { onDisableStartupReminder(activeAlert) }
                        onAction(activeAlert)
                    }.buttonStyle(.borderedProminent).keyboardShortcut(.defaultAction)
                }
            }
        }
        .onChange(of: activeAlert.id) { _, _ in dontShowAgain = false }
        .padding(25)
        .frame(width: isDeletion ? 440 : 520)
        .modifier(WalletGlass())
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(palette.edge, lineWidth: 1))
        .accessibilityElement(children: .contain)
    }

    private var isDeletion: Bool { if case .deleteCard = activeAlert { return true }; return false }

    @ViewBuilder
    private func reminderSections(
        billing: [(card: SharedCard, reminder: DateCalculator.BillingCycleReminderResult)],
        annual: [(card: SharedCard, detection: DateCalculator.AnnualFeeDetectionResult)],
        expiry: [(card: SharedCard, status: DateCalculator.CardExpiryStatus)]
    ) -> some View {
        let repaymentItems = billing.filter { $0.reminder.kind == .repayment }.map { item in
            PopupReminderRow(
                id: "repayment-\(item.card.id)",
                card: item.card,
                detail: String(localized: "还款日 \(item.reminder.date.formatted(date: .numeric, time: .omitted))，请核对本期账单。"),
                tag: item.reminder.days == 0 ? String(localized: "今天") : String(localized: "还有 \(item.reminder.days) 天"),
                tagColor: item.reminder.days == 0 ? .red : palette.accent,
                secondaryTag: nil
            )
        }
        let billItems = billing.filter { $0.reminder.kind == .bill }.map { item in
            PopupReminderRow(
                id: "bill-\(item.card.id)",
                card: item.card,
                detail: String(localized: "账单日 \(item.reminder.date.formatted(date: .numeric, time: .omitted))，请留意出账。"),
                tag: item.reminder.days == 0 ? String(localized: "今天") : String(localized: "还有 \(item.reminder.days) 天"),
                tagColor: palette.accent,
                secondaryTag: nil
            )
        }
        let annualItems = annual.map { item -> PopupReminderRow in
            let tag: String
            let color: Color
            switch item.detection.kind {
            case .overdue:
                tag = item.detection.days == 0 ? String(localized: "今天") : String(localized: "已超过 \(item.detection.days) 天")
                color = .red
            case .unqualified, .warning:
                tag = String(localized: "还有 \(item.detection.days) 天")
                color = palette.warning
            }
            return PopupReminderRow(
                id: "annual-\(item.card.id)",
                card: item.card,
                detail: String(localized: "年费日期 \(WalletFormat.date(item.card.nextAnnualFeeCollectionTime)) · \(WalletFormat.amount(item.card.annualFee, currency: item.card.type))"),
                tag: tag,
                tagColor: color,
                secondaryTag: item.detection.kind == .unqualified ? String(localized: "未达标") : nil
            )
        }
        let expiryItems = expiry.map { item in
            PopupReminderRow(
                id: "expiry-\(item.card.id)",
                card: item.card,
                detail: String(localized: "有效期 \(item.card.valid ?? "—")，请留意银行换卡安排。"),
                tag: item.status == .expired ? String(localized: "已到期") : String(localized: "即将到期"),
                tagColor: item.status == .expired ? .red : palette.warning,
                secondaryTag: nil
            )
        }

        VStack(alignment: .leading, spacing: 12) {
            if !repaymentItems.isEmpty {
                reminderSection(title: "还款日提醒", icon: "calendar.badge.clock", accent: palette.accent, rows: repaymentItems)
            }
            if !billItems.isEmpty {
                reminderSection(title: "账单日提醒", icon: "doc.text", accent: palette.accent, rows: billItems)
            }
            if !annualItems.isEmpty {
                reminderSection(title: "年费管理", icon: "calendar.badge.exclamationmark", accent: palette.warning, rows: annualItems)
            }
            if !expiryItems.isEmpty {
                reminderSection(title: "卡片有效期", icon: "creditcard.trianglebadge.exclamationmark", accent: palette.warning, rows: expiryItems)
            }
        }
    }

    private func reminderSection(
        title: LocalizedStringKey,
        icon: String,
        accent: Color,
        rows: [PopupReminderRow]
    ) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 7) {
                Image(systemName: icon)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(accent)
                    .accessibilityHidden(true)
                Text(title)
                    .font(.system(size: 13, weight: .semibold))
                Spacer()
                Text("\(rows.count) 项")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
                    .padding(.horizontal, 7)
                    .padding(.vertical, 2)
                    .background(palette.selection, in: Capsule())
            }
            VStack(spacing: 8) {
                ForEach(rows) { row in
                    reminderCardRow(row)
                }
            }
        }
        .modifier(WalletSurface(padding: 14))
    }

    private func reminderCardRow(_ row: PopupReminderRow) -> some View {
        let tail = String(row.card.cardNumber.suffix(4))
        let alias = row.card.alias?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return HStack(spacing: 10) {
            WalletBankLogo(bank: row.card.bank, country: row.card.country, width: 26, height: 26)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Group {
                        if tail.isEmpty {
                            Text(row.card.bank)
                        } else {
                            Text("\(row.card.bank) · 尾号 \(tail)")
                        }
                    }
                    .font(.system(size: 12.5, weight: .semibold))
                    .lineLimit(1)
                    .layoutPriority(1)
                    if !alias.isEmpty {
                        Text(alias)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                }
                Text(row.detail)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer(minLength: 8)
            HStack(spacing: 5) {
                if let secondaryTag = row.secondaryTag {
                    Text(secondaryTag)
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundStyle(Color.red)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2.5)
                        .background(Color.red.opacity(0.11), in: Capsule())
                        .fixedSize()
                }
                Text(row.tag)
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundStyle(row.tagColor)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 2.5)
                    .background(row.tagColor.opacity(0.11), in: Capsule())
                    .fixedSize()
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 9))
        .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
    }
}


// MARK: - 异常数据网格卡片
fileprivate struct DataIssueGridItem: View {
    @Environment(\.walletPalette) private var palette
    let issue: DateCalculator.DataQualityIssue
    let card: SharedCard?
    let onAction: () -> Void
    
    @State private var isHovered = false
    
    private var severityColor: Color {
        switch issue.severity {
        case "严重":
            return Color.red
        case "警告":
            return palette.warning
        default:
            return palette.accent
        }
    }
    
    private var severityIcon: String {
        switch issue.severity {
        case "严重":
            return "xmark.octagon.fill"
        case "警告":
            return "exclamationmark.triangle.fill"
        default:
            return "info.circle.fill"
        }
    }
    
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                HStack(spacing: 6) {
                    Image(systemName: severityIcon)
                        .font(.system(size: 11, weight: .bold))
                    Text(issue.severity)
                        .font(.system(size: 11, weight: .bold))
                }
                .foregroundColor(severityColor)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(severityColor.opacity(0.12))
                .cornerRadius(6)
                
                Spacer()
                
                if let card = card {
                    Text(card.cardCategory == "debit" ? "储蓄卡" : "信用卡")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(.secondary)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Color.primary.opacity(0.04))
                        .cornerRadius(4)
                }
            }
            
            VStack(alignment: .leading, spacing: 6) {
                Text(issue.title)
                    .font(.system(size: 13.5, weight: .semibold))
                    .foregroundColor(.primary)

                if let card = card {
                    HStack(spacing: 7) {
                        WalletBankLogo(bank: card.bank, country: card.country, width: 18, height: 18).accessibilityHidden(true)
                        Text("\(card.bank) · \(card.alias?.isEmpty == false ? card.alias! : String(localized: "未命名卡片"))")
                            .font(.system(size: 11.5, weight: .medium))
                            .foregroundColor(.primary.opacity(0.85))
                            .lineLimit(1)
                    }
                } else if !issue.cardName.isEmpty {
                    Text(issue.cardName)
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundColor(.primary.opacity(0.85))
                        .lineLimit(1)
                }
            }

            Text(issue.detail)
                .font(.system(size: 12))
                .foregroundColor(.secondary)
                .lineLimit(3)
                .fixedSize(horizontal: false, vertical: true)

            if card != nil {
                Spacer(minLength: 0)
                palette.line.frame(height: 1)
                HStack {
                    if let card = card {
                        Text("尾号 \(card.cardNumber.suffix(4))")
                            .font(.system(size: 11, design: .monospaced))
                            .foregroundColor(.secondary)
                    }

                    Spacer()

                    Button(action: onAction) {
                        HStack(spacing: 4) {
                            Text("去处理")
                            Image(systemName: "pencil")
                        }
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundColor(severityColor)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 4)
                        .background(severityColor.opacity(0.11), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(15)
        .background(palette.surface.opacity(isHovered ? 0.92 : 0.72), in: RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(isHovered ? severityColor.opacity(0.42) : palette.edge, lineWidth: 1)
        )
        .onHover { hover in
            withAnimation(.easeInOut(duration: 0.15)) {
                isHovered = hover
            }
        }
    }
}

// MARK: - 批量编辑

struct MacBatchEditView: View {
    let selectedCount: Int
    let onApply: (BatchUpdateRequest) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var updateStatus = false
    @State private var status = "1"
    @State private var updateAnnualFee = false
    @State private var annualFee = 0.0
    @State private var updateAnnualDate = false
    @State private var annualDate = Date()
    @State private var updateValid = false
    @State private var validDate = Date()
    @State private var updateCategory = false
    @State private var category = "credit"

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("批量修改 \(selectedCount) 张卡片")
                .font(.title2)
                .bold()
            Text("仅勾选的字段会被更新，未勾选字段保持原值。")
                .font(.caption)
                .foregroundColor(.secondary)

            Form {
                Toggle("更新卡类别", isOn: $updateCategory)
                if updateCategory {
                    WalletChoiceBar(title: "卡类别", selection: $category, choices: [
                        WalletChoice(value: "credit", title: "信用卡"), WalletChoice(value: "debit", title: "储蓄卡")
                    ], showsTitle: true)
                }

                Toggle("更新年费状态", isOn: $updateStatus)
                if updateStatus {
                    Picker("年费状态", selection: $status) {
                        Text("已达标").tag("1")
                        Text("未达标").tag("2")
                        Text("终免年费").tag("3")
                    }
                }

                Toggle("更新年费金额", isOn: $updateAnnualFee)
                if updateAnnualFee {
                    TextField("年费金额", value: $annualFee, format: .number)
                }

                Toggle("更新下次年费日期", isOn: $updateAnnualDate)
                    .disabled(updateStatus && status == "3")
                if updateAnnualDate && !(updateStatus && status == "3") {
                    DatePicker("下次年费日期", selection: $annualDate, displayedComponents: .date)
                }

                Toggle("更新有效期", isOn: $updateValid)
                if updateValid {
                    DatePicker("有效期月份", selection: $validDate, displayedComponents: .date)
                }
            }
            .formStyle(.grouped)

            HStack {
                Spacer()
                Button("取消") { dismiss() }
                Button("应用修改") {
                    onApply(
                        BatchUpdateRequest(
                            status: updateStatus ? status : nil,
                            annualFee: updateAnnualFee ? annualFee : nil,
                            nextAnnualFeeDate: updateAnnualDate && !(updateStatus && status == "3") ? DateCalculator.timestamp(from: annualDate) : nil,
                            valid: updateValid ? validText : nil,
                            cardCategory: updateCategory ? category : nil
                        )
                    )
                    dismiss()
                }
                .buttonStyle(.borderedProminent)
                .disabled(!hasChanges)
            }
        }
        .padding(24)
        .frame(width: 520, height: 620)
    }

    private var hasChanges: Bool {
        updateStatus || updateAnnualFee || updateAnnualDate || updateValid || updateCategory
    }

    private var validText: String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "MM/yy"
        return formatter.string(from: validDate)
    }
}
