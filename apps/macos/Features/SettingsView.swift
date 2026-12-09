import SwiftUI

enum WalletSettingsSection: String, CaseIterable, Identifiable {
    case appearance = "外观"
    case security = "安全"
    case sync = "同步"
    case data = "数据与帮助"
    case updates = "软件更新"
    var id: String { rawValue }
    var icon: String {
        switch self {
        case .appearance: return "paintpalette"
        case .security: return "lock.shield"
        case .sync: return "arrow.triangle.2.circlepath"
        case .data: return "tray"
        case .updates: return "arrow.down.circle"
        }
    }
}

struct SettingsView: View {
    @Binding var selectedSection: WalletSettingsSection
    @EnvironmentObject private var appearance: WalletAppearance
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var walletAnimation
    @State private var showingDisableLockConfirmation = false
    private var lockManager: AutoLockManager { AutoLockManager.shared }
    
    
    // 密码锁设置
    @State private var lockPassword = ""
    @State private var isLockEnabled = false
    @State private var autoLockTimeoutSeconds = AutoLockManager.shared.autoLockTimeout
    @State private var passwordStatusText = ""
    @State private var showingHelp = false
    @State private var showingStorageManagement = false
    
    // WebDAV 同步配置
    @State private var webdavUrl = ""
    @State private var webdavUsername = ""
    @State private var webdavPassword = ""
    @State private var webdavSyncPassword = ""
    
    // 同步连接状态
    @State private var connectionStatus = ""
    @State private var isTestingConnection = false
    @State private var connectionSuccess = false
    @State private var isEditingConfig = false
    
    // WebDAV 自动同步配置
    @AppStorage("enable_webdav_bridge") private var enableWebDAVBridge = true
    @AppStorage("auto_check_interval") private var autoCheckInterval = 300.0
    
    @ObservedObject private var syncCoordinator = SyncCoordinator.shared
    @ObservedObject private var bridgeService = WebDAVBridgeService.shared
    
    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            WalletPageHeader(title: "设置", subtitle: String(localized: "按你的习惯，打理这个卡包。")) {}
                .padding(.horizontal, 24).padding(.top, 24)
            WalletSettingsTabs(selection: $selectedSection)
                .padding(.horizontal, 24)
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    switch selectedSection {
                    case .appearance: appearanceSettings
                    case .security: securitySettings
                    case .sync: syncSettings
                    case .data: dataSettings
                    case .updates: WalletUpdateSettings()
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 24).padding(.bottom, 24)
                .walletTracklessScroll()
            }
            .scrollContentBackground(.hidden)
        }
        .onAppear(perform: loadSelectedSection)
        .onChange(of: selectedSection) { _, _ in loadSelectedSection() }
        .alert("关闭自动锁定？", isPresented: $showingDisableLockConfirmation) {
            Button("取消", role: .cancel) { isLockEnabled = true }
            Button("关闭", role: .destructive) {
                lockManager.removePassword()
                isLockEnabled = lockManager.hasPassword
                passwordStatusText = isLockEnabled ? String(localized: "未能关闭，请检查密码存储权限。") : String(localized: "自动锁定已关闭。")
            }
        } message: {
            Text("关闭后将移除解锁密码，打开卡包时不再需要验证。卡片数据仍会加密保存。")
        }
        .sheet(isPresented: $showingStorageManagement) {
            MacStorageManagementView().modifier(WalletThemeModifier())
        }
        .sheet(isPresented: $showingHelp) {
            MacHelpView().modifier(WalletThemeModifier())
        }
    }

    private var appearanceSettings: some View { WalletAppearanceSettings() }

    private var securitySettings: some View {
        Group {
            WalletFormSection(title: "锁定与密码", icon: "lock.shield") {
                WalletSettingsToggle(title: "自动锁定", detail: "闲置超时或设备休眠时，自动保护卡片信息。", icon: "lock", isOn: $isLockEnabled)
                    .onChange(of: isLockEnabled) { _, enabled in
                        if !enabled && lockManager.hasPassword { showingDisableLockConfirmation = true }
                    }
                if isLockEnabled {
                    Divider()
                    Picker("自动锁定时间", selection: $autoLockTimeoutSeconds) {
                        Text("1 分钟").tag(60.0)
                        Text("5 分钟").tag(300.0)
                        Text("15 分钟").tag(900.0)
                        Text("30 分钟").tag(1800.0)
                    }
                    .onChange(of: autoLockTimeoutSeconds) { _, value in
                        lockManager.autoLockTimeout = value
                    }
                    Divider()
                    WalletFormField(title: lockManager.hasPassword ? "新密码" : "设置解锁密码") {
                        SecureField(lockManager.hasPassword ? "新密码" : "设置解锁密码", text: $lockPassword, prompt: Text("至少六位"))
                    }.frame(maxWidth: 400)
                    Button(lockManager.hasPassword ? "更新密码" : "保存并开启") {
                        if lockManager.setPassword(lockPassword) {
                            lockPassword = ""
                            passwordStatusText = String(localized: "密码已保存。")
                        } else {
                            passwordStatusText = String(localized: "密码未保存，请检查存储权限后重试。")
                        }
                    }
                    .disabled(lockPassword.count < 6)
                    .buttonStyle(.borderedProminent)
                    if !lockManager.hasPassword { Text("设置密码后，自动锁定才会启用。").font(.caption).foregroundStyle(.secondary) }
                }
                if !passwordStatusText.isEmpty { Text(passwordStatusText).font(.caption).foregroundStyle(.secondary) }
                if lockManager.isTouchIDAvailable { Label("此 Mac 支持 Touch ID 解锁", systemImage: "touchid").foregroundStyle(palette.accent) }
            }
        }
    }

    private var syncSettings: some View {
        Group {
            WalletFormSection(title: "WebDAV 云盘", icon: "externaldrive") {
                if connectionSuccess && !isEditingConfig {
                    HStack(spacing: 12) {
                        Image(systemName: "externaldrive.badge.icloud").font(.title2).foregroundStyle(palette.accent)
                        VStack(alignment: .leading, spacing: 5) {
                            Text("云盘连接已保存").font(.headline)
                            Text(webdavUrl).font(.caption).foregroundStyle(.secondary).lineLimit(1).truncationMode(.middle)
                        }
                        Spacer()
                        Button("修改连接") { isEditingConfig = true }
                    }
                } else {
                    WalletFormField(title: "服务器地址") { TextField("服务器地址", text: $webdavUrl, prompt: Text("https://")) }
                    HStack(alignment: .top, spacing: 18) {
                        WalletFormField(title: "用户名") { TextField("用户名", text: $webdavUsername) }
                        WalletFormField(title: "应用密码") { SecureField("应用密码", text: $webdavPassword) }
                    }
                    WalletFormField(title: "同步密钥") { SecureField("同步密钥", text: $webdavSyncPassword) }
                    Text("各设备需填写相同的同步密钥。请妥善保管，忘记后无法读取云端卡片。")
                        .font(.caption).foregroundStyle(.secondary)
                    HStack {
                        Button("保存并测试连接", action: saveWebDAVConfig)
                            .buttonStyle(.borderedProminent)
                            .disabled(isTestingConnection || webdavUrl.isEmpty || webdavUsername.isEmpty || webdavPassword.isEmpty || webdavSyncPassword.isEmpty)
                        if isTestingConnection { ProgressView().controlSize(.small) }
                        if connectionSuccess {
                            Button("取消修改") { loadSavedConfig(); isEditingConfig = false }
                        }
                    }
                }
                if !connectionStatus.isEmpty { Text(connectionStatus).font(.caption).foregroundStyle(.secondary) }
            }
            WalletFormSection(title: "自动同步", icon: "arrow.triangle.2.circlepath") {
                WalletSettingsToggle(title: "启用云盘同步", detail: "让各设备上的卡片保持一致。", icon: "cloud", isOn: $enableWebDAVBridge)
                    .onChange(of: enableWebDAVBridge) { _, enabled in syncCoordinator.setWebDAVBridgeEnabled(enabled) }
                if enableWebDAVBridge {
                    Picker("自动检查频率", selection: $autoCheckInterval) {
                        Text("每分钟").tag(60.0)
                        Text("每五分钟").tag(300.0)
                        Text("每十五分钟").tag(900.0)
                        Text("每三十分钟").tag(1800.0)
                        Text("每小时").tag(3600.0)
                    }
                    .onChange(of: autoCheckInterval) { _, _ in bridgeService.start() }
                }
                Text("同步进度、历史记录和每次卡片变更，可在左侧“云端同步”中查看。")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
    }

    private var dataSettings: some View {
        Group {
            WalletFormSection(title: "存储与数据", icon: "internaldrive") {
                Button { showingStorageManagement = true } label: { Label("存储管理", systemImage: "internaldrive") }
                Text("查看卡片图片占用与缓存。清理缓存不会删除卡片或云端数据。")
                    .font(.caption).foregroundStyle(.secondary)
            }
            WalletFormSection(title: "帮助", icon: "questionmark.circle") {
                Button { showingHelp = true } label: { Label("使用帮助", systemImage: "questionmark.circle") }
                Text("检查卡片、优惠用卡和卡片统计，可从侧栏直接打开。")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
    }
    
    private func loadSelectedSection() {
        if selectedSection == .sync { loadSavedConfig() }
        if selectedSection == .security {
            isLockEnabled = lockManager.hasPassword
            autoLockTimeoutSeconds = lockManager.autoLockTimeout
        }
    }

    private func loadSavedConfig() {
        KeychainManager.retryFailedReads()
        if let config = WebDAVClient.shared.loadConfig() {
            webdavUrl = config.url
            webdavUsername = config.username
            webdavPassword = KeychainManager.load(key: "webdav_password") ?? ""
            webdavSyncPassword = KeychainManager.load(key: "webdav_sync_password_v4") ?? ""
            
            if !webdavUrl.isEmpty && !webdavUsername.isEmpty && !webdavPassword.isEmpty && !webdavSyncPassword.isEmpty {
                connectionSuccess = true
                connectionStatus = String(localized: "已载入保存的云盘设置。")
                isEditingConfig = false
            }
        }
    }
    
    private func saveWebDAVConfig() {
        let trimmedSyncPassword = webdavSyncPassword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmedSyncPassword.count >= 10 else {
            connectionSuccess = false
            connectionStatus = String(localized: "同步密钥至少需要十位。")
            return
        }

        isTestingConnection = true
        connectionStatus = String(localized: "正在检查云盘连接与读写权限…")
        
        let result = WebDAVClient.shared.saveConfig(url: webdavUrl, username: webdavUsername, password: webdavPassword)
        switch result {
        case .success:
            guard case .success = KeychainManager.save(key: "webdav_sync_password_v4", value: trimmedSyncPassword) else {
                isTestingConnection = false
                connectionSuccess = false
                connectionStatus = String(localized: "同步密钥未能保存，请检查密码存储权限后重试。")
                return
            }
            WebDAVClient.shared.testConnection { res in
                DispatchQueue.main.async {
                    self.isTestingConnection = false
                    switch res {
                    case .success:
                        self.connectionSuccess = true
                        self.connectionStatus = String(localized: "连接成功，云盘可以正常读写。")
                        withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) {
                            self.isEditingConfig = false
                        }
                        
                        syncCoordinator.setWebDAVBridgeEnabled(true)
                    case .failure(let error):
                        self.connectionSuccess = false
                        self.connectionStatus = String(localized: "连接失败，请检查地址、账号、密码和网络后重试。")
                        print("WebDAV connection failed: \(error.localizedDescription)")
                    }
                }
            }
        case .failure(let error):
            isTestingConnection = false
            connectionSuccess = false
            connectionStatus = String(localized: "设置未能保存，请检查密码存储权限。")
            print("WebDAV configuration failed: \(error.localizedDescription)")
        }
    }
}

private struct MacHelpView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation
    @State private var selectedTopic: HelpTopic = .all
    @State private var searchText = ""

    private enum HelpTopic: String, CaseIterable, Identifiable {
        case all = "全部指南"
        case wallet = "卡包管理"
        case usage = "提醒与免息"
        case sync = "云端同步"
        case security = "安全与快捷键"
        var id: String { rawValue }
        var icon: String {
            switch self {
            case .all: return "book.pages"
            case .wallet: return "creditcard"
            case .usage: return "sparkles"
            case .sync: return "icloud"
            case .security: return "lock.shield"
            }
        }
    }

    private struct HelpCardItem: Identifiable {
        let id: String
        let topic: HelpTopic
        let icon: String
        let title: String
        let summary: String
        let bullets: [String]
    }

    private struct ShortcutItem: Identifiable {
        let id: String
        let keys: [String]
        let label: String
    }

    private let items: [HelpCardItem] = [
        HelpCardItem(
            id: "wallet-manage",
            topic: .wallet,
            icon: "creditcard",
            title: "添加与整理卡片",
            summary: "支持信用卡与储蓄卡统一管理，可按银行、卡类或收藏快速筛选。",
            bullets: [
                "点击“我的卡包”右上角“添加卡片”录入信息，左侧可实时预览卡面效果。",
                "顶部工具栏支持按银行、别名、卡号尾号实时搜索，并可切换列表或卡片视图。",
                "底部“批量操作”支持一次性批量修改年费状态、有效期、卡类别或批量删除。"
            ]
        ),
        HelpCardItem(
            id: "wallet-bank",
            topic: .wallet,
            icon: "building.columns",
            title: "共享额度与按银行筛选",
            summary: "左侧边栏自动归类所有发卡银行，方便多卡用户快速切换。",
            bullets: [
                "同国家/地区、同银行、同币种的共享额度卡会自动联动额度并在统计中去重。",
                "点击侧栏“按银行”中的任意银行即可聚焦查看该行名下全部卡片。",
                "在“检查卡片”中可一键发现重复卡号、缺失日期或格式异常的卡片。"
            ]
        ),
        HelpCardItem(
            id: "usage-interest",
            topic: .usage,
            icon: "sparkles",
            title: "优惠用卡与免息期对比",
            summary: "选好计划消费日期，系统自动计算各张信用卡的免息天数与预计还款日。",
            bullets: [
                "支持“今天 / 明天 / 后天 / 本周末”一键切换，也可点开日历指定任意日期。",
                "自动突出显示免息期最长的三张优先推荐卡，并同步展示信用额度便于取舍。",
                "支持按币种筛选和搜索，点击任意推荐卡即可直接查看详情或调整账单日。"
            ]
        ),
        HelpCardItem(
            id: "usage-reminders",
            topic: .usage,
            icon: "calendar.badge.clock",
            title: "卡片提醒与系统通知",
            summary: "集中跟踪账单日、还款日、年费考核与卡片到期换卡时间。",
            bullets: [
                "年费待确认卡片可在提醒页或右侧详情中一键“确认达标”，自动顺延下一年日期。",
                "允许 macOS 系统通知后，重要提醒会提前排程，即使退出应用也能按时送达。"
            ]
        ),
        HelpCardItem(
            id: "sync-webdav",
            topic: .sync,
            icon: "icloud",
            title: "WebDAV 端到端加密同步",
            summary: "使用自有 WebDAV 云盘在 Mac、iOS、Android 与 Web 之间安全同步。",
            bullets: [
                "所有云端备份均通过你设置的“同步密钥”加密，各设备需填写一致的密钥。",
                "点击侧栏底部“云端同步”可随时手动同步、查看进度、历史记录与字段变更明细。",
                "在“设置 → 数据与帮助 → 存储管理”中可按平台查看各端云端占用并清理本机缓存。"
            ]
        ),
        HelpCardItem(
            id: "security-lock",
            topic: .security,
            icon: "lock.shield",
            title: "隐私保护与解锁",
            summary: "本机卡片与凭证全程加密保存，可结合密码与 Touch ID 防窥。",
            bullets: [
                "在“设置 → 安全”开启自动锁定后，闲置五分钟或设备休眠会自动锁定并清理内存明文。",
                "支持 Touch ID 快捷解锁，也可以点击侧栏底部的锁图标随时立即锁定。",
                "请妥善保管同步密钥，切勿向他人泄露完整卡号、CVV 安全码或密钥。"
            ]
        )
    ]

    private let shortcuts: [ShortcutItem] = [
        ShortcutItem(id: "new", keys: ["⌘", "N"], label: "添加新卡片"),
        ShortcutItem(id: "find", keys: ["⌘", "F"], label: "搜索卡片"),
        ShortcutItem(id: "edit", keys: ["⌘", "E"], label: "编辑当前卡片"),
        ShortcutItem(id: "settings", keys: ["⌘", ","], label: "打开设置"),
        ShortcutItem(id: "esc", keys: ["Esc"], label: "关闭当前弹窗")
    ]

    private var filteredItems: [HelpCardItem] {
        let keyword = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        return items.filter { item in
            let matchesTopic = selectedTopic == .all || item.topic == selectedTopic
            guard matchesTopic else { return false }
            guard !keyword.isEmpty else { return true }
            return item.title.localizedCaseInsensitiveContains(keyword)
                || item.summary.localizedCaseInsensitiveContains(keyword)
                || item.bullets.contains { $0.localizedCaseInsensitiveContains(keyword) }
        }
    }

    private var shouldShowShortcuts: Bool {
        let keyword = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard selectedTopic == .all || selectedTopic == .security else { return false }
        if keyword.isEmpty { return true }
        return "快捷键".localizedCaseInsensitiveContains(keyword)
            || shortcuts.contains { $0.label.localizedCaseInsensitiveContains(keyword) }
    }

    var body: some View {
        VStack(spacing: 0) {
            WalletSheetHeader(
                title: "使用帮助",
                subtitle: String(localized: "快速上手卡包管理、免息对比与跨端加密同步。"),
                icon: "questionmark.circle"
            ) {
                HStack(spacing: 10) {
                    HStack(spacing: 6) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                        TextField("搜索帮助内容…", text: $searchText)
                            .textFieldStyle(.plain)
                            .font(.system(size: 12))
                        if !searchText.isEmpty {
                            Button { searchText = "" } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 11))
                                    .foregroundStyle(.secondary)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 9)
                    .frame(width: 185, height: 30)
                    .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.line, lineWidth: 1))

                    Button("完成") { dismiss() }
                        .buttonStyle(.borderedProminent)
                        .keyboardShortcut(.cancelAction)
                }
            }

            HStack(alignment: .top, spacing: 0) {
                // 左侧目录栏
                VStack(alignment: .leading, spacing: 4) {
                    ForEach(HelpTopic.allCases) { topic in
                        let isSelected = selectedTopic == topic
                        Button {
                            withAnimation(animation) { selectedTopic = topic }
                        } label: {
                            HStack(spacing: 9) {
                                Image(systemName: topic.icon)
                                    .font(.system(size: 12.5))
                                    .frame(width: 16)
                                Text(LocalizedStringKey(topic.rawValue))
                                    .font(.system(size: 12.5, weight: isSelected ? .semibold : .regular))
                                Spacer(minLength: 0)
                            }
                            .foregroundStyle(isSelected ? palette.accent : Color.primary.opacity(0.78))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8.5)
                            .background(isSelected ? palette.surface.opacity(0.95) : .clear, in: RoundedRectangle(cornerRadius: 9))
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(isSelected ? palette.accent.opacity(0.32) : .clear, lineWidth: 1))
                            .contentShape(RoundedRectangle(cornerRadius: 9))
                        }
                        .buttonStyle(.plain)
                    }
                    Spacer(minLength: 0)
                    Text("版本 v\(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—")")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 10)
                }
                .padding(14)
                .frame(width: 176)
                .background(palette.surface.opacity(0.32))

                palette.line.frame(width: 1)

                // 右侧阅读内容区
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        if filteredItems.isEmpty && !shouldShowShortcuts {
                            ContentUnavailableView("没有找到相关帮助", systemImage: "magnifyingglass", description: Text("换个关键词试试，或切换到“全部指南”。"))
                                .frame(maxWidth: .infinity, minHeight: 280)
                        } else {
                            ForEach(filteredItems) { item in
                                helpCard(item)
                            }
                            if shouldShowShortcuts {
                                shortcutsCard
                            }
                        }
                    }
                    .padding(20)
                    .walletTracklessScroll()
                }
                .scrollContentBackground(.hidden)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .frame(width: 760, height: 580)
    }

    private func helpCard(_ item: HelpCardItem) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                Image(systemName: item.icon)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(palette.accent)
                    .frame(width: 30, height: 30)
                    .background(palette.selection, in: RoundedRectangle(cornerRadius: 8))
                VStack(alignment: .leading, spacing: 2) {
                    Text(LocalizedStringKey(item.title))
                        .font(.system(size: 14, weight: .semibold))
                    Text(LocalizedStringKey(item.summary))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            palette.line.frame(height: 1)
            VStack(alignment: .leading, spacing: 7) {
                ForEach(item.bullets.indices, id: \.self) { index in
                    HStack(alignment: .top, spacing: 8) {
                        Circle()
                            .fill(palette.accent.opacity(0.65))
                            .frame(width: 5, height: 5)
                            .padding(.top, 6)
                        Text(LocalizedStringKey(item.bullets[index]))
                            .font(.system(size: 12.5))
                            .foregroundStyle(.primary.opacity(0.85))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .modifier(WalletSurface(padding: 16))
    }

    private var shortcutsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                Image(systemName: "keyboard")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(palette.accent)
                    .frame(width: 30, height: 30)
                    .background(palette.selection, in: RoundedRectangle(cornerRadius: 8))
                VStack(alignment: .leading, spacing: 2) {
                    Text("常用键盘快捷键").font(.system(size: 14, weight: .semibold))
                    Text("配合键盘操作，日常管理更高效。").font(.caption).foregroundStyle(.secondary)
                }
            }
            palette.line.frame(height: 1)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 185), spacing: 10)], spacing: 10) {
                ForEach(shortcuts) { item in
                    HStack(spacing: 8) {
                        Text(LocalizedStringKey(item.label))
                            .font(.system(size: 12))
                            .foregroundStyle(.secondary)
                        Spacer(minLength: 4)
                        HStack(spacing: 4) {
                            ForEach(item.keys, id: \.self) { key in
                                Text(key)
                                    .font(.system(size: 11, weight: .semibold, design: .rounded))
                                    .foregroundStyle(palette.accent)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 3)
                                    .background(palette.selection, in: RoundedRectangle(cornerRadius: 5))
                                    .overlay(RoundedRectangle(cornerRadius: 5).stroke(palette.accent.opacity(0.22), lineWidth: 1))
                            }
                        }
                    }
                    .padding(.horizontal, 11)
                    .padding(.vertical, 8)
                    .background(palette.background.opacity(0.5), in: RoundedRectangle(cornerRadius: 9))
                    .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .modifier(WalletSurface(padding: 16))
    }
}

private struct MacStorageManagementView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.walletPalette) private var palette
    @State private var localDataSize: Int64 = 0
    @State private var cacheSize: Int64 = 0
    @State private var cloudPlatformStats: [CloudPlatformStat] = []
    @State private var cloudTotalSize: Int64 = 0
    @State private var cloudFileCount = 0
    @State private var isFetchingCloud = false
    @State private var cloudError: String? = nil
    @State private var isLoading = false
    @State private var cleanupMessage = ""

    private struct CloudPlatformStat: Identifiable {
        let id: String
        let title: LocalizedStringKey
        let icon: String
        let size: Int64
        let count: Int
    }

    var body: some View {
        VStack(spacing: 0) {
            WalletSheetHeader(title: "存储管理", subtitle: String(localized: "查看本机占用、缓存与各端云端资源占用。"), icon: "internaldrive") {
                Button("完成") { dismiss() }
                    .keyboardShortcut(.cancelAction)
            }

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // 顶部三张总览卡
                    HStack(spacing: 12) {
                        storageCard("本机卡片与账本", value: formatBytes(localDataSize), icon: "externaldrive.fill", tint: palette.accent)
                        storageCard("缓存与临时文件", value: formatBytes(cacheSize), icon: "archivebox.fill", tint: palette.warning)
                        storageCard(
                            "云端总占用",
                            value: isFetchingCloud ? String(localized: "读取中…") : (cloudError == nil ? formatBytes(cloudTotalSize) : "—"),
                            icon: "icloud.fill",
                            tint: palette.accent
                        )
                    }

                    // 云端资源占用（对齐 iOS / Android 分端展示）
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Label("云端资源占用", systemImage: "icloud")
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundStyle(palette.accent)
                            Spacer()
                            if cloudFileCount > 0 && !isFetchingCloud && cloudError == nil {
                                Text("共 \(cloudFileCount) 个备份文件")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .monospacedDigit()
                            }
                        }

                        if isFetchingCloud {
                            HStack(spacing: 8) {
                                ProgressView().controlSize(.small)
                                Text("正在获取云端空间占用…")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .frame(maxWidth: .infinity, alignment: .center)
                            .padding(.vertical, 14)
                        } else if let error = cloudError {
                            if error == "未配置云端同步" {
                                VStack(alignment: .leading, spacing: 6) {
                                    Label("云端同步未配置", systemImage: "icloud.slash")
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundStyle(.secondary)
                                    Text("你可以在设置的“同步”中配置 WebDAV 云盘，配置后即可查看各端云端空间占用。")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                .padding(.vertical, 4)
                            } else {
                                VStack(alignment: .leading, spacing: 8) {
                                    HStack {
                                        Label("云端获取失败", systemImage: "exclamationmark.icloud.fill")
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundStyle(palette.warning)
                                        Spacer()
                                        Button("重试") { refresh() }
                                            .controlSize(.small)
                                    }
                                    Text(error)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                .padding(.vertical, 4)
                            }
                        } else if cloudTotalSize == 0 {
                            Text("暂无云端备份文件")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity, alignment: .center)
                                .padding(.vertical, 14)
                        } else {
                            VStack(spacing: 8) {
                                ForEach(cloudPlatformStats) { stat in
                                    HStack(spacing: 10) {
                                        Image(systemName: stat.icon)
                                            .font(.system(size: 13))
                                            .foregroundStyle(palette.accent)
                                            .frame(width: 26, height: 26)
                                            .background(palette.selection, in: RoundedRectangle(cornerRadius: 7))
                                        Text(stat.title)
                                            .font(.system(size: 13, weight: .medium))
                                        Text("\(stat.count) 个文件")
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                            .monospacedDigit()
                                        Spacer()
                                        Text(formatBytes(stat.size))
                                            .font(.system(size: 13, weight: .medium))
                                            .monospacedDigit()
                                            .foregroundStyle(.secondary)
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(palette.background.opacity(0.45), in: RoundedRectangle(cornerRadius: 9))
                                }

                                palette.line.frame(height: 1)
                                    .padding(.vertical, 2)

                                HStack(spacing: 10) {
                                    Image(systemName: "icloud.fill")
                                        .font(.system(size: 13))
                                        .foregroundStyle(palette.accent)
                                        .frame(width: 26, height: 26)
                                    Text("云端总占用")
                                        .font(.system(size: 13, weight: .semibold))
                                    Spacer()
                                    Text(formatBytes(cloudTotalSize))
                                        .font(.system(size: 14, weight: .semibold))
                                        .monospacedDigit()
                                        .foregroundStyle(palette.accent)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                            }
                        }
                    }
                    .modifier(WalletSurface(padding: 16))

                    HStack(spacing: 10) {
                        Button("重新检测") { refresh() }
                            .disabled(isLoading)
                        Button("清理缓存", role: .destructive) { clearCaches() }
                            .disabled(isLoading || cacheSize == 0)
                        if isLoading { ProgressView().controlSize(.small) }
                        Spacer()
                        if !cleanupMessage.isEmpty {
                            Text(cleanupMessage)
                                .font(.caption)
                                .foregroundStyle(palette.success)
                        }
                    }

                    Text("清理缓存不会删除卡片、同步账本、WebDAV 配置或安全密码。")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(22)
                .walletTracklessScroll()
            }
            .scrollContentBackground(.hidden)
        }
        .frame(width: 720, height: 520)
        .onAppear(perform: refresh)
    }

    private func storageCard(_ title: LocalizedStringKey, value: String, icon: String, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(title)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                Image(systemName: icon)
                    .font(.system(size: 14))
                    .foregroundStyle(tint)
            }
            Text(value)
                .font(.system(size: 18, weight: .semibold))
                .monospacedDigit()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .modifier(WalletSurface(padding: 14))
    }

    private func refresh() {
        isLoading = true
        cleanupMessage = ""
        let manager = FileManager.default
        if let appSupport = manager.urls(for: .applicationSupportDirectory, in: .userDomainMask).first {
            localDataSize = directorySize(appSupport.appendingPathComponent("CardWallet", isDirectory: true))
        }
        if let caches = manager.urls(for: .cachesDirectory, in: .userDomainMask).first {
            let ownCache = WalletCacheStorage.directory(in: caches)
            let values = try? ownCache.resourceValues(forKeys: [.isSymbolicLinkKey])
            cacheSize = values?.isSymbolicLink == true ? 0 : directorySize(ownCache)
        }

        guard WebDAVClient.shared.loadConfig() != nil else {
            cloudPlatformStats = []
            cloudTotalSize = 0
            cloudFileCount = 0
            cloudError = "未配置云端同步"
            isFetchingCloud = false
            isLoading = false
            return
        }

        isFetchingCloud = true
        cloudError = nil

        WebDAVClient.shared.getBackupList { result in
            DispatchQueue.main.async {
                switch result {
                case .success(let files):
                    var sizes: [String: Int64] = ["iOS": 0, "Mac": 0, "Web": 0, "Android": 0, "Other": 0]
                    var counts: [String: Int] = ["iOS": 0, "Mac": 0, "Web": 0, "Android": 0, "Other": 0]
                    for file in files {
                        let name = file.filename.lowercased()
                        let key: String
                        if name.contains("[ios]") { key = "iOS" }
                        else if name.contains("[mac]") { key = "Mac" }
                        else if name.contains("[web]") { key = "Web" }
                        else if name.contains("[android]") { key = "Android" }
                        else { key = "Other" }
                        sizes[key, default: 0] += file.size
                        counts[key, default: 0] += 1
                    }

                    let definitions: [(key: String, title: LocalizedStringKey, icon: String)] = [
                        ("iOS", "iOS 端占用", "iphone"),
                        ("Mac", "Mac 端占用", "macbook"),
                        ("Web", "Web 端占用", "safari.fill"),
                        ("Android", "Android 端占用", "phone.fill"),
                        ("Other", "其他备份占用", "ellipsis.rectangle.fill")
                    ]
                    cloudPlatformStats = definitions.compactMap { def in
                        let size = sizes[def.key] ?? 0
                        let count = counts[def.key] ?? 0
                        guard size > 0 || count > 0 else { return nil }
                        return CloudPlatformStat(id: def.key, title: def.title, icon: def.icon, size: size, count: count)
                    }
                    cloudTotalSize = files.reduce(0) { $0 + $1.size }
                    cloudFileCount = files.count
                    cloudError = nil
                case .failure(let error):
                    cloudPlatformStats = []
                    cloudTotalSize = 0
                    cloudFileCount = 0
                    cloudError = error.localizedDescription
                }
                isFetchingCloud = false
                isLoading = false
            }
        }
    }

    private func clearCaches() {
        guard let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first else { return }
        do {
            try WalletCacheStorage.clear(in: caches)
            URLCache.shared.removeAllCachedResponses()
            refresh()
            cleanupMessage = String(localized: "缓存已清理，需要时会重新生成。卡片和图片未被删除。")
        } catch {
            cleanupMessage = String(localized: "部分缓存未能清理，请检查权限后重试。")
        }
    }

    private func directorySize(_ url: URL) -> Int64 {
        let keys: Set<URLResourceKey> = [.isRegularFileKey, .fileSizeKey]
        guard let enumerator = FileManager.default.enumerator(
            at: url,
            includingPropertiesForKeys: Array(keys),
            options: [.skipsHiddenFiles]
        ) else { return 0 }

        var total: Int64 = 0
        for case let fileURL as URL in enumerator {
            guard let values = try? fileURL.resourceValues(forKeys: keys), values.isRegularFile == true else { continue }
            total += Int64(values.fileSize ?? 0)
        }
        return total
    }

    private func formatBytes(_ bytes: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.countStyle = .file
        formatter.allowedUnits = [.useKB, .useMB, .useGB]
        return formatter.string(fromByteCount: bytes)
    }
}
