import SwiftUI
import AppKit
import UniformTypeIdentifiers

public struct CardEditView: View {
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var walletAnimation
    @State private var didLoad = false
    @State private var originalDraft: [String] = []
    @State private var validationMessage = ""
    @State private var imageImportError = ""
    @State private var showingDiscardConfirmation = false
    @State private var isImportingPhotoData = false
    @State private var isRecognizingCard = false
    @State private var ocrNotice = ""
    @State private var imagePickerForOCR = false
    @State private var isSaving = false
    @State private var saveTask: Task<Void, Never>?
    @State private var importTask: Task<Void, Never>?
    @State private var ocrTask: Task<Void, Never>?
    @State private var activeSection: EditorSection = .basic
    @Environment(\.dismiss) var dismiss

    @Environment(\.walletIsLocked) private var isLocked

    public var mode: String // "add" 或 "edit"
    public var cardToEdit: SharedCard?
    public var initialCardCategory: String
    public var existingCards: [SharedCard]

    public var onSubmit: @MainActor (SharedCard) async throws -> Void

    // 表单数据绑定（对齐 SharedCard）
    @State private var country = ""
    @State private var cardCategory = "credit"
    @State private var bank = ""
    @State private var cardNumber = ""
    @State private var alias = ""
    @State private var level = ""
    @State private var type = ""
    @State private var limitText = ""
    @State private var cvv = ""
    @State private var valid = ""
    @State private var annualFeeText = ""
    @State private var isQualified = ""
    @State private var nextAnnualFeeCollectionTime: Date?
    @State private var isUltimateFreeFee = false
    @State private var lastTime: Date?
    @State private var accountBillDate = ""
    @State private var dueDate = ""
    @State private var billingDaySpendingToNextBill = true
    @State private var equity = ""
    @State private var remark = ""
    @State private var isSharedLimit = true
    @State private var cardImages: [CardImageAsset] = []
    @State private var isImportingImages = false

    private enum EditorSection: String, CaseIterable, Identifiable {
        case basic = "基本信息"
        case finance = "额度与账单"
        case extras = "权益与图片"
        var id: String { rawValue }
        var icon: String {
            switch self {
            case .basic: return "creditcard"
            case .finance: return "yensign.circle"
            case .extras: return "text.alignleft"
            }
        }
        var subtitle: LocalizedStringKey {
            switch self {
            case .basic: return "地区、银行、卡号与等级"
            case .finance: return "额度、年费、账单与还款"
            case .extras: return "权益说明、备注与照片"
            }
        }
    }

    enum Field: Hashable {
        case cardNumber, alias, valid, cvv, limit, annualFee, billDate, dueDate, equity, remark
    }
    @FocusState private var focusedField: Field?

    @State private var existingSharedCard: SharedCard? = nil

    // 预置选项参考数据（与四端保持 100% 一致）
    let countries = [
        "中国", "香港特别行政区", "澳门特别行政区", "台湾", "美国", "英国", "新加坡",
        "德国", "日本", "韩国", "澳大利亚", "加拿大", "法国", "意大利", "西班牙",
        "荷兰", "瑞士", "泰国", "马来西亚", "印度尼西亚", "菲律宾", "越南", "印度",
        "巴西", "阿根廷", "墨西哥", "俄罗斯", "南非", "土耳其", "沙特阿拉伯", "阿联酋",
        "以色列", "埃及", "新西兰"
    ]
    let banks = [
        "工商银行", "建设银行", "农业银行", "中国银行", "交通银行", "邮储银行",
        "招商银行", "中信银行", "光大银行", "华夏银行", "民生银行", "平安银行",
        "兴业银行", "浦发银行", "广发银行", "北京银行", "上海银行", "江苏银行",
        "宁波银行", "南京银行", "杭州银行", "成都银行", "重庆银行", "徽商银行",
        "浙商银行", "渤海银行", "上海农商银行", "重庆农商银行", "微众银行", "网商银行",
        "恒丰银行", "天津银行", "厦门银行", "苏州银行", "广州银行", "盛京银行",
        "大连银行", "哈尔滨银行", "吉林银行", "龙江银行", "郑州银行", "中原银行",
        "西安银行", "长安银行", "长沙银行", "青岛银行", "齐鲁银行", "烟台银行",
        "威海商业银行", "日照银行", "潍坊银行", "齐商银行", "临商银行", "济宁银行",
        "东营银行", "泰安银行", "贵阳银行", "贵州银行", "兰州银行", "甘肃银行",
        "宁夏银行", "青海银行", "西藏银行", "温州银行", "台州银行", "泰隆银行",
        "浙江民泰商行", "浙江稠州商业银行", "金华银行", "绍兴银行", "湖州银行", "宁波通商银行",
        "江西银行", "九江银行", "赣州银行", "上饶银行", "福建海峡银行", "泉州银行",
        "厦门国际银行", "汉口银行", "湖北银行", "河北银行", "廊坊银行", "唐山银行",
        "保定银行", "沧州银行", "邯郸银行", "承德银行", "张家口银行", "邢台银行",
        "秦皇岛银行", "晋商银行", "桂林银行", "广西北部湾银行", "柳州银行", "富滇银行",
        "云南红塔银行", "重庆三峡银行", "四川天府银行", "东莞银行", "华润银行", "广东南粤银行",
        "广东华兴银行", "昆仑银行", "鄂尔多斯银行", "锦州银行", "乌鲁木齐商业银行", "泸州银行",
        "洛阳银行", "富邦华一银行", "北京农商银行", "深圳农商银行", "广东农商银行", "天津农商银行",
        "武汉农商银行", "东莞农商银行", "顺德农商银行", "佛山农商银行", "珠海农商银行", "中山农商银行",
        "南海农商银行", "常熟农商银行", "无锡农商银行", "昆山农商银行", "张家港农商银行", "紫金农商银行",
        "杭州联合银行", "武汉众邦银行", "三湘银行", "汇丰银行", "恒生银行", "中银香港",
        "渣打银行", "东亚银行", "花旗银行", "星展银行", "华侨银行", "众安银行",
        "招商永隆银行", "Mox Bank", "大西洋银行", "澳门商业银行", "大丰银行", "澳门国际银行",
        "中国信托银行", "国泰世华银行", "兆丰国际商业银行", "台北富邦银行", "玉山银行", "台新银行",
        "台湾银行", "第一银行", "华南银行", "合作金库银行", "大新银行", "南洋商业银行",
        "汇立银行", "理慧银行", "天星银行", "蚂蚁银行", "永丰银行", "王道银行",
        "台湾土地银行", "台湾中小企业银行", "上海商业银行", "创兴银行", "工银亚洲", "建行亚洲",
        "交银香港", "中信银行（国际）", "富邦银行（香港）", "集友银行", "大众银行（香港）", "富融银行",
        "平安壹账通银行", "中国银行澳门分行", "工银澳门", "广发银行澳门分行", "华人银行", "立桥银行",
        "蚂蚁银行（澳门）", "彰化银行", "上海商业储蓄银行", "联邦银行", "凯基银行", "远东国际商业银行",
        "新光银行", "元大银行", "LINE Bank", "将来银行", "乐天国际银行", "摩根大通银行",
        "美国银行", "富国银行", "U.S. Bank", "Capital One", "PNC Bank", "Truist Bank",
        "美国运通", "Discover Bank", "加拿大皇家银行", "TD Bank", "加拿大丰业银行", "蒙特利尔银行",
        "加拿大帝国商业银行", "加拿大国民银行", "Desjardins", "SoFi", "Charles Schwab", "Fidelity",
        "PayPal", "华美银行", "Ally Bank", "Chime", "Brex", "Robinhood",
        "Cash App", "Venmo", "Payoneer", "Goldman Sachs", "Morgan Stanley", "Citizens Bank",
        "Fifth Third Bank", "KeyBank", "Regions Bank", "Huntington Bank", "M&T Bank", "Synchrony Bank",
        "Navy Federal Credit Union", "USAA", "BMO Bank", "TD Bank US", "Mercury", "Interactive Brokers",
        "Wealthfront", "Airwallex", "Coinbase", "Tangerine Bank", "Simplii Financial", "EQ Bank",
        "Wealthsimple", "巴克莱银行", "Lloyds Bank", "NatWest", "Santander UK", "Nationwide Building Society",
        "Halifax", "Monzo Bank", "Starling Bank", "德意志银行", "德国商业银行", "Sparkasse",
        "ING Germany", "Deutsche Kreditbank", "HypoVereinsbank", "N26 Bank", "法国巴黎银行", "法国农业信贷银行",
        "法国兴业银行", "Groupe BPCE", "Crédit Mutuel", "La Banque Postale", "裕信银行", "联合圣保罗银行",
        "Banco BPM", "Banca Monte dei Paschi di Siena", "桑坦德银行", "西班牙对外银行", "CaixaBank", "Banco Sabadell",
        "Bankinter", "ING Bank", "荷兰合作银行", "荷兰银行", "bunq", "瑞银",
        "Raiffeisen Switzerland", "Zürcher Kantonalbank", "PostFinance", "瑞士宝盛银行", "Revolut", "Wise",
        "Handelsbanken", "Saxo Bank", "KBC Bank", "Fineco Bank", "Klarna", "Credit Suisse",
        "Royal Bank of Scotland", "Bank of Scotland", "Virgin Money", "TSB Bank", "Metro Bank", "First Direct",
        "Chase UK", "Curve", "Tide", "Nordea", "Danske Bank", "Swedbank",
        "SEB", "DNB", "OP Financial Group", "LCL", "CIC", "BoursoBank",
        "Fortuneo", "Qonto", "Postbank", "Comdirect", "Trade Republic", "C24 Bank",
        "Erste Bank", "Belfius", "Openbank", "Millennium bcp", "AIB", "Bank of Ireland",
        "Swissquote", "Neon", "Yuh", "PKO Bank Polski", "mBank", "OTP Bank",
        "三菱日联银行", "三井住友银行", "瑞穗银行", "日本邮政银行", "Resona Bank", "Rakuten Bank",
        "SBI Sumishin Net Bank", "Sony Bank", "KB国民银行", "新韩银行", "韩亚银行", "友利银行",
        "NH NongHyup Bank", "IBK Industrial Bank of Korea", "KakaoBank", "Toss Bank", "澳大利亚联邦银行", "西太平洋银行",
        "澳大利亚国民银行", "澳新银行", "麦格理银行", "Bendigo and Adelaide Bank", "Bank of New Zealand", "Kiwibank",
        "ASB Bank", "TSB New Zealand", "横滨银行", "名古屋银行", "山口银行", "Seven Bank",
        "AEON Bank", "PayPay Bank", "SBI Shinsei Bank", "au Jibun Bank", "SMBC Trust Bank", "Kbank",
        "SC First Bank", "ING Australia", "Up Bank", "Bankwest", "Suncorp Bank", "UBank",
        "大华银行", "马来亚银行", "联昌国际银行", "大众银行", "兴业银行（马来西亚）", "丰隆银行",
        "Alliance Bank Malaysia", "盘谷银行", "开泰银行", "Siam Commercial Bank", "Krungthai Bank", "Krungsri",
        "ttb bank", "Bank Mandiri", "Bank Rakyat Indonesia", "Bank Central Asia", "Bank Negara Indonesia", "Bank Syariah Indonesia",
        "Bank Tabungan Negara", "BDO Unibank", "Bank of the Philippine Islands", "Metrobank", "Land Bank of the Philippines", "Philippine National Bank",
        "UnionBank of the Philippines", "Security Bank", "Vietcombank", "BIDV", "VietinBank", "Agribank",
        "Techcombank", "MB Bank", "VPBank", "Asia Commercial Bank", "State Bank of India", "HDFC Bank",
        "ICICI Bank", "Axis Bank", "Kotak Mahindra Bank", "Punjab National Bank", "Bank of Baroda", "Canara Bank",
        "IndusInd Bank", "YES Bank", "IDFC FIRST Bank", "Federal Bank", "Paytm Payments Bank", "Trust Bank",
        "GXS Bank", "MariBank", "RBL Bank", "Bank of India", "Union Bank of India", "Indian Bank",
        "IDBI Bank", "Bandhan Bank", "AU Small Finance Bank", "Itaú Unibanco", "Banco do Brasil", "Bradesco",
        "Caixa Econômica Federal", "Santander Brasil", "Nubank", "BTG Pactual", "Banco Nación", "Banco Galicia",
        "Santander Argentina", "BBVA Argentina", "Banco Macro", "BBVA México", "Banorte", "Santander México",
        "Banamex", "HSBC México", "Scotiabank México", "Banco Inbursa", "Mercado Pago", "PicPay",
        "Banco Inter", "C6 Bank", "Ualá", "Bancolombia", "Banco de Chile", "BCP",
        "Sberbank", "VTB Bank", "Gazprombank", "Alfa-Bank", "Rosselkhozbank", "T-Bank",
        "Sovcombank", "Standard Bank", "FirstRand Bank", "Absa Bank", "Nedbank", "Capitec Bank",
        "Investec Bank", "Ziraat Bank", "Türkiye İş Bankası", "Garanti BBVA", "Akbank", "Halkbank",
        "VakıfBank", "Yapı Kredi", "Saudi National Bank", "Al Rajhi Bank", "Riyad Bank", "Saudi Awwal Bank",
        "Saudi Investment Bank", "Banque Saudi Fransi", "First Abu Dhabi Bank", "Emirates NBD", "Abu Dhabi Commercial Bank", "Mashreq",
        "Dubai Islamic Bank", "Abu Dhabi Islamic Bank", "RAKBANK", "Bank Hapoalim", "Bank Leumi", "Mizrahi-Tefahot Bank",
        "Israel Discount Bank", "First International Bank of Israel", "National Bank of Egypt", "Banque Misr", "Commercial International Bank", "QNB Alahli",
        "Banque du Caire", "Arab African International Bank", "Qatar National Bank", "Doha Bank", "Bank of Bahrain and Kuwait", "Wio Bank"
    ]
    let currencies = [
        "CNY", "CNH", "USD", "EUR", "GBP", "JPY", "HKD", "MOP", "TWD", "SGD",
        "AUD", "CAD", "CHF", "SEK", "DKK", "NOK", "NZD", "KRW", "THB", "MYR",
        "IDR", "VND", "PHP", "INR"
    ]

    private var visibleSections: [EditorSection] {
        isDebitCard ? [.basic, .extras] : EditorSection.allCases
    }

    private var countryOptions: [String] {
        mergedOptions(countries, existingCards.map(\.country))
    }

    private var bankOptions: [String] {
        mergedOptions(banks, existingCards.map(\.bank))
    }

    private var currencyOptions: [String] {
        mergedOptions(
            currencies,
            existingCards.compactMap { $0.type?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
        )
    }

    private func mergedOptions(_ primary: [String], _ secondary: [String]) -> [String] {
        var seen = Set<String>()
        return (primary + secondary)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { value in
                guard !value.isEmpty else { return false }
                let key = value.lowercased()
                if seen.contains(key) { return false }
                seen.insert(key)
                return true
            }
    }

    private func currencyDisplayLabel(_ code: String) -> String {
        let upper = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !upper.isEmpty else { return "" }
        if upper == "CNH" {
            let isChinese = Locale.current.language.languageCode?.identifier == "zh"
            return isChinese ? "CNH · 人民币离岸" : "CNH · Chinese Yuan Offshore"
        }
        if let localized = Locale.current.localizedString(forCurrencyCode: upper),
           !localized.isEmpty,
           localized.caseInsensitiveCompare(upper) != .orderedSame {
            return "\(upper) · \(localized)"
        }
        return upper
    }

    public init(
        mode: String,
        cardToEdit: SharedCard? = nil,
        initialCardCategory: String = "credit",
        existingCards: [SharedCard],
        onSubmit: @escaping @MainActor (SharedCard) async throws -> Void
    ) {
        self.mode = mode
        self.cardToEdit = cardToEdit
        self.initialCardCategory = initialCardCategory == "debit" ? "debit" : "credit"
        self.existingCards = existingCards
        self.onSubmit = onSubmit
    }

    private var isDebitCard: Bool {
        cardCategory == "debit"
    }

    /// 实时同步左侧卡面预览模型
    private var previewCard: SharedCard {
        let cleanNumber = cardNumber.replacingOccurrences(of: " ", with: "")
        return SharedCard(
            id: cardToEdit?.id ?? "preview",
            cardCategory: cardCategory,
            country: country.isEmpty ? String(localized: "中国") : country,
            bank: bank.isEmpty ? String(localized: "选择发卡银行") : bank,
            cardNumber: cleanNumber.isEmpty ? "0000" : cleanNumber,
            alias: alias,
            level: level,
            type: type.isEmpty ? "CNY" : type.uppercased(),
            limit: parseAmount(limitText),
            valid: valid.isEmpty ? "MM/YY" : valid,
            isQualified: isQualified,
            isSharedLimit: isSharedLimit
        )
    }

    private var missingRequiredItems: [String] {
        var list: [String] = []
        if country.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { list.append(String(localized: "国家/地区")) }
        if bank.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { list.append(String(localized: "发卡银行")) }
        let cleanNumber = cardNumber.replacingOccurrences(of: " ", with: "")
        if cleanNumber.count < 13 || cleanNumber.count > 19 { list.append(String(localized: "银行卡号")) }
        if !isValidExpiry(valid) { list.append(String(localized: "有效期")) }
        return list
    }

    @Environment(\.walletSheetSize) private var sheetSize

    public var body: some View {
        Group {
            if isLocked {
                LockScreenView()
            } else {
                VStack(spacing: 0) {
                    WalletSheetHeader(
                        title: mode == "edit" ? "编辑卡片" : "添加卡片",
                        subtitle: String(localized: "左侧实时预览卡面，按右侧分类快速录入。"),
                        icon: "creditcard"
                    ) {
                        Button(action: requestDismiss) { Image(systemName: "xmark") }
                            .buttonStyle(.plain)
                            .help("关闭")
                            .accessibilityLabel("关闭")
                    }

                    HStack(alignment: .top, spacing: 0) {
                        leftPreviewRail
                        palette.line.frame(width: 1)
                        rightFormArea
                    }
                    .frame(maxHeight: .infinity)

                    editorFooter
                }
                .background(WalletInitialFocusSuppressor())
                .onAppear {
                    if !didLoad {
                        loadInitialData()
                        originalDraft = draftSnapshot
                        didLoad = true
                    }
                }
                .onChange(of: cardCategory) { _, newValue in
                    if newValue == "debit" && activeSection == .finance {
                        activeSection = .basic
                    }
                    checkExistingSharedLimit()
                }
                .fileImporter(isPresented: $isImportingImages, allowedContentTypes: [.image], allowsMultipleSelection: true) { result in
                    if case let .success(urls) = result {
                        if imagePickerForOCR {
                            imagePickerForOCR = false
                            if let first = urls.first { recognizeCardFromURL(first) }
                        } else {
                            importImageFiles(urls)
                        }
                    } else {
                        imagePickerForOCR = false
                    }
                }
            }
        }
        .disabled(isSaving)
        .modifier(WalletThemeModifier())
        .animation(walletAnimation, value: isLocked)
        .interactiveDismissDisabled(hasUnsavedChanges || isSaving)
        .alert("放弃这次修改？", isPresented: $showingDiscardConfirmation) {
            Button("继续编辑", role: .cancel) {}
            Button("放弃修改", role: .destructive) { dismiss() }
        } message: { Text("尚未保存的内容将丢失，已有卡片不会改变。") }
        .onChange(of: draftSnapshot) { _, _ in validationMessage = "" }
        .onDisappear { importTask?.cancel(); saveTask?.cancel(); ocrTask?.cancel() }
        .frame(width: sheetSize.width, height: sheetSize.height)
    }

    // MARK: - 左侧实时预览与步骤导航栏
    private var leftPreviewRail: some View {
        VStack(alignment: .leading, spacing: 14) {
            WalletCardFace(card: previewCard)
                .frame(height: 144)
                .shadow(color: palette.accent.opacity(0.14), radius: 10, y: 4)

            // 卡类别切换
            HStack(spacing: 6) {
                categoryToggle("信用卡", value: "credit", icon: "creditcard")
                categoryToggle("储蓄卡", value: "debit", icon: "banknote")
            }
            .padding(4)
            .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.line, lineWidth: 1))

            palette.line.frame(height: 1)

            // 分区导航
            VStack(spacing: 6) {
                ForEach(visibleSections) { section in
                    let isSelected = activeSection == section
                    Button {
                        withAnimation(walletAnimation) { activeSection = section }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: section.icon)
                                .font(.system(size: 13.5, weight: .medium))
                                .foregroundStyle(isSelected ? palette.accent : Color.secondary)
                                .frame(width: 28, height: 28)
                                .background(isSelected ? palette.selection : palette.background.opacity(0.55), in: RoundedRectangle(cornerRadius: 8))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(LocalizedStringKey(section.rawValue))
                                    .font(.system(size: 13, weight: isSelected ? .semibold : .medium))
                                    .foregroundStyle(isSelected ? palette.accent : .primary)
                                Text(section.subtitle)
                                    .font(.system(size: 10.5))
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer(minLength: 4)
                            if section == .basic {
                                Image(systemName: missingRequiredItems.isEmpty ? "checkmark.circle.fill" : "circle.dotted")
                                    .font(.system(size: 12))
                                    .foregroundStyle(missingRequiredItems.isEmpty ? palette.success : palette.warning)
                            }
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 9)
                        .background(isSelected ? palette.surface.opacity(0.95) : .clear, in: RoundedRectangle(cornerRadius: 10))
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(isSelected ? palette.accent.opacity(0.35) : .clear, lineWidth: 1))
                        .contentShape(RoundedRectangle(cornerRadius: 10))
                    }
                    .buttonStyle(.plain)
                }
            }

            Spacer(minLength: 0)

            // 必填完成度摘要
            VStack(alignment: .leading, spacing: 6) {
                if missingRequiredItems.isEmpty {
                    Label("必填信息已完善", systemImage: "checkmark.seal.fill")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(palette.success)
                    Text("可直接点击右下角“保存卡片”，或继续补充账单与权益。")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                } else {
                    Label("还需填写 \(missingRequiredItems.count) 项必填", systemImage: "info.circle")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(palette.warning)
                    Text(missingRequiredItems.joined(separator: "、"))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.surface.opacity(0.7), in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.edge, lineWidth: 1))
        }
        .padding(18)
        .frame(width: 268)
        .background(palette.surface.opacity(0.32))
    }

    private func categoryToggle(_ title: LocalizedStringKey, value: String, icon: String) -> some View {
        let isSelected = cardCategory == value
        return Button {
            withAnimation(walletAnimation) { cardCategory = value }
        } label: {
            HStack(spacing: 5) {
                Image(systemName: icon).font(.system(size: 11.5))
                Text(title).font(.system(size: 12, weight: isSelected ? .semibold : .medium))
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
            .foregroundStyle(isSelected ? palette.accent : Color.secondary)
            .background(isSelected ? palette.surface : .clear, in: RoundedRectangle(cornerRadius: 7))
            .overlay(RoundedRectangle(cornerRadius: 7).stroke(isSelected ? palette.accent.opacity(0.28) : .clear, lineWidth: 1))
            .contentShape(RoundedRectangle(cornerRadius: 7))
        }
        .buttonStyle(.plain)
    }

    // MARK: - 右侧表单内容区
    private var rightFormArea: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                switch activeSection {
                case .basic:
                    basicFields
                case .finance:
                    limitFields
                    billingFields
                case .extras:
                    noteFields
                    imageFields
                }
            }
            .padding(20)
            .walletTracklessScroll()
        }
        .scrollContentBackground(.hidden)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private var basicFields: some View {
        VStack(alignment: .leading, spacing: 16) {
            WalletFormSection(title: "归属与卡号", icon: "creditcard") {
                HStack(alignment: .top, spacing: 14) {
                    WalletSearchablePickerField(
                        title: "国家/地区 *",
                        placeholder: "搜索或输入国家/地区",
                        text: $country,
                        options: countryOptions,
                        showBankLogo: false
                    )
                    .onChange(of: country) { _, _ in checkExistingSharedLimit() }

                    WalletSearchablePickerField(
                        title: "发卡银行 *",
                        placeholder: "搜索或输入银行名称",
                        text: $bank,
                        options: bankOptions,
                        showBankLogo: true,
                        countryHint: country
                    )
                    .onChange(of: bank) { _, _ in checkExistingSharedLimit() }
                }

                if let previous = cardToEdit, bank != previous.bank,
                   existingCards.contains(where: { $0.id != previous.id && BankNameNormalizer.namesReferToSameBank($0.bank, previous.bank) }) {
                    Label("保存后，同银行的其他卡片也会同步更新为这个银行名称。", systemImage: "info.circle")
                        .font(.caption)
                        .foregroundStyle(palette.warning)
                }

                WalletFormField(title: "银行卡号 *") {
                    HStack(spacing: 10) {
                        TextField("银行卡号", text: $cardNumber, prompt: Text("输入 13–19 位银行卡号，自动每 4 位分组"))
                            .textFieldStyle(.plain)
                            .font(.system(size: 13.5, design: .monospaced))
                            .focused($focusedField, equals: .cardNumber)
                            .onChange(of: cardNumber) { _, newValue in
                                cardNumber = formatCardNumber(String(newValue.filter(\.isNumber).prefix(19)))
                                checkExistingSharedLimit()
                            }
                        CardBrandIcon(brand: CardBrand.detect(from: cardNumber, level: level), width: 38, height: 24)
                        Button {
                            imagePickerForOCR = true
                            isImportingImages = true
                        } label: {
                            if isRecognizingCard {
                                ProgressView().controlSize(.small)
                            } else {
                                Image(systemName: "text.viewfinder")
                            }
                        }
                        .buttonStyle(.borderless)
                        .disabled(isRecognizingCard)
                        .help("从图片识别卡号与有效期")
                        .accessibilityLabel("从图片识别卡号与有效期")
                    }
                    .padding(.horizontal, 10)
                    .frame(height: 34)
                    .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(focusedField == .cardNumber ? palette.accent : palette.line, lineWidth: 1))
                }
                if !ocrNotice.isEmpty {
                    Text(ocrNotice).font(.caption).foregroundStyle(.secondary)
                }

                HStack(alignment: .top, spacing: 14) {
                    WalletFormField(title: "卡片别名") {
                        styledTextField(placeholder: "例如：日常消费卡", text: $alias, field: .alias)
                    }
                    WalletFormField(title: "有效期 *") {
                        styledTextField(placeholder: "如 0829 自动转 08/29", text: $valid, field: .valid, monospaced: true)
                            .onChange(of: valid) { oldValue, newValue in
                                valid = formatExpiryInput(newValue, previous: oldValue)
                            }
                    }
                    WalletFormField(title: "CVV 安全码") {
                        HStack {
                            SecureField("CVV 安全码", text: $cvv, prompt: Text("3–4 位"))
                                .textFieldStyle(.plain)
                                .font(.system(size: 13, design: .monospaced))
                                .focused($focusedField, equals: .cvv)
                                .onChange(of: cvv) { _, newValue in cvv = String(newValue.filter(\.isNumber).prefix(4)) }
                        }
                        .padding(.horizontal, 10)
                        .frame(height: 34)
                        .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(focusedField == .cvv ? palette.accent : palette.line, lineWidth: 1))
                    }
                    .frame(width: 112)
                }

                if isDebitCard {
                    WalletSearchablePickerField(
                        title: "账户币种",
                        placeholder: "搜索或输入币种代码",
                        text: $type,
                        options: currencyOptions,
                        uppercase: true,
                        displayLabel: currencyDisplayLabel
                    )
                }
            }

            WalletFormSection(title: "卡组织与等级", icon: "star.circle") {
                CardLevelChipPicker(level: $level)
            }
        }
    }

    private var limitFields: some View {
        WalletFormSection(title: "额度与年费", icon: "yensign.circle") {
            HStack(alignment: .top, spacing: 14) {
                WalletSearchablePickerField(
                    title: "币种",
                    placeholder: "例如 CNY",
                    text: $type,
                    options: currencyOptions,
                    uppercase: true,
                    displayLabel: currencyDisplayLabel
                )
                .onChange(of: type) { _, _ in checkExistingSharedLimit() }

                WalletFormField(title: "信用额度") {
                    styledTextField(placeholder: "选填", text: $limitText, field: .limit, monospaced: true)
                        .onChange(of: limitText) { _, value in limitText = filterAmountInput(value) }
                }

                if !isUltimateFreeFee {
                    WalletFormField(title: "年费金额") {
                        styledTextField(placeholder: "选填", text: $annualFeeText, field: .annualFee, monospaced: true)
                            .onChange(of: annualFeeText) { _, value in annualFeeText = filterAmountInput(value) }
                    }
                }
            }

            HStack(spacing: 10) {
                Toggle("同银行共享额度", isOn: $isSharedLimit)
                    .toggleStyle(.checkbox)
                    .onChange(of: isSharedLimit) { _, _ in checkExistingSharedLimit() }
                if isSharedLimit && existingSharedCard != nil {
                    Text("保存后将同步更新同银行、地区、币种的共享卡额度")
                        .font(.caption)
                        .foregroundStyle(palette.accent)
                }
                Spacer(minLength: 0)
            }

            palette.line.frame(height: 1)

            WalletChoiceBar(title: "年费状态", selection: $isQualified, choices: [
                WalletChoice(value: "", title: "未选择"),
                WalletChoice(value: "2", title: "待确认"),
                WalletChoice(value: "1", title: "已达标"),
                WalletChoice(value: "3", title: "终免年费")
            ], showsTitle: true)
            .onChange(of: isQualified) { _, value in
                isUltimateFreeFee = value == "3"
                if isUltimateFreeFee { nextAnnualFeeCollectionTime = nil }
            }

            HStack(alignment: .top, spacing: 14) {
                if !isUltimateFreeFee {
                    OptionalDatePickerRow(title: "下次年费收取日", date: $nextAnnualFeeCollectionTime)
                }
                OptionalDatePickerRow(title: "上次提额日期", date: $lastTime)
            }
        }
    }

    private var billingFields: some View {
        WalletFormSection(title: "账单与还款", icon: "calendar") {
            HStack(alignment: .top, spacing: 14) {
                WalletFormField(title: "账单日（每月几日）") {
                    styledTextField(placeholder: "1–31", text: $accountBillDate, field: .billDate, monospaced: true)
                        .onChange(of: accountBillDate) { _, value in accountBillDate = validateDateInput(value) }
                }
                WalletFormField(title: "还款日（每月几日）") {
                    styledTextField(placeholder: "1–31", text: $dueDate, field: .dueDate, monospaced: true)
                        .onChange(of: dueDate) { _, value in dueDate = validateDateInput(value) }
                }
            }
            WalletChoiceBar(title: "账单日当天消费计入", selection: $billingDaySpendingToNextBill, choices: [
                WalletChoice(value: true, title: "下一期账单（免息更长）"),
                WalletChoice(value: false, title: "当期账单")
            ], showsTitle: true)
        }
    }

    private var noteFields: some View {
        WalletFormSection(title: "权益与备注", icon: "text.alignleft") {
            WalletFormField(title: "卡片权益") {
                TextField("卡片权益", text: $equity, prompt: Text("例如：机场贵宾厅、延误险、多倍积分…"), axis: .vertical)
                    .textFieldStyle(.plain)
                    .font(.system(size: 13))
                    .focused($focusedField, equals: .equity)
                    .lineLimit(3...5)
                    .padding(10)
                    .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(focusedField == .equity ? palette.accent : palette.line, lineWidth: 1))
            }
            WalletFormField(title: "个人备注") {
                TextField("个人备注", text: $remark, prompt: Text("记录刷卡达标要求、使用习惯或注意事项"), axis: .vertical)
                    .textFieldStyle(.plain)
                    .font(.system(size: 13))
                    .focused($focusedField, equals: .remark)
                    .lineLimit(3...5)
                    .padding(10)
                    .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(focusedField == .remark ? palette.accent : palette.line, lineWidth: 1))
            }
        }
    }

    private var imageFields: some View {
        WalletFormSection(title: "卡片图片", icon: "photo.on.rectangle") {
            HStack {
                Text("\(cardImages.count) 张 · 总大小 \(formatFileSize(cardImages.reduce(0) { $0 + imageByteSize($1) }))")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                Button {
                    imagePickerForOCR = false
                    isImportingImages = true
                } label: {
                    Label(isImportingPhotoData ? "正在添加图片" : "添加图片", systemImage: "photo.badge.plus")
                }
                .disabled(isImportingPhotoData)
            }
            if cardImages.isEmpty {
                Text("可添加实体卡照片或权益截图，本地加密保存。").font(.caption).foregroundStyle(.secondary)
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(cardImages) { image in
                            VStack(alignment: .leading, spacing: 6) {
                                CardImageView(asset: image, pixels: 340).frame(width: 146, height: 92)
                                HStack {
                                    Text(image.name.isEmpty ? String(localized: "卡片图片") : image.name)
                                        .font(.caption).lineLimit(1).truncationMode(.middle)
                                    Spacer()
                                    Button { recognizeCardFromAsset(image) } label: {
                                        Image(systemName: "text.viewfinder")
                                    }
                                    .buttonStyle(.borderless).disabled(isRecognizingCard).help("识别卡号与有效期").accessibilityLabel("识别卡号与有效期")
                                    Button(role: .destructive) { cardImages.removeAll { $0.id == image.id } } label: {
                                        Image(systemName: "trash")
                                    }
                                    .buttonStyle(.borderless).help("移除图片").accessibilityLabel("移除图片")
                                }.frame(width: 146)
                                Text(formatFileSize(imageByteSize(image))).font(.caption2).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
        }
    }

    private func styledTextField(placeholder: LocalizedStringKey, text: Binding<String>, field: Field, monospaced: Bool = false) -> some View {
        TextField("", text: text, prompt: Text(placeholder))
            .textFieldStyle(.plain)
            .font(monospaced ? .system(size: 13, design: .monospaced) : .system(size: 13))
            .focused($focusedField, equals: field)
            .padding(.horizontal, 10)
            .frame(height: 34)
            .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(focusedField == field ? palette.accent : palette.line, lineWidth: 1))
    }

    private var editorFooter: some View {
        let idx = visibleSections.firstIndex(of: activeSection) ?? 0
        return VStack(alignment: .leading, spacing: 10) {
            if !validationMessage.isEmpty || !imageImportError.isEmpty {
                Label(validationMessage.isEmpty ? imageImportError : validationMessage, systemImage: "exclamationmark.circle")
                    .font(.caption)
                    .foregroundStyle(validationMessage.isEmpty ? palette.warning : .red)
                    .accessibilityAddTraits(.updatesFrequently)
            }
            HStack(spacing: 10) {
                Label("仅在保存后更新卡片", systemImage: "lock")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                if idx > 0 {
                    Button("上一步") {
                        withAnimation(walletAnimation) { activeSection = visibleSections[idx - 1] }
                    }
                }
                if idx < visibleSections.count - 1 {
                    Button("下一步") {
                        withAnimation(walletAnimation) { activeSection = visibleSections[idx + 1] }
                    }
                }
                Button("取消", action: requestDismiss).keyboardShortcut(.cancelAction)
                Button(action: saveCard) {
                    if isSaving { ProgressView().controlSize(.small).accessibilityLabel("保存卡片") }
                    else { Text("保存卡片") }
                }
                .buttonStyle(.borderedProminent)
                .disabled(isImportingPhotoData || isSaving)
                .keyboardShortcut(.defaultAction)
            }
        }
        .padding(.horizontal, 22)
        .padding(.vertical, 14)
        .background(palette.surface.opacity(0.45))
        .overlay(alignment: .top) { palette.line.frame(height: 1) }
    }

    private var draftSnapshot: [String] {
        [country, cardCategory, bank, cardNumber, alias, level, type, limitText, cvv, valid, annualFeeText, isQualified,
         nextAnnualFeeCollectionTime.map { String(Calendar.current.startOfDay(for: $0).timeIntervalSince1970) } ?? "",
         lastTime.map { String(Calendar.current.startOfDay(for: $0).timeIntervalSince1970) } ?? "",
         accountBillDate, dueDate, String(billingDaySpendingToNextBill), equity, remark, String(isSharedLimit)] + cardImages.map(\.id)
    }
    private var hasUnsavedChanges: Bool { didLoad && draftSnapshot != originalDraft }
    private func requestDismiss() {
        guard !isSaving else { return }
        if hasUnsavedChanges { showingDiscardConfirmation = true } else { dismiss() }
    }

    // MARK: - 数据初始化与校验逻辑
    private func loadInitialData() {
        guard let card = cardToEdit else {
            cardCategory = initialCardCategory
            checkExistingSharedLimit()
            return
        }

        cardCategory = card.cardCategory == "debit" ? "debit" : "credit"
        country = card.country
        bank = card.bank
        cardNumber = formatCardNumber(String(card.cardNumber.filter(\.isNumber).prefix(19)))
        alias = card.alias ?? ""
        level = CardLevelGroup.normalize(card.level ?? "")
        type = card.type ?? ""
        limitText = formatEditableAmount(card.limit)
        cvv = String((card.cvv ?? "").filter(\.isNumber).prefix(4))
        valid = String((card.valid ?? "").prefix(5))
        annualFeeText = formatEditableAmount(card.annualFee)
        isQualified = card.isQualified ?? ""
        isUltimateFreeFee = (isQualified == "3")

        if !isUltimateFreeFee, let date = DateCalculator.date(fromTimestamp: card.nextAnnualFeeCollectionTime) {
            nextAnnualFeeCollectionTime = date
        } else {
            nextAnnualFeeCollectionTime = nil
        }
        if let date = DateCalculator.date(fromTimestamp: card.lastTime) {
            lastTime = date
        } else {
            lastTime = nil
        }

        accountBillDate = validateDateInput(card.accountBillDate ?? "")
        dueDate = validateDateInput(card.dueDate ?? "")
        billingDaySpendingToNextBill = card.billingDaySpendingToNextBill
        equity = card.equity ?? ""
        remark = card.remark ?? ""
        isSharedLimit = card.isSharedLimit
        cardImages = card.cardImages

        checkExistingSharedLimit()
    }

    private func checkExistingSharedLimit() {
        guard !isDebitCard, isSharedLimit else {
            existingSharedCard = nil
            return
        }

        let cleanType = type.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let match = existingCards.first { item in
            let itemType = (item.type ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            return item.country == country &&
                   item.cardCategory != "debit" &&
                   BankNameNormalizer.namesReferToSameBank(item.bank, bank) &&
                   itemType == cleanType &&
                   item.isSharedLimit &&
                   item.id != cardToEdit?.id
        }

        if let shared = match {
            existingSharedCard = shared
            if mode == "add" {
                limitText = formatEditableAmount(shared.limit)
                if type.isEmpty {
                    type = shared.type ?? ""
                }
            }
        } else {
            existingSharedCard = nil
        }
    }

    private func formatCardNumber(_ number: String) -> String {
        var formatted = ""
        for (index, char) in number.enumerated() {
            if index > 0 && index % 4 == 0 {
                formatted += " "
            }
            formatted.append(char)
        }
        return formatted
    }

    /// 有效期智能格式化：输入如 0829 自动补斜杠为 08/29，删除时不卡壳
    private func formatExpiryInput(_ input: String, previous: String) -> String {
        let digits = String(input.filter(\.isNumber).prefix(4))
        if digits.count <= 2 {
            if digits.count == 2 && input.count > previous.count && !input.contains("/") {
                return digits + "/"
            }
            return digits
        }
        return "\(digits.prefix(2))/\(digits.dropFirst(2))"
    }

    private func validateDateInput(_ input: String) -> String {
        let digits = input.replacingOccurrences(of: "\\D", with: "", options: .regularExpression)
        guard let day = Int(digits) else { return "" }
        let bound = min(max(day, 1), 31)
        return String(bound)
    }

    private func filterAmountInput(_ input: String) -> String {
        var result = ""
        var hasDot = false
        for char in input.replacingOccurrences(of: ",", with: "") {
            if char.isNumber {
                result.append(char)
            } else if char == "." && !hasDot {
                result.append(char)
                hasDot = true
            }
        }
        return result
    }

    private func parseAmount(_ input: String) -> Double? {
        let cleaned = input.replacingOccurrences(of: ",", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty, let value = Double(cleaned), value >= 0 else { return nil }
        return value
    }

    private func formatEditableAmount(_ value: Double?) -> String {
        guard let value, value.isFinite else { return "" }
        if value.rounded(.towardZero) == value, value >= Double(Int64.min), value < Double(Int64.max) {
            return String(Int64(value))
        }
        return String(value)
    }

    private func isValidExpiry(_ input: String) -> Bool {
        let pattern = #"^\d{2}/\d{2}$"#
        guard input.range(of: pattern, options: .regularExpression) != nil else { return false }
        guard let month = Int(input.prefix(2)) else { return false }
        return (1...12).contains(month)
    }

    private func saveCard() {
        guard !isSaving, !isLocked else { return }
        guard !country.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            activeSection = .basic
            validationMessage = String(localized: "请填写国家或地区。")
            return
        }
        guard !bank.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            activeSection = .basic
            validationMessage = String(localized: "请填写发卡银行。")
            return
        }

        let cleanNumber = cardNumber.replacingOccurrences(of: " ", with: "")
        guard cleanNumber.count >= 13 && cleanNumber.count <= 19 else {
            activeSection = .basic
            validationMessage = String(localized: "请填写十三到十九位银行卡号。")
            focusedField = .cardNumber
            return
        }
        guard isValidExpiry(valid) else {
            activeSection = .basic
            validationMessage = String(localized: "请按月月/年年填写有效期，例如 08/29。")
            focusedField = .valid
            return
        }
        guard isDebitCard || limitText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || parseAmount(limitText) != nil else {
            activeSection = .finance
            validationMessage = String(localized: "请填写有效的信用额度。")
            focusedField = .limit
            return
        }
        guard isDebitCard || annualFeeText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || parseAmount(annualFeeText) != nil else {
            activeSection = .finance
            validationMessage = String(localized: "请填写有效的年费金额。")
            focusedField = .annualFee
            return
        }

        let feeTimeTimestamp = isDebitCard || isUltimateFreeFee ? nil : nextAnnualFeeCollectionTime.map { DateCalculator.timestamp(from: $0) }
        let lastTimeTimestamp = isDebitCard ? nil : lastTime.map { DateCalculator.timestamp(from: $0) }
        let lastModifyTimestamp = DateCalculator.timestamp(from: Date())
        let parsedLimit: Double? = isDebitCard ? 0.0 : parseAmount(limitText)
        let parsedAnnualFee: Double? = isDebitCard ? 0.0 : parseAmount(annualFeeText)

        let finalCard = SharedCard(
            id: cardToEdit?.id ?? UUID().uuidString,
            cardCategory: cardCategory,
            country: country.trimmingCharacters(in: .whitespacesAndNewlines),
            bank: bank.trimmingCharacters(in: .whitespacesAndNewlines),
            cardNumber: cleanNumber,
            alias: alias.trimmingCharacters(in: .whitespacesAndNewlines),
            level: level.trimmingCharacters(in: .whitespacesAndNewlines),
            type: type.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(),
            limit: parsedLimit,
            cvv: cvv.trimmingCharacters(in: .whitespacesAndNewlines),
            valid: valid.trimmingCharacters(in: .whitespacesAndNewlines),
            annualFee: parsedAnnualFee,
            isQualified: isDebitCard ? "" : isQualified.trimmingCharacters(in: .whitespacesAndNewlines),
            nextAnnualFeeCollectionTime: feeTimeTimestamp,
            lastTime: lastTimeTimestamp,
            accountBillDate: isDebitCard ? "" : accountBillDate.trimmingCharacters(in: .whitespacesAndNewlines),
            dueDate: isDebitCard ? "" : dueDate.trimmingCharacters(in: .whitespacesAndNewlines),
            billingDaySpendingToNextBill: billingDaySpendingToNextBill,
            equity: equity.trimmingCharacters(in: .whitespacesAndNewlines),
            remark: remark.trimmingCharacters(in: .whitespacesAndNewlines),
            lastModifyTime: lastModifyTimestamp,
            isSharedLimit: isDebitCard ? false : isSharedLimit,
            isFavorite: cardToEdit?.isFavorite ?? false,
            cardImages: cardImages,
            extraFields: cardToEdit?.extraFields ?? [:]
        )

        isSaving = true
        saveTask = Task { @MainActor in
            defer { isSaving = false }
            do {
                try Task.checkCancellation()
                guard !isLocked else { throw CancellationError() }
                try await onSubmit(finalCard)
                guard !isLocked, !Task.isCancelled else { return }
                dismiss()
            } catch is CancellationError { }
            catch { if !isLocked { validationMessage = String(localized: "未能保存卡片，请重试；已有数据没有被更改") } }
        }
    }

    private func importImageFiles(_ urls: [URL]) {
        guard CardImagePolicy.canAppend(existing: cardImages.count, incoming: urls.count) else {
            imageImportError = String(localized: "每张卡最多添加20张图片，原有图片不受影响。")
            return
        }
        isImportingPhotoData = true
        imageImportError = ""
        importTask?.cancel()
        importTask = Task {
            let imported = await Task.detached(priority: .utility) { CardImageImporter.read(urls) }.value
            guard !Task.isCancelled else { return }
            guard CardImagePolicy.canAppend(existing: cardImages.count, incoming: imported.count) else {
                isImportingPhotoData = false
                imageImportError = String(localized: "图片未能添加，请检查数量、格式及大小。")
                return
            }
            cardImages.append(contentsOf: imported)
            isImportingPhotoData = false
            if imported.count != urls.count { imageImportError = String(localized: "部分图片未能添加，请检查文件后重试。") }
        }
    }

    private func recognizeCardFromURL(_ url: URL) {
        isRecognizingCard = true
        ocrNotice = ""
        ocrTask?.cancel()
        ocrTask = Task {
            let result = await Task.detached(priority: .userInitiated) { CardImageOCR.recognize(url: url) }.value
            guard !Task.isCancelled else { return }
            applyOCRResult(result)
        }
    }

    private func recognizeCardFromAsset(_ asset: CardImageAsset) {
        isRecognizingCard = true
        ocrNotice = ""
        ocrTask?.cancel()
        ocrTask = Task {
            let result = await Task.detached(priority: .userInitiated) { CardImageOCR.recognize(asset: asset) }.value
            guard !Task.isCancelled else { return }
            applyOCRResult(result)
        }
    }

    private func applyOCRResult(_ result: CardOCRResult) {
        isRecognizingCard = false
        guard !result.isEmpty else {
            ocrNotice = String(localized: "未从图片中识别到有效卡号或有效期，请手动输入。")
            return
        }
        var filled: [String] = []
        if let number = result.cardNumber, !number.isEmpty {
            cardNumber = formatCardNumber(String(number.prefix(19)))
            filled.append(String(localized: "银行卡号"))
        }
        if let expiry = result.valid, !expiry.isEmpty {
            valid = expiry
            filled.append(String(localized: "有效期"))
        }
        ocrNotice = String(localized: "已识别并填入：\(filled.joined(separator: "、"))，请核对后保存。")
    }

    private func imageByteSize(_ asset: CardImageAsset) -> Int64 {
        CardImageView.byteCount(asset)
    }

    private func formatFileSize(_ bytes: Int64) -> String {
        ByteCountFormatter.string(fromByteCount: max(0, bytes), countStyle: .file)
    }
}

private struct CardLevelGroup {
    let brand: String
    let levels: [String]

    static let all = [
        CardLevelGroup(brand: "银联", levels: ["普卡", "金卡", "白金卡", "钻石卡", "黑钻卡"]),
        CardLevelGroup(brand: "Visa", levels: ["普卡", "金卡", "白金卡", "御玺卡", "无限卡"]),
        CardLevelGroup(brand: "万事达", levels: ["普卡", "金卡", "白金卡", "钛金卡", "世界卡", "世界之极卡"]),
        CardLevelGroup(brand: "JCB", levels: ["普卡", "金卡", "白金卡", "御尊卡"]),
        CardLevelGroup(brand: "美国运通", levels: ["绿卡", "金卡", "白金卡", "黑金卡"])
    ]

    static let allValues = all.flatMap { group in
        group.levels.map { "\(group.brand)-\($0)" }
    }

    static func normalize(_ value: String) -> String {
        let cleaned = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return "" }
        if allValues.contains(cleaned) { return cleaned }
        if cleaned.hasPrefix("MasterCard-") || cleaned.hasPrefix("Mastercard-") {
            return cleaned.replacingOccurrences(of: "^Master[Cc]ard-", with: "万事达-", options: .regularExpression)
        }
        if cleaned.hasPrefix("VISA-") {
            return cleaned.replacingOccurrences(of: "^VISA-", with: "Visa-", options: .regularExpression)
        }
        let legacyAmericanExpressLevels = [
            "AE-经典-绿卡": "美国运通-绿卡",
            "AE-经典-金卡": "美国运通-金卡",
            "AE-经典-新贵白金卡": "美国运通-白金卡",
            "AE-经典-百夫长白金卡": "美国运通-白金卡",
            "AE-经典-百夫长黑金卡": "美国运通-黑金卡"
        ]
        return legacyAmericanExpressLevels[cleaned] ?? cleaned
    }

    static func selection(for value: String) -> (brand: String, level: String)? {
        let normalized = normalize(value)
        for group in all {
            let prefix = "\(group.brand)-"
            guard normalized.hasPrefix(prefix) else { continue }
            let level = String(normalized.dropFirst(prefix.count))
            if group.levels.contains(level) {
                return (group.brand, level)
            }
        }
        return nil
    }
}

/// 两行左对齐胶囊式卡组织与等级选择器，点选快捷无错位
private struct CardLevelChipPicker: View {
    @Binding var level: String
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation

    private var selection: (brand: String, level: String)? {
        CardLevelGroup.selection(for: level)
    }

    private var selectedGroup: CardLevelGroup? {
        CardLevelGroup.all.first { $0.brand == selection?.brand }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                Text("卡组织").font(.caption).foregroundStyle(.secondary).frame(width: 44, alignment: .leading)
                ForEach(CardLevelGroup.all, id: \.brand) { group in
                    let active = selection?.brand == group.brand
                    Button {
                        withAnimation(animation) {
                            if active {
                                level = ""
                            } else {
                                let next = group.levels.first ?? ""
                                level = next.isEmpty ? "" : "\(group.brand)-\(next)"
                            }
                        }
                    } label: {
                        Text(group.brand)
                            .font(.system(size: 12, weight: active ? .semibold : .medium))
                            .foregroundStyle(active ? palette.accent : Color.secondary)
                            .padding(.horizontal, 11)
                            .padding(.vertical, 6)
                            .background(active ? palette.selection : palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(active ? palette.accent.opacity(0.45) : palette.line, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
                Spacer(minLength: 0)
            }

            if let group = selectedGroup {
                HStack(spacing: 6) {
                    Text("等级").font(.caption).foregroundStyle(.secondary).frame(width: 44, alignment: .leading)
                    ForEach(group.levels, id: \.self) { option in
                        let active = selection?.level == option
                        Button {
                            withAnimation(animation) { level = "\(group.brand)-\(option)" }
                        } label: {
                            Text(option)
                                .font(.system(size: 12, weight: active ? .semibold : .medium))
                                .foregroundStyle(active ? .white : Color.primary.opacity(0.8))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5.5)
                                .background(active ? palette.accent : palette.background.opacity(0.6), in: Capsule())
                                .overlay(Capsule().stroke(active ? palette.accent : palette.line, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                    Spacer(minLength: 0)
                }
            } else {
                Text("点击上方卡组织后可选择具体卡片等级（选填）。")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .padding(.leading, 50)
            }
        }
    }
}

/// 下拉输入匹配与新建规则（与 Web 端 el-select filterable allow-create 对齐，供组件与回归测试共用）
enum WalletSearchablePickerEntry: Hashable {
    case create(String)
    case option(String)
}

enum WalletSearchablePickerLogic {
    static func normalizedInput(_ text: String, uppercase: Bool) -> String {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return uppercase ? trimmed.uppercased() : trimmed
    }

    static func entries(
        input: String,
        options: [String],
        isFiltering: Bool,
        uppercase: Bool = false,
        displayLabel: (String) -> String = { $0 }
    ) -> [WalletSearchablePickerEntry] {
        let normalized = normalizedInput(input, uppercase: uppercase)
        let filtered: [String]
        if isFiltering && !normalized.isEmpty {
            filtered = options.filter { option in
                option.localizedCaseInsensitiveContains(normalized)
                || displayLabel(option).localizedCaseInsensitiveContains(normalized)
            }
        } else {
            filtered = options
        }

        var result: [WalletSearchablePickerEntry] = []
        let hasExactMatch = options.contains { $0.caseInsensitiveCompare(normalized) == .orderedSame }
        if isFiltering && !normalized.isEmpty && !hasExactMatch {
            result.append(.create(normalized))
        }
        result.append(contentsOf: filtered.map(WalletSearchablePickerEntry.option))
        return result
    }

    static func committedValue(
        entries: [WalletSearchablePickerEntry],
        highlightedIndex: Int,
        uppercase: Bool = false
    ) -> String? {
        guard !entries.isEmpty else { return nil }
        let index = min(max(0, highlightedIndex), entries.count - 1)
        let raw: String
        switch entries[index] {
        case .create(let customValue):
            raw = customValue
        case .option(let option):
            raw = option
        }
        return normalizedInput(raw, uppercase: uppercase)
    }
}

/// 控制可搜索下拉框在视图刚挂载期间拦截 AppKit 自动分配的初始焦点，同时立即放行用户主动点击与输入。
final class WalletSearchablePickerFocusGate {
    private(set) var allowsFocusAutoOpen = false

    func reset() {
        allowsFocusAutoOpen = false
    }

    func markUserInteractionOrReady() {
        allowsFocusAutoOpen = true
    }

    func shouldOpenOnFocusChange(_ focused: Bool) -> Bool {
        focused && allowsFocusAutoOpen
    }
}

/// 阻止新建/编辑卡片 Sheet 打开时 AppKit 自动将焦点落到首个文本输入框（如国家/地区下拉框）。
private struct WalletInitialFocusSuppressor: NSViewRepresentable {
    func makeNSView(context: Context) -> InitialFocusGuardView {
        InitialFocusGuardView(frame: .zero)
    }

    func updateNSView(_ nsView: InitialFocusGuardView, context: Context) {}

    final class InitialFocusGuardView: NSView {
        private weak var guardedWindow: NSWindow?
        private var keyObserver: NSObjectProtocol?
        private var didClearInitialFocus = false

        override var acceptsFirstResponder: Bool { true }
        override var focusRingType: NSFocusRingType {
            get { .none }
            set {}
        }

        deinit {
            removeKeyObserver()
        }

        override func viewDidMoveToWindow() {
            super.viewDidMoveToWindow()
            guard let window else {
                removeKeyObserver()
                return
            }
            guard guardedWindow !== window else { return }
            guardedWindow = window
            didClearInitialFocus = false
            removeKeyObserver()

            // 在窗口成为 key window 前抢占 initialFirstResponder，避免 AppKit 自动聚焦到第一个 TextField。
            window.initialFirstResponder = self

            if window.isKeyWindow {
                clearInitialFocusIfNeeded(in: window)
            } else {
                keyObserver = NotificationCenter.default.addObserver(
                    forName: NSWindow.didBecomeKeyNotification,
                    object: window,
                    queue: .main
                ) { [weak self, weak window] _ in
                    guard let self, let window else { return }
                    self.clearInitialFocusIfNeeded(in: window)
                }
            }
        }

        func clearInitialFocusIfNeeded(in window: NSWindow) {
            guard !didClearInitialFocus else { return }
            didClearInitialFocus = true
            removeKeyObserver()

            DispatchQueue.main.async { [weak self, weak window] in
                guard let self, let window else { return }
                let responder = window.firstResponder
                if responder === self || responder is NSTextView || responder is NSTextField {
                    window.makeFirstResponder(nil)
                }
            }
        }

        private func removeKeyObserver() {
            if let keyObserver {
                NotificationCenter.default.removeObserver(keyObserver)
                self.keyObserver = nil
            }
        }
    }
}

/// 一体化可搜索下拉选择框：用户主动聚焦后展示全部选项，输入实时匹配，无匹配时直接新建（对齐 Web 端逻辑）
private struct WalletSearchablePickerField: View {
    let title: LocalizedStringKey
    let placeholder: LocalizedStringKey
    @Binding var text: String
    let options: [String]
    var uppercase: Bool = false
    var showBankLogo: Bool = false
    var countryHint: String = ""
    var displayLabel: (String) -> String = { $0 }

    @Environment(\.walletPalette) private var palette
    @Environment(\.colorScheme) private var colorScheme
    @State private var isDropdownOpen = false
    @State private var isFiltering = false
    @State private var isSelectingOption = false
    @State private var highlightedIndex = 0
    @State private var isHoveringField = false
    @State private var focusGate = WalletSearchablePickerFocusGate()
    @State private var focusUnlockTask: Task<Void, Never>?
    @FocusState private var isInputFocused: Bool

    private func unlockFocusAutoOpen() {
        focusUnlockTask?.cancel()
        focusUnlockTask = nil
        focusGate.markUserInteractionOrReady()
    }

    private var normalizedInput: String {
        WalletSearchablePickerLogic.normalizedInput(text, uppercase: uppercase)
    }

    private var dropdownEntries: [WalletSearchablePickerEntry] {
        WalletSearchablePickerLogic.entries(
            input: text,
            options: options,
            isFiltering: isFiltering,
            uppercase: uppercase,
            displayLabel: displayLabel
        )
    }

    private func selectValue(_ value: String) {
        let normalized = WalletSearchablePickerLogic.normalizedInput(value, uppercase: uppercase)
        isSelectingOption = true
        text = normalized
        isFiltering = false
        isDropdownOpen = false
        highlightedIndex = 0
        DispatchQueue.main.async {
            isSelectingOption = false
        }
    }

    private func openDropdown(resetFilter: Bool) {
        if resetFilter {
            isFiltering = false
        }
        highlightedIndex = 0
        isDropdownOpen = true
    }

    private func moveHighlight(by delta: Int) {
        let entries = dropdownEntries
        guard !entries.isEmpty else { return }
        if !isDropdownOpen {
            openDropdown(resetFilter: false)
            return
        }
        let next = (highlightedIndex + delta + entries.count) % entries.count
        highlightedIndex = next
    }

    private func commitHighlightedOrFirst() {
        guard let selected = WalletSearchablePickerLogic.committedValue(
            entries: dropdownEntries,
            highlightedIndex: highlightedIndex,
            uppercase: uppercase
        ) else {
            isDropdownOpen = false
            return
        }
        selectValue(selected)
    }

    var body: some View {
        WalletFormField(title: title) {
            HStack(spacing: 6) {
                if showBankLogo && !normalizedInput.isEmpty {
                    WalletBankLogo(bank: text, country: countryHint, width: 18, height: 18)
                        .accessibilityHidden(true)
                }
                TextField(title, text: Binding(
                    get: { text },
                    set: { newValue in
                        let formatted = uppercase ? newValue.uppercased() : newValue
                        guard formatted != text else { return }
                        text = formatted
                        if !isSelectingOption {
                            unlockFocusAutoOpen()
                            isFiltering = !formatted.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            highlightedIndex = 0
                            if isInputFocused {
                                isDropdownOpen = true
                            }
                        }
                    }
                ), prompt: Text(placeholder))
                    .textFieldStyle(.plain)
                    .font(.system(size: 13))
                    .focused($isInputFocused)
                    .labelsHidden()
                    .onSubmit {
                        if isDropdownOpen {
                            commitHighlightedOrFirst()
                        }
                    }
                    .onKeyPress(.downArrow) {
                        moveHighlight(by: 1)
                        return .handled
                    }
                    .onKeyPress(.upArrow) {
                        moveHighlight(by: -1)
                        return .handled
                    }
                    .onKeyPress(.escape) {
                        guard isDropdownOpen else { return .ignored }
                        isDropdownOpen = false
                        isFiltering = false
                        return .handled
                    }

                if !text.isEmpty && (isHoveringField || isInputFocused || isDropdownOpen) {
                    Button {
                        unlockFocusAutoOpen()
                        isSelectingOption = true
                        text = ""
                        isFiltering = false
                        highlightedIndex = 0
                        isInputFocused = true
                        isDropdownOpen = true
                        DispatchQueue.main.async { isSelectingOption = false }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("清空")
                    .accessibilityLabel("清空")
                }

                Button {
                    unlockFocusAutoOpen()
                    if isDropdownOpen {
                        isDropdownOpen = false
                        isFiltering = false
                    } else {
                        isInputFocused = true
                        openDropdown(resetFilter: true)
                    }
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(isDropdownOpen ? palette.accent : .secondary)
                        .rotationEffect(.degrees(isDropdownOpen ? 180 : 0))
                        .frame(width: 22, height: 22)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .help("展开或收起选项列表")
                .accessibilityLabel(title)
            }
            .padding(.leading, 10)
            .padding(.trailing, 5)
            .frame(height: 34)
            .background(palette.background.opacity(0.6), in: RoundedRectangle(cornerRadius: 8))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(isInputFocused || isDropdownOpen ? palette.accent : palette.line, lineWidth: 1))
            .contentShape(RoundedRectangle(cornerRadius: 8))
            .onHover { isHoveringField = $0 }
            .onAppear {
                focusUnlockTask?.cancel()
                focusGate.reset()
                isDropdownOpen = false
                isFiltering = false
                focusUnlockTask = Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(250))
                    guard !Task.isCancelled else { return }
                    focusGate.markUserInteractionOrReady()
                }
            }
            .onDisappear {
                focusUnlockTask?.cancel()
                focusUnlockTask = nil
                focusGate.reset()
                isDropdownOpen = false
                isFiltering = false
            }
            .onChange(of: isInputFocused) { _, focused in
                if focused {
                    if focusGate.shouldOpenOnFocusChange(true) {
                        openDropdown(resetFilter: true)
                    } else {
                        // 拦截弹窗首次打开或切换标签页时 AppKit 自动赋予的焦点，避免默认对焦并弹出列表。
                        isDropdownOpen = false
                        isFiltering = false
                        DispatchQueue.main.async {
                            if !focusGate.allowsFocusAutoOpen {
                                isInputFocused = false
                            }
                        }
                    }
                } else {
                    isDropdownOpen = false
                    isFiltering = false
                }
            }
            .background(
                WalletNonActivatingDropdownAnchor(
                    isPresented: isDropdownOpen,
                    itemCount: dropdownEntries.count,
                    palette: palette,
                    colorScheme: colorScheme,
                    onAnchorWillClick: {
                        // 在鼠标按下瞬间同步放行，确保用户刚打开弹窗就点击输入框也能立即展开。
                        focusGate.markUserInteractionOrReady()
                    },
                    onAnchorMouseDown: {
                        unlockFocusAutoOpen()
                        // 已聚焦但之前手动收起列表时，再次点击输入框重新展开全部选项
                        if !isDropdownOpen {
                            openDropdown(resetFilter: true)
                        }
                    },
                    onDismiss: {
                        isDropdownOpen = false
                        isFiltering = false
                    },
                    content: {
                        dropdownPanelContent
                    }
                )
            )
        }
    }

    private var dropdownPanelContent: some View {
        let entries = dropdownEntries
        let safeHighlight = entries.isEmpty ? -1 : min(max(0, highlightedIndex), entries.count - 1)

        return ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 2) {
                    ForEach(Array(entries.enumerated()), id: \.element) { index, entry in
                        let isHighlighted = index == safeHighlight
                        switch entry {
                        case .create(let customValue):
                            Button {
                                selectValue(customValue)
                            } label: {
                                HStack(spacing: 8) {
                                    Image(systemName: "plus.circle.fill")
                                        .font(.system(size: 13))
                                        .foregroundStyle(palette.accent)
                                    Text("新建并使用“\(customValue)”")
                                        .font(.system(size: 12.5, weight: .semibold))
                                        .foregroundStyle(palette.accent)
                                        .lineLimit(1)
                                    Spacer(minLength: 4)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(
                                    (isHighlighted ? palette.selection : palette.selection.opacity(0.6)),
                                    in: RoundedRectangle(cornerRadius: 7)
                                )
                                .contentShape(RoundedRectangle(cornerRadius: 7))
                            }
                            .buttonStyle(.plain)
                            .id(entry)

                        case .option(let option):
                            let isSelected = text.trimmingCharacters(in: .whitespacesAndNewlines)
                                .caseInsensitiveCompare(option) == .orderedSame
                            Button {
                                selectValue(option)
                            } label: {
                                HStack(spacing: 8) {
                                    if showBankLogo {
                                        WalletBankLogo(bank: option, country: countryHint, width: 18, height: 18)
                                            .accessibilityHidden(true)
                                    }
                                    Text(displayLabel(option))
                                        .font(.system(size: 12.5, weight: isSelected ? .semibold : .regular))
                                        .foregroundStyle(isSelected ? palette.accent : .primary)
                                        .lineLimit(1)
                                    Spacer(minLength: 4)
                                    if isSelected {
                                        Image(systemName: "checkmark")
                                            .font(.system(size: 11, weight: .semibold))
                                            .foregroundStyle(palette.accent)
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(
                                    (isSelected || isHighlighted) ? palette.selection : .clear,
                                    in: RoundedRectangle(cornerRadius: 7)
                                )
                                .contentShape(RoundedRectangle(cornerRadius: 7))
                            }
                            .buttonStyle(.plain)
                            .id(entry)
                        }
                    }
                }
                .padding(6)
                .walletTracklessScroll()
            }
            .scrollContentBackground(.hidden)
            .onChange(of: highlightedIndex) { _, newValue in
                if entries.indices.contains(newValue) {
                    proxy.scrollTo(entries[newValue], anchor: .center)
                }
            }
        }
        .background(palette.surface, in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(palette.line, lineWidth: 1))
        .environment(\.walletPalette, palette)
        .environment(\.colorScheme, colorScheme)
    }
}

/// 支持非激活面板单次点击即触发 SwiftUI 按钮的 HostingView
private final class FirstMouseHostingView<Content: View>: NSHostingView<Content> {
    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }
}

/// 不抢占键盘焦点的悬浮下拉面板（确保主输入框持续输入的同时流畅浏览和点选列表）
private final class WalletNonActivatingDropdownPanel: NSPanel {
    override var canBecomeKey: Bool { false }
    override var canBecomeMain: Bool { false }

    init() {
        super.init(
            contentRect: .zero,
            styleMask: [.borderless, .nonactivatingPanel],
            backing: .buffered,
            defer: true
        )
        isOpaque = false
        backgroundColor = .clear
        hasShadow = true
        level = .popUpMenu
        collectionBehavior = [.transient, .ignoresCycle]
        hidesOnDeactivate = true
    }
}

/// 将非抢焦点下拉面板锚定在输入框正下方（底部空间不足时自动翻至上方）
private struct WalletNonActivatingDropdownAnchor<PanelContent: View>: NSViewRepresentable {
    let isPresented: Bool
    let itemCount: Int
    let palette: WalletPalette
    let colorScheme: ColorScheme
    let onAnchorWillClick: () -> Void
    let onAnchorMouseDown: () -> Void
    let onDismiss: () -> Void
    @ViewBuilder let content: () -> PanelContent

    func makeCoordinator() -> Coordinator {
        Coordinator(
            onAnchorWillClick: onAnchorWillClick,
            onAnchorMouseDown: onAnchorMouseDown,
            onDismiss: onDismiss
        )
    }

    func makeNSView(context: Context) -> NSView {
        let view = NSView(frame: .zero)
        context.coordinator.anchorView = view
        return view
    }

    func updateNSView(_ nsView: NSView, context: Context) {
        context.coordinator.anchorView = nsView
        context.coordinator.onAnchorWillClick = onAnchorWillClick
        context.coordinator.onAnchorMouseDown = onAnchorMouseDown
        context.coordinator.onDismiss = onDismiss

        if isPresented && itemCount > 0 {
            context.coordinator.showOrUpdate(
                content: content(),
                itemCount: itemCount,
                colorScheme: colorScheme
            )
        } else {
            context.coordinator.hide()
        }
    }

    static func dismantleNSView(_ nsView: NSView, coordinator: Coordinator) {
        coordinator.teardown()
    }

    final class Coordinator {
        weak var anchorView: NSView?
        var onAnchorWillClick: () -> Void
        var onAnchorMouseDown: () -> Void
        var onDismiss: () -> Void

        private var panel: WalletNonActivatingDropdownPanel?
        private var hostingView: FirstMouseHostingView<PanelContent>?
        private var localClickMonitor: Any?
        private var windowObservers: [NSObjectProtocol] = []
        private var currentItemCount: Int = 0

        init(
            onAnchorWillClick: @escaping () -> Void,
            onAnchorMouseDown: @escaping () -> Void,
            onDismiss: @escaping () -> Void
        ) {
            self.onAnchorWillClick = onAnchorWillClick
            self.onAnchorMouseDown = onAnchorMouseDown
            self.onDismiss = onDismiss
        }

        deinit {
            teardown()
        }

        func showOrUpdate(content: PanelContent, itemCount: Int, colorScheme: ColorScheme) {
            guard let anchorView, let parentWindow = anchorView.window else { return }
            currentItemCount = itemCount

            let panel = self.panel ?? WalletNonActivatingDropdownPanel()
            self.panel = panel
            panel.appearance = NSAppearance(named: colorScheme == .dark ? .darkAqua : .aqua)

            if let hostingView {
                hostingView.rootView = content
            } else {
                let hosting = FirstMouseHostingView(rootView: content)
                hosting.translatesAutoresizingMaskIntoConstraints = true
                panel.contentView = hosting
                self.hostingView = hosting
            }

            repositionPanel(panel, relativeTo: anchorView, in: parentWindow, itemCount: itemCount)

            if panel.parent !== parentWindow {
                panel.parent?.removeChildWindow(panel)
                parentWindow.addChildWindow(panel, ordered: .above)
            }
            if !panel.isVisible {
                panel.orderFront(nil)
            }

            installMonitorsIfNeeded(parentWindow: parentWindow)
        }

        func hide() {
            if let panel {
                panel.parent?.removeChildWindow(panel)
                panel.orderOut(nil)
            }
            removeWindowObservers()
            installAnchorClickMonitorIfNeeded()
        }

        func teardown() {
            hide()
            if let monitor = localClickMonitor {
                NSEvent.removeMonitor(monitor)
                localClickMonitor = nil
            }
            hostingView = nil
            panel = nil
        }

        private func repositionPanel(
            _ panel: NSPanel,
            relativeTo anchorView: NSView,
            in parentWindow: NSWindow,
            itemCount: Int
        ) {
            let anchorInWindow = anchorView.convert(anchorView.bounds, to: nil)
            let anchorOnScreen = parentWindow.convertToScreen(anchorInWindow)
            let panelWidth = max(anchorOnScreen.width, 240)
            let desiredHeight = min(CGFloat(itemCount) * 32 + 14, 256)
            let gap: CGFloat = 4

            let visibleFrame = parentWindow.screen?.visibleFrame ?? NSScreen.main?.visibleFrame
            let availableBelow = visibleFrame.map { anchorOnScreen.minY - gap - $0.minY } ?? desiredHeight
            let availableAbove = visibleFrame.map { $0.maxY - (anchorOnScreen.maxY + gap) } ?? desiredHeight

            let originY: CGFloat
            let finalHeight: CGFloat
            if availableBelow >= desiredHeight || availableBelow >= availableAbove {
                finalHeight = max(46, min(desiredHeight, availableBelow))
                originY = anchorOnScreen.minY - gap - finalHeight
            } else {
                finalHeight = max(46, min(desiredHeight, availableAbove))
                originY = anchorOnScreen.maxY + gap
            }

            var originX = anchorOnScreen.minX
            if let visibleFrame {
                originX = min(max(originX, visibleFrame.minX + 8), visibleFrame.maxX - panelWidth - 8)
            }

            let frame = NSRect(x: originX, y: originY, width: panelWidth, height: finalHeight)
            panel.setFrame(frame, display: true)
            hostingView?.frame = NSRect(origin: .zero, size: frame.size)
        }

        private func installMonitorsIfNeeded(parentWindow: NSWindow) {
            installAnchorClickMonitorIfNeeded()
            guard windowObservers.isEmpty else { return }
            let center = NotificationCenter.default
            let moveObserver = center.addObserver(
                forName: NSWindow.didMoveNotification,
                object: parentWindow,
                queue: .main
            ) { [weak self] _ in
                guard let self, let panel = self.panel, panel.isVisible,
                      let anchorView = self.anchorView, let parent = anchorView.window else { return }
                self.repositionPanel(panel, relativeTo: anchorView, in: parent, itemCount: self.currentItemCount)
            }
            let resizeObserver = center.addObserver(
                forName: NSWindow.didResizeNotification,
                object: parentWindow,
                queue: .main
            ) { [weak self] _ in
                guard let self, let panel = self.panel, panel.isVisible,
                      let anchorView = self.anchorView, let parent = anchorView.window else { return }
                self.repositionPanel(panel, relativeTo: anchorView, in: parent, itemCount: self.currentItemCount)
            }
            let resignObserver = center.addObserver(
                forName: NSWindow.didResignKeyNotification,
                object: parentWindow,
                queue: .main
            ) { [weak self] _ in
                self?.onDismiss()
            }
            windowObservers = [moveObserver, resizeObserver, resignObserver]
        }

        private func installAnchorClickMonitorIfNeeded() {
            guard localClickMonitor == nil else { return }
            localClickMonitor = NSEvent.addLocalMonitorForEvents(matching: [.leftMouseDown, .rightMouseDown, .scrollWheel]) { [weak self] event in
                guard let self else { return event }
                if let panel = self.panel, panel.isVisible {
                    if event.window === panel {
                        return event
                    }
                    if event.type == .scrollWheel {
                        DispatchQueue.main.async { self.onDismiss() }
                        return event
                    }
                    if let anchorView = self.anchorView,
                       event.window === anchorView.window {
                        let localPoint = anchorView.convert(event.locationInWindow, from: nil)
                        if anchorView.bounds.contains(localPoint) {
                            return event
                        }
                    }
                    DispatchQueue.main.async { self.onDismiss() }
                } else if event.type == .leftMouseDown,
                          let anchorView = self.anchorView,
                          event.window === anchorView.window {
                    let localPoint = anchorView.convert(event.locationInWindow, from: nil)
                    // 仅点击输入框文本区域时重新展开（排除右侧切换按钮区域）
                    if localPoint.x >= 0 && localPoint.x < anchorView.bounds.width - 30 &&
                       anchorView.bounds.contains(localPoint) {
                        self.onAnchorWillClick()
                        DispatchQueue.main.async { self.onAnchorMouseDown() }
                    }
                }
                return event
            }
        }

        private func removeWindowObservers() {
            let center = NotificationCenter.default
            windowObservers.forEach { center.removeObserver($0) }
            windowObservers = []
        }
    }
}

private struct OptionalDatePickerRow: View {
    let title: LocalizedStringKey
    @Binding var date: Date?
    @Environment(\.walletPalette) private var palette

    var body: some View {
        WalletFormField(title: title) {
            HStack(spacing: 8) {
                if date == nil {
                    Button {
                        date = Date()
                    } label: {
                        Label("选择日期", systemImage: "calendar.badge.plus")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(palette.selection, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .buttonStyle(.plain)
                } else {
                    WalletDatePickerButton(
                        date: Binding(get: { date ?? Date() }, set: { date = $0 }),
                        showStepButtons: false
                    )
                    Button {
                        date = nil
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("清除日期")
                }
                Spacer(minLength: 0)
            }
            .frame(height: 34)
        }
    }
}
