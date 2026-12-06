import SwiftUI
import PhotosUI
import UIKit
import Vision

struct CardEditView: View {
    @Environment(\.dismiss) private var dismiss

    var mode: String
    var cardToEdit: SharedCard?
    var initialCardCategory: String
    var existingCards: [SharedCard]
    var onSubmit: @MainActor (SharedCard) async throws -> Void

    // 表单状态
    @State private var didLoad = false
    @State private var cardCategory = "credit"
    @State private var country = ""
    @State private var bank = ""
    @State private var cardNumber = ""
    @State private var alias = ""
    @State private var level = ""
    @State private var type = ""
    @State private var limitText = ""
    @State private var cvv = ""
    @State private var valid = ""
    @State private var annualFeeText = ""
    @State private var isQualified = "2"
    @State private var isUltimateFreeFee = false
    @State private var nextAnnualFeeCollectionTime: Date?
    @State private var lastTime: Date?
    @State private var accountBillDate = ""
    @State private var dueDate = ""
    @State private var billingDaySpendingToNextBill = true
    @State private var isSharedLimit = true
    @State private var equity = ""
    @State private var remark = ""
    @State private var cardImages: [CardImageAsset] = []
    @State private var selectedPhotoItems: [PhotosPickerItem] = []
    @State private var scanPhotoItem: PhotosPickerItem?
    @State private var existingSharedCard: SharedCard?
    @State private var validationMessage = ""
    @State private var showValidationAlert = false
    @State private var showCameraScanner = false
    @State private var isScanningImage = false
    @State private var photoImportTask: Task<Void, Never>?
    @State private var saveTask: Task<Void, Never>?
    @State private var isSaving = false
    @State private var scanTask: Task<Void, Never>?
    @State private var viewSession: WalletSession?
    @State private var isActive = false
    @State private var feedbackTitle = ""
    @State private var feedbackMessage = ""
    @State private var showFeedbackAlert = false

    enum EditStep {
        case scanCamera
        case form
    }
    @State private var currentStep: EditStep = .form

    @State private var showNextFeeDatePicker = false
    @State private var showLastTimePicker = false

    @FocusState private var focusedField: Field?

    enum Field: Hashable {
        case cardNumber, alias, cvv, limit, annualFee, billDate, dueDate, equity, remark
    }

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
    let levels = CardLevelGroup.allValues
    let currencies = [
        "CNY", "CNH", "USD", "EUR", "GBP", "JPY", "HKD", "MOP", "TWD", "SGD",
        "AUD", "CAD", "CHF", "SEK", "DKK", "NOK", "NZD", "KRW", "THB", "MYR",
        "IDR", "VND", "PHP", "INR"
    ]

    private var countryOptions: [String] {
        mergedOptions(countries, existingCards.map(\.country))
    }

    private var bankOptions: [String] {
        mergedOptions(banks, existingCards.map(\.bank))
    }

    private var levelOptions: [String] {
        mergedOptions(levels, existingCards.compactMap(\.level))
    }

    private var currencyOptions: [String] {
        mergedOptions(
            currencies,
            existingCards.compactMap { $0.type?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
        )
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

    init(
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

    private var navigationTitleText: String {
        switch currentStep {
        case .scanCamera:
            return "相机拍照录入"
        case .form:
            return mode == "add" ? "新增\(cardCategory == "debit" ? "储蓄卡" : "信用卡")" : "编辑卡片"
        }
    }

    var body: some View {
        Group {
            switch currentStep {
            case .scanCamera:
                cameraScanLayoutView
            case .form:
                mainFormView
            }
        }
        .disabled(isSaving)
        .interactiveDismissDisabled(isSaving)
        .navigationTitle(navigationTitleText)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarLeading) {
                Button("取消") { dismiss() }.disabled(isSaving)
            }
            if currentStep == .form {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: saveCard) {
                        if isSaving { ProgressView().accessibilityLabel("保存") }
                        else { Text("保存").fontWeight(.semibold) }
                    }.disabled(isSaving)
                }
            }
        }
        .onAppear {
            isActive = true
            viewSession = SyncCoordinator.shared.currentSession
            if !didLoad {
                didLoad = true
                setupInitialValues()
            }
        }
        .onDisappear {
            isActive = false
            photoImportTask?.cancel(); scanTask?.cancel(); saveTask?.cancel()
            selectedPhotoItems = []; scanPhotoItem = nil
        }
        .onChange(of: selectedPhotoItems) { _, newItems in
            photoImportTask?.cancel()
            photoImportTask = Task { await importSelectedPhotos(newItems) }
        }
        .onChange(of: scanPhotoItem) { _, newItem in
            scanTask?.cancel()
            scanTask = Task { await scanSelectedPhoto(newItem) }
        }
        .sheet(isPresented: $showCameraScanner) {
            CameraImagePicker { image in
                handleScannedImage(image, source: "ios_camera_scan")
            }
            .ignoresSafeArea()
        }
        .alert("无法保存", isPresented: $showValidationAlert) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text(validationMessage)
        }
        .alert(feedbackTitle, isPresented: $showFeedbackAlert) {
            Button("知道了", role: .cancel) {}
        } message: {
            Text(feedbackMessage)
        }
    }

    private var mainFormView: some View {
        Form {
            // 卡类型切换
            cardCategorySection

            // 基础信息
            basicInfoSection

            // 财务信息（仅信用卡）
            if cardCategory != "debit" {
                financialInfoSection
            }

            // 账单信息（仅信用卡）
            if cardCategory != "debit" {
                billingSection
            }

            // 年费信息（仅信用卡）
            if cardCategory != "debit" {
                annualFeeSection
            }

            // 权益备注
            equityRemarkSection

            cardMediaSection
        }
        .formStyle(.grouped)
        .scrollContentBackground(.hidden)
        .background(Color(.systemGroupedBackground))
        .tint(.blue)
        .scrollDismissesKeyboard(.interactively)
    }

    // MARK: - 卡类型
    private var cardCategorySection: some View {
        Section {
            Picker("卡片类型", selection: $cardCategory) {
                Text("信用卡").tag("credit")
                Text("储蓄卡").tag("debit")
            }
            .pickerStyle(.segmented)
            .onChange(of: cardCategory) { _, newValue in
                if newValue != "debit", !isUltimateFreeFee, isQualified.isEmpty {
                    isQualified = "2"
                }
                checkExistingSharedLimit()
            }
        }
    }

    // MARK: - 相机扫描页面
    private var cameraScanLayoutView: some View {
        VStack(spacing: 24) {
            Spacer()
            
            VStack(spacing: 12) {
                Text("相机拍照录入")
                    .font(.system(.title2, weight: .bold))
                    .foregroundColor(.primary)
                Text("支持识别银行卡卡号及有效期")
                    .font(.system(size: 14))
                    .foregroundColor(.secondary)
            }
            
            Spacer()
            
            // 扫描框效果
            ZStack {
                RoundedRectangle(cornerRadius: 16)
                    .strokeBorder(
                        StyleGradient,
                        style: StrokeStyle(lineWidth: 3, lineCap: .round, dash: [40, 15])
                    )
                    .frame(width: 280, height: 180)
                    .background(Color.blue.opacity(0.03), in: RoundedRectangle(cornerRadius: 16))
                
                VStack(spacing: 12) {
                    Image(systemName: "camera.viewfinder")
                        .font(.system(size: 40))
                        .foregroundColor(.blue)
                    Text("请对齐银行卡正面进行扫描")
                        .font(.system(size: 12))
                        .foregroundColor(.secondary)
                }
            }
            
            Spacer()
            
            // 拍照识别与相册识别操作区
            VStack(spacing: 16) {
                HStack(spacing: 20) {
                    Button {
                        if UIImagePickerController.isSourceTypeAvailable(.camera) {
                            showCameraScanner = true
                        } else {
                            showFeedback(title: "无法打开相机", message: "当前环境没有可用相机。真机安装后可以直接拍照识别卡号和有效期。")
                        }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "camera.fill")
                            Text("拍照识别")
                        }
                        .font(.system(.body, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 24)
                        .padding(.vertical, 12)
                        .background(Color.blue, in: RoundedRectangle(cornerRadius: 20))
                    }
                    .buttonStyle(.plain)
                    
                    PhotosPicker(selection: $scanPhotoItem, matching: .images) {
                        HStack(spacing: 8) {
                            Image(systemName: "photo.on.rectangle.fill")
                            Text("相册识别")
                        }
                        .font(.system(.body, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 24)
                        .padding(.vertical, 12)
                        .background(Color.blue, in: RoundedRectangle(cornerRadius: 20))
                    }
                    .buttonStyle(.plain)
                }
                
                if isScanningImage {
                    HStack(spacing: 8) {
                        ProgressView()
                        Text("正在识别卡面文字…")
                            .font(.footnote)
                            .foregroundColor(.secondary)
                    }
                }
            }
            
            Spacer()
            
            // 底部自由切换行
            HStack(spacing: 28) {
                Button {
                    withAnimation { currentStep = .form }
                } label: {
                    Label("✍️ 手动录入", systemImage: "square.and.pencil")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.blue)
                }
                .buttonStyle(.plain)
            }
            .padding(.bottom, 32)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(.systemGroupedBackground))
    }
    
    private var StyleGradient: LinearGradient {
        LinearGradient(
            colors: [.blue, .blue.opacity(0.5), .blue],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    // MARK: - 基础信息
    private var basicInfoSection: some View {
        Section("基础信息") {
            EditableOptionField(
                title: "发卡国家",
                systemImage: "globe",
                placeholder: "搜索或输入国家/地区",
                text: $country,
                options: countryOptions,
                allowClearing: true
            )
            .onChange(of: country) { _, _ in
                checkExistingSharedLimit()
            }

            EditableOptionField(
                title: "发卡行",
                systemImage: "building.columns.fill",
                placeholder: "搜索或输入银行名称",
                text: $bank,
                options: bankOptions,
                allowClearing: true,
                showBankLogo: true,
                countryHint: country
            )
            .onChange(of: bank) { _, _ in
                checkExistingSharedLimit()
            }

            // 卡号
            HStack {
                Label("卡号", systemImage: "creditcard")
                TextField("请输入卡号", text: $cardNumber)
                    .keyboardType(.numberPad)
                    .focused($focusedField, equals: .cardNumber)
                    .multilineTextAlignment(.trailing)
                    .font(.system(.body, design: .monospaced))
                    .onChange(of: cardNumber) { _, newValue in
                        cardNumber = newValue.filter { $0.isNumber }
                    }
                
                if mode == "add" && cameraAvailable {
                    Button {
                        withAnimation { currentStep = .scanCamera }
                    } label: {
                        Image(systemName: "camera.viewfinder")
                            .foregroundColor(.blue)
                            .font(.system(size: 16, weight: .semibold))
                    }
                    .buttonStyle(.plain)
                    .padding(.leading, 8)
                }
            }

            // 别名
            HStack {
                Label("别名", systemImage: "tag.fill")
                TextField("如：招行大白金", text: $alias)
                    .focused($focusedField, equals: .alias)
                    .multilineTextAlignment(.trailing)
            }

            CardLevelPickerField(level: $level)

            EditableOptionField(
                title: "币种",
                systemImage: "dollarsign.circle.fill",
                placeholder: "留空或选择",
                text: $type,
                options: currencyOptions,
                uppercase: true,
                allowClearing: true,
                displayLabel: currencyDisplayLabel
            )
            .onChange(of: type) { _, _ in
                checkExistingSharedLimit()
            }
        }
    }

    // MARK: - 财务信息
    private var financialInfoSection: some View {
        Section("财务信息") {
            HStack {
                Label("授信额度", systemImage: "banknote.fill")
                TextField("0", text: $limitText)
                    .keyboardType(.decimalPad)
                    .focused($focusedField, equals: .limit)
                    .multilineTextAlignment(.trailing)
            }
            Toggle(isOn: $isSharedLimit) {
                Label("共享额度", systemImage: "arrow.triangle.2.circlepath")
            }
            .onChange(of: isSharedLimit) { _, _ in
                checkExistingSharedLimit()
            }
            if isSharedLimit, let existingSharedCard {
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: "link.circle.fill")
                        .foregroundColor(.green)
                    Text("已匹配同银行共享额度组：\(formatEditableAmount(existingSharedCard.limit)) \(type.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? (existingSharedCard.type ?? "") : type)")
                        .font(.footnote)
                        .foregroundColor(.secondary)
                }
            }
        }
    }

    // MARK: - 账单信息
    private var billingSection: some View {
        Section("账单信息") {
            HStack {
                Label("账单日", systemImage: "calendar")
                TextField("如：10（号）", text: $accountBillDate)
                    .keyboardType(.numberPad)
                    .focused($focusedField, equals: .billDate)
                    .multilineTextAlignment(.trailing)
                    .onChange(of: accountBillDate) { _, v in
                        if let n = Int(v), n > 31 { accountBillDate = "31" }
                    }
            }
            HStack {
                Label("还款日", systemImage: "calendar.badge.checkmark")
                TextField("如：28（号）", text: $dueDate)
                    .keyboardType(.numberPad)
                    .focused($focusedField, equals: .dueDate)
                    .multilineTextAlignment(.trailing)
                    .onChange(of: dueDate) { _, v in
                        if let n = Int(v), n > 31 { dueDate = "31" }
                    }
            }
            Toggle(isOn: $billingDaySpendingToNextBill) {
                Label("账单日消费计入下期", systemImage: "arrow.forward.circle.fill")
            }
            if !accountBillDate.isEmpty && !dueDate.isEmpty {
                let days = DateCalculator.calculateInterestFreePeriod(
                    accountBillDate: accountBillDate, dueDate: dueDate,
                    billingDayToNextBill: billingDaySpendingToNextBill)
                HStack {
                    Label("最长免息期", systemImage: "clock.fill")
                    Spacer()
                    Text("\(days) 天")
                        .foregroundColor(.blue)
                        .fontWeight(.semibold)
                }
            }
        }
    }

    // MARK: - 年费信息
    private var annualFeeSection: some View {
        Section("年费信息") {
            HStack {
                Label("年费金额", systemImage: "dollarsign.circle")
                TextField("0", text: $annualFeeText)
                    .keyboardType(.decimalPad)
                    .focused($focusedField, equals: .annualFee)
                    .multilineTextAlignment(.trailing)
            }
            if !isUltimateFreeFee {
                Picker(selection: $isQualified) {
                    Text("未达标").tag("2")
                    Text("已达标").tag("1")
                } label: {
                    Label("年费达标状态", systemImage: "checkmark.seal.fill")
                }
                // 下次收费时间
                HStack {
                    Label("下次收费时间", systemImage: "clock.badge.exclamationmark.fill")
                    Spacer()
                    if let date = nextAnnualFeeCollectionTime {
                        Text(date.formatted(date: .abbreviated, time: .omitted))
                            .foregroundColor(.secondary)
                    } else {
                        Text("未设置").foregroundColor(.secondary)
                    }
                }
                .contentShape(Rectangle())
                .onTapGesture { showNextFeeDatePicker = true }
                .sheet(isPresented: $showNextFeeDatePicker) {
                    DatePickerSheet(title: "下次年费收取时间", date: $nextAnnualFeeCollectionTime)
                }
            }
            Toggle(isOn: $isUltimateFreeFee) {
                Label("终免年费", systemImage: "infinity.circle.fill")
            }
            .onChange(of: isUltimateFreeFee) { _, v in if v { isQualified = "3" } else { isQualified = "2" } }
            // 上次提额时间
            HStack {
                Label("上次提额时间", systemImage: "chart.line.uptrend.xyaxis")
                Spacer()
                if let date = lastTime {
                    Text(date.formatted(date: .abbreviated, time: .omitted))
                        .foregroundColor(.secondary)
                } else {
                    Text("未设置").foregroundColor(.secondary)
                }
            }
            .contentShape(Rectangle())
            .onTapGesture { showLastTimePicker = true }
            .sheet(isPresented: $showLastTimePicker) {
                DatePickerSheet(title: "上次提额时间", date: $lastTime)
            }
        }
    }

    // MARK: - CVV / 有效期 / 权益备注
    private var equityRemarkSection: some View {
        Section("安全 & 附加信息") {
            HStack {
                Label("CVV", systemImage: "lock.shield.fill")
                TextField("•••", text: $cvv)
                    .keyboardType(.numberPad)
                    .focused($focusedField, equals: .cvv)
                    .multilineTextAlignment(.trailing)
            }
            // 有效期
            HStack {
                Label("有效期 (MM/YY)", systemImage: "calendar.badge.clock")
                TextField("如：08/28", text: $valid)
                    .multilineTextAlignment(.trailing)
                    .onChange(of: valid) { _, v in
                        let digits = v.filter { $0.isNumber }
                        if digits.count >= 4 {
                            let month = String(digits.prefix(2))
                            let year = String(digits.dropFirst(2).prefix(2))
                            valid = "\(month)/\(year)"
                        }
                    }
            }
            HStack {
                Label("权益描述", systemImage: "star.fill")
                TextField("如：免费机场贵宾厅…", text: $equity, axis: .vertical)
                    .focused($focusedField, equals: .equity)
                    .lineLimit(3...6)
            }
            HStack {
                Label("备注", systemImage: "note.text")
                TextField("备注信息…", text: $remark, axis: .vertical)
                    .focused($focusedField, equals: .remark)
                    .lineLimit(2...4)
            }
        }
    }

    private var cardMediaSection: some View {
        Section("卡片媒体文件") {
            PhotosPicker(
                selection: $selectedPhotoItems,
                maxSelectionCount: 8,
                matching: .images
            ) {
                Label("添加卡片图片", systemImage: "photo.badge.plus")
            }

            if cardImages.isEmpty {
                Text("暂无卡片图片。添加后会随云同步带到其它设备。")
                    .font(.footnote)
                    .foregroundColor(.secondary)
            } else {
                Text("共 \(cardImages.count) 张图片 · 附件总大小 \(CardImageSizing.formattedSize(cardImages.reduce(0) { $0 + CardImageSizing.byteCount($1) }))")
                    .font(.footnote)
                    .foregroundColor(.secondary)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(cardImages) { image in
                            VStack(alignment: .leading, spacing: 6) {
                                CachedCardThumbnailView(asset: image, width: 150, height: 96)

                                HStack(spacing: 8) {
                                    Text(image.name.isEmpty ? image.source : image.name)
                                        .font(.caption)
                                        .foregroundColor(.secondary)
                                        .lineLimit(1)
                                    Spacer()
                                    Button(role: .destructive) {
                                        cardImages.removeAll { $0.id == image.id }
                                    } label: {
                                        Image(systemName: "trash")
                                    }
                                    .buttonStyle(.borderless)
                                }
                                .frame(width: 150)

                                Text("上传时间 \(CardImageSizing.formattedUploadTime(image.createdAt))")
                                    .font(.caption2)
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                                Text("文件大小 \(CardImageSizing.formattedSize(CardImageSizing.byteCount(image)))")
                                    .font(.caption2)
                                    .foregroundColor(.secondary)
                            }
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
    }

    // MARK: - Save
    private func saveCard() {
        guard !isSaving, isActive, viewSession?.isValid == true else { return }
        let cleanCountry = country.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBank = bank.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanNumber = cardNumber.filter { $0.isNumber }
        let cleanValid = DataMigrationManager.convertValidToMMYY(valid.isEmpty ? nil : valid)
        let cleanType = type.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()

        if cleanCountry.isEmpty {
            showValidation("请选择或输入发卡国家")
            return
        }
        if cleanBank.isEmpty {
            showValidation("请选择或输入发卡银行")
            return
        }
        if cleanNumber.isEmpty {
            focusedField = .cardNumber
            showValidation("请输入银行卡号")
            return
        }
        if cleanNumber.count < 13 || cleanNumber.count > 20 {
            focusedField = .cardNumber
            showValidation("卡号长度需为 13-20 位")
            return
        }
        if !isValidExpiry(cleanValid) {
            showValidation("请输入有效期，格式为 MM/YY")
            return
        }
        if !cvv.isEmpty && cvv.range(of: "^\\d{3,4}$", options: .regularExpression) == nil {
            focusedField = .cvv
            showValidation("CVV 需要是 3-4 位数字")
            return
        }
        if cardCategory != "debit", !limitText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, parseAmount(limitText) == nil {
            focusedField = .limit
            showValidation("请输入正确的额度")
            return
        }
        if cardCategory != "debit", !annualFeeText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, parseAmount(annualFeeText) == nil {
            focusedField = .annualFee
            showValidation("请输入正确的年费金额")
            return
        }

        let isDebitCard = cardCategory == "debit"
        let limit = isDebitCard ? 0 : (parseAmount(limitText) ?? 0)
        let annualFee = isDebitCard ? 0 : (parseAmount(annualFeeText) ?? 0)
        let newCard = SharedCard(
            id: cardToEdit?.id ?? UUID().uuidString,
            cardCategory: cardCategory,
            country: cleanCountry,
            bank: cleanBank,
            cardNumber: cleanNumber,
            alias: alias.trimmedNilIfEmpty,
            level: level.trimmedNilIfEmpty,
            type: cleanType,
            limit: limit,
            cvv: cvv.trimmedNilIfEmpty,
            valid: cleanValid,
            annualFee: annualFee,
            isQualified: isDebitCard ? "" : (isUltimateFreeFee ? "3" : isQualified),
            nextAnnualFeeCollectionTime: isDebitCard || isUltimateFreeFee ? nil : nextAnnualFeeCollectionTime.map { $0.timeIntervalSince1970 * 1000 },
            lastTime: isDebitCard ? nil : lastTime.map { $0.timeIntervalSince1970 * 1000 },
            accountBillDate: isDebitCard ? nil : accountBillDate.trimmedNilIfEmpty,
            dueDate: isDebitCard ? nil : dueDate.trimmedNilIfEmpty,
            billingDaySpendingToNextBill: billingDaySpendingToNextBill,
            equity: equity.trimmedNilIfEmpty,
            remark: remark.trimmedNilIfEmpty,
            lastModifyTime: DataMigrationManager.currentTimestampMilliseconds(),
            isSharedLimit: isDebitCard ? false : isSharedLimit,
            isFavorite: cardToEdit?.isFavorite ?? false,
            cardImages: cardImages,
            extraFields: cardToEdit?.extraFields ?? [:]
        )
        isSaving = true
        let token = viewSession
        saveTask = Task {
            defer { isSaving = false }
            do {
                guard let token, token.isValid, isActive, !Task.isCancelled else { throw CancellationError() }
                try await WalletSession.$current.withValue(token) { try await onSubmit(newCard) }
                guard isActive, viewSession?.isValid == true, !Task.isCancelled else { return }
                dismiss()
            } catch is CancellationError { }
            catch {
                guard isActive, viewSession?.isValid == true else { return }
                showValidation("未能保存卡片，请重试；已有数据没有被更改")
            }
        }
    }

    private func showValidation(_ message: String) {
        validationMessage = message
        showValidationAlert = true
    }

    private func checkExistingSharedLimit() {
        guard cardCategory != "debit", isSharedLimit else {
            existingSharedCard = nil
            return
        }

        let cleanCountry = country.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBank = bank.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanType = type.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !cleanBank.isEmpty else {
            existingSharedCard = nil
            return
        }

        let match = existingCards.first { item in
            let itemType = (item.type ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            return item.id != cardToEdit?.id &&
                item.cardCategory != "debit" &&
                item.country == cleanCountry &&
                itemType == cleanType &&
                item.isSharedLimit &&
                BankNameNormalizer.namesReferToSameBank(item.bank, cleanBank)
        }

        existingSharedCard = match
        if mode == "add", let match {
            limitText = formatEditableAmount(match.limit)
            if cleanType.isEmpty {
                type = match.type ?? ""
            }
        }
    }

    private func parseAmount(_ input: String) -> Double? {
        let cleaned = input
            .replacingOccurrences(of: ",", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty, let value = Double(cleaned), value >= 0 else { return nil }
        return value
    }

    private func formatEditableAmount(_ value: Double?) -> String {
        guard let value, value.isFinite, value > 0 else { return "" }
        if value.rounded(.towardZero) == value, value >= Double(Int64.min), value < Double(Int64.max) {
            return String(Int64(value))
        }
        return String(value)
    }

    private func isValidExpiry(_ input: String) -> Bool {
        guard input.range(of: "^\\d{2}/\\d{2}$", options: .regularExpression) != nil,
              let month = Int(input.prefix(2)) else {
            return false
        }
        return (1...12).contains(month)
    }

    private func importSelectedPhotos(_ items: [PhotosPickerItem]) async {
        guard !items.isEmpty else { return }
        guard CardImagePolicy.canAppend(existing: cardImages.count, incoming: items.count) else {
            showImageImportError(); selectedPhotoItems = []; return
        }
        var imported: [CardImageAsset] = []
        for (index, item) in items.enumerated() {
            guard let data = try? await item.loadTransferable(type: Data.self),
                  let payload = normalizedImagePayload(from: data) else { continue }
            guard !Task.isCancelled, isActive, viewSession?.isValid == true else { return }
            imported.append(CardImageAsset(
                mimeType: payload.mimeType,
                data: "data:\(payload.mimeType);base64,\(payload.data.base64EncodedString())",
                source: "ios_upload",
                name: "card_image_\(cardImages.count + index + 1).jpg"
            ))
        }
        guard !Task.isCancelled, isActive, viewSession?.isValid == true else { return }
        if CardImagePolicy.canAppend(existing: cardImages.count, incoming: imported.count) {
            cardImages.append(contentsOf: imported)
        }
        if imported.count != items.count { showImageImportError() }
        selectedPhotoItems = []
    }

    private func showImageImportError() {
        feedbackTitle = NSLocalizedString("图片未能添加", comment: "")
        feedbackMessage = NSLocalizedString("每张卡最多20张图片，单张原图不超过10MB；图片会压缩保存。原有图片不受影响。", comment: "")
        showFeedbackAlert = true
    }

    private func normalizedImagePayload(from data: Data) -> (data: Data, mimeType: String)? {
        guard let jpeg = CardImagePolicy.jpeg(from: data) else { return nil }
        return (jpeg, "image/jpeg")
    }

    private func scanSelectedPhoto(_ item: PhotosPickerItem?) async {
        guard let item else { return }
        defer { scanPhotoItem = nil }
        guard let data = try? await item.loadTransferable(type: Data.self),
              let image = UIImage(data: data) else {
            showFeedback(title: "识别失败", message: "无法读取这张图片，请换一张更清晰的卡面照片。")
            return
        }
        guard isActive, viewSession?.isValid == true, !Task.isCancelled else { return }
        handleScannedImage(image, source: "ios_photo_scan")
    }

    private func handleScannedImage(_ image: UIImage, source: String) {
        guard !isScanningImage, isActive, viewSession?.isValid == true else { return }
        isScanningImage = true
        scanTask?.cancel()
        scanTask = Task {
            let result = await CardImageTextScanner.recognize(
                image: image,
                countries: countryOptions,
                banks: bankOptions,
                levels: levelOptions
            )
            guard isActive, viewSession?.isValid == true, !Task.isCancelled else { return }
            let imageAsset = makeImageAsset(from: image, source: source)
            await MainActor.run {
                applyScanResult(result, imageAsset: imageAsset)
                isScanningImage = false
            }
        }
    }

    private func makeImageAsset(from image: UIImage, source: String) -> CardImageAsset? {
        guard let data = image.jpegData(compressionQuality: 0.92),
              let payload = normalizedImagePayload(from: data) else { return nil }
        return CardImageAsset(
            mimeType: payload.mimeType,
            data: "data:\(payload.mimeType);base64,\(payload.data.base64EncodedString())",
            source: source,
            name: "\(source)_\(cardImages.count + 1).jpg"
        )
    }

    private func applyScanResult(_ result: CardScanResult, imageAsset: CardImageAsset?) {
        var changedFields: [String] = []

        guard isActive, viewSession?.isValid == true, !Task.isCancelled else { return }
        if let imageAsset, CardImagePolicy.canAppend(existing: cardImages.count, incoming: 1) {
            cardImages.append(imageAsset)
        } else { showImageImportError() }
        if let cardNumber = result.cardNumber, self.cardNumber.isEmpty {
            self.cardNumber = cardNumber
            changedFields.append("卡号")
        }
        if let expiry = result.expiry, valid.isEmpty {
            valid = expiry
            changedFields.append("有效期")
        }
        if let matchedBank = result.bank, bank.isEmpty {
            bank = matchedBank
            changedFields.append("发卡行")
        }
        if let matchedCountry = result.country, country.isEmpty {
            country = matchedCountry
            changedFields.append("发卡国家")
        }
        if let matchedLevel = result.level, level.isEmpty {
            level = CardLevelGroup.normalize(matchedLevel)
            changedFields.append("卡级别")
        }

        checkExistingSharedLimit()

        let message: String
        if changedFields.isEmpty {
            message = "没有识别到可自动填写的卡号或有效期。图片已添加到卡片媒体文件，可手动核对后保存。"
        } else {
            message = "已填入：\(changedFields.joined(separator: "、"))。请在保存前核对卡号、有效期和银行名称。"
        }
        showFeedback(title: "识别完成", message: message)
        withAnimation {
            currentStep = .form
        }
    }

    private var cameraAvailable: Bool {
        UIImagePickerController.isSourceTypeAvailable(.camera)
    }

    private func showFeedback(title: String, message: String) {
        feedbackTitle = title
        feedbackMessage = message
        showFeedbackAlert = true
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

    // MARK: - Setup
    private func setupInitialValues() {
        if mode == "add" && currentStep == .form {
            currentStep = cameraAvailable ? .scanCamera : .form
        }
        
        if let card = cardToEdit {
            cardCategory = card.cardCategory
            country = card.country
            bank = card.bank
            cardNumber = card.cardNumber
            alias = card.alias ?? ""
            level = CardLevelGroup.normalize(card.level ?? "")
            type = card.type ?? ""
            limitText = formatEditableAmount(card.limit)
            cvv = card.cvv ?? ""
            valid = card.valid ?? ""
            annualFeeText = formatEditableAmount(card.annualFee)
            let rawQualified = card.isQualified ?? ""
            isUltimateFreeFee = rawQualified == "3"
            isQualified = rawQualified.isEmpty ? (card.cardCategory == "debit" ? "" : "2") : rawQualified
            nextAnnualFeeCollectionTime = DataMigrationManager.date(fromTimestamp: card.nextAnnualFeeCollectionTime)
            lastTime = DataMigrationManager.date(fromTimestamp: card.lastTime)
            accountBillDate = card.accountBillDate ?? ""
            dueDate = card.dueDate ?? ""
            billingDaySpendingToNextBill = card.billingDaySpendingToNextBill
            isSharedLimit = card.isSharedLimit
            equity = card.equity ?? ""
            remark = card.remark ?? ""
            cardImages = card.cardImages
        } else {
            cardCategory = initialCardCategory == "debit" ? "debit" : "credit"
            country = ""
            type = ""
            isQualified = cardCategory == "debit" ? "" : "2"
            billingDaySpendingToNextBill = true
            isSharedLimit = true
            cardImages = []
        }
        checkExistingSharedLimit()
    }
}

// MARK: - 日期选择 Sheet
private struct DatePickerSheet: View {
    let title: String
    @Binding var date: Date?
    @Environment(\.dismiss) private var dismiss
    @State private var selectedDate = Date()

    var body: some View {
        NavigationStack {
            VStack {
                DatePicker("", selection: $selectedDate, displayedComponents: .date)
                    .datePickerStyle(.graphical)
                    .padding()
                Spacer()
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("清除") { date = nil; dismiss() }
                        .foregroundColor(.red)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("确认") { date = selectedDate; dismiss() }
                        .fontWeight(.semibold)
                }
            }
        }
        .presentationDetents([.medium])
        .onAppear { selectedDate = date ?? Date() }
    }
}

private struct CameraImagePicker: UIViewControllerRepresentable {
    var onImagePicked: (UIImage) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.cameraCaptureMode = .photo
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    func makeCoordinator() -> Coordinator {
        Coordinator(onImagePicked: onImagePicked, dismiss: dismiss)
    }

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let onImagePicked: (UIImage) -> Void
        let dismiss: DismissAction

        init(onImagePicked: @escaping (UIImage) -> Void, dismiss: DismissAction) {
            self.onImagePicked = onImagePicked
            self.dismiss = dismiss
        }

        func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            if let image = info[.originalImage] as? UIImage {
                onImagePicked(image)
            }
            dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            dismiss()
        }
    }
}

private struct CardScanResult {
    var cardNumber: String?
    var expiry: String?
    var bank: String?
    var country: String?
    var level: String?
}

private enum CardImageTextScanner {
    static func recognize(
        image: UIImage,
        countries: [String],
        banks: [String],
        levels: [String]
    ) async -> CardScanResult {
        guard let cgImage = image.cgImage else { return CardScanResult() }

        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = false
        request.recognitionLanguages = ["zh-Hans", "zh-Hant", "en-US"]

        let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
        do {
            try handler.perform([request])
        } catch {
            return CardScanResult()
        }

        let lines = (request.results ?? [])
            .compactMap { $0.topCandidates(1).first?.string.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        return CardScanResult(
            cardNumber: extractCardNumber(from: lines),
            expiry: extractExpiry(from: lines),
            bank: firstContainedOption(in: lines, options: banks),
            country: firstContainedOption(in: lines, options: countries),
            level: firstContainedOption(in: lines, options: levels) ?? inferredLevel(from: lines)
        )
    }

    private static func extractCardNumber(from lines: [String]) -> String? {
        let joined = lines.joined(separator: " ")
        let candidates = regexMatches(pattern: "(?:\\d[\\s-]?){13,20}", in: joined)
            .map { $0.filter(\.isNumber) }
            .filter { (13...20).contains($0.count) }
        if let valid = candidates.first(where: luhnValid) {
            return valid
        }
        return candidates.max { $0.count < $1.count }
    }

    private static func extractExpiry(from lines: [String]) -> String? {
        let joined = lines.joined(separator: " ")
        let candidates = regexMatches(pattern: "(0[1-9]|1[0-2])\\s*[/\\-]\\s*(\\d{4}|\\d{2})", in: joined)
        for candidate in candidates {
            let digits = candidate.filter(\.isNumber)
            if digits.count == 4 {
                return "\(digits.prefix(2))/\(digits.suffix(2))"
            }
            if digits.count == 6 {
                return "\(digits.prefix(2))/\(digits.suffix(2))"
            }
        }
        return nil
    }

    private static func firstContainedOption(in lines: [String], options: [String]) -> String? {
        let haystack = lines.joined(separator: " ")
        return options.first { option in
            haystack.localizedCaseInsensitiveContains(option)
        }
    }

    private static func inferredLevel(from lines: [String]) -> String? {
        let haystack = lines.joined(separator: " ").lowercased()
        if haystack.contains("visa") { return "VISA" }
        if haystack.contains("mastercard") || haystack.contains("master card") { return "MasterCard" }
        if haystack.contains("unionpay") || haystack.contains("银联") { return "银联" }
        if haystack.contains("jcb") { return "JCB" }
        if haystack.contains("american express") || haystack.contains("amex") { return "AE" }
        return nil
    }

    private static func regexMatches(pattern: String, in text: String) -> [String] {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return []
        }
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        return regex.matches(in: text, range: range).compactMap { match in
            guard let matchRange = Range(match.range, in: text) else { return nil }
            return String(text[matchRange])
        }
    }

    private static func luhnValid(_ number: String) -> Bool {
        let digits = number.compactMap { Int(String($0)) }
        guard digits.count == number.count, digits.count >= 13 else { return false }
        let sum = digits.reversed().enumerated().reduce(0) { partial, item in
            let (offset, digit) = item
            if offset.isMultiple(of: 2) {
                return partial + digit
            }
            let doubled = digit * 2
            return partial + (doubled > 9 ? doubled - 9 : doubled)
        }
        return sum.isMultiple(of: 10)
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
            return cleaned.replacingOccurrences(
                of: "^Master[Cc]ard-",
                with: "万事达-",
                options: .regularExpression
            )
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

private struct CardLevelPickerField: View {
    @Binding var level: String

    private var selection: (brand: String, level: String)? {
        CardLevelGroup.selection(for: level)
    }

    private var selectedGroup: CardLevelGroup? {
        CardLevelGroup.all.first { $0.brand == selection?.brand }
    }

    private var brandBinding: Binding<String> {
        Binding(
            get: { selection?.brand ?? "" },
            set: { brand in
                guard let group = CardLevelGroup.all.first(where: { $0.brand == brand }) else {
                    level = ""
                    return
                }
                let selectedLevel = selection?.level
                let nextLevel = selectedLevel.flatMap { group.levels.contains($0) ? $0 : nil }
                    ?? group.levels.first
                    ?? ""
                level = nextLevel.isEmpty ? "" : "\(brand)-\(nextLevel)"
            }
        )
    }

    private var levelBinding: Binding<String> {
        Binding(
            get: { selection?.level ?? "" },
            set: { selectedLevel in
                guard let brand = selection?.brand, !selectedLevel.isEmpty else { return }
                level = "\(brand)-\(selectedLevel)"
            }
        )
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Label("卡级别", systemImage: "crown.fill")
                Spacer()
                Picker("卡组织", selection: brandBinding) {
                    Text("卡组织").tag("")
                    ForEach(CardLevelGroup.all, id: \.brand) { group in
                        Text(group.brand).tag(group.brand)
                    }
                }
                .labelsHidden()
                .pickerStyle(.menu)

                Picker("等级", selection: levelBinding) {
                    Text("等级").tag("")
                    ForEach(selectedGroup?.levels ?? [], id: \.self) { option in
                        Text(option).tag(option)
                    }
                }
                .labelsHidden()
                .pickerStyle(.menu)
                .disabled(selectedGroup == nil)
            }

            HStack {
                Spacer()
                Text(level.isEmpty ? "预览：—" : "预览：\(level)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
    }
}

/// 下拉输入匹配与新建规则（与 Web 端 el-select filterable allow-create 对齐，供组件与回归测试共用）
enum WalletEditableOptionLogic {
    static func normalizedInput(_ text: String, uppercase: Bool) -> String {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return uppercase ? trimmed.uppercased() : trimmed
    }

    static func filteredOptions(
        input: String,
        options: [String],
        isFiltering: Bool,
        uppercase: Bool = false,
        displayLabel: (String) -> String = { $0 }
    ) -> [String] {
        let normalized = normalizedInput(input, uppercase: uppercase)
        guard isFiltering, !normalized.isEmpty else { return options }
        return options.filter { option in
            option.localizedCaseInsensitiveContains(normalized) ||
                displayLabel(option).localizedCaseInsensitiveContains(normalized)
        }
    }

    static func canCreateCustom(
        input: String,
        options: [String],
        isFiltering: Bool,
        uppercase: Bool = false
    ) -> Bool {
        let normalized = normalizedInput(input, uppercase: uppercase)
        return isFiltering &&
            !normalized.isEmpty &&
            !options.contains { $0.caseInsensitiveCompare(normalized) == .orderedSame }
    }

    static func committedValue(
        input: String,
        options: [String],
        isFiltering: Bool,
        uppercase: Bool = false,
        displayLabel: (String) -> String = { $0 }
    ) -> String? {
        let normalized = normalizedInput(input, uppercase: uppercase)
        if canCreateCustom(input: input, options: options, isFiltering: isFiltering, uppercase: uppercase) {
            return normalized
        }
        let matches = filteredOptions(
            input: input,
            options: options,
            isFiltering: isFiltering,
            uppercase: uppercase,
            displayLabel: displayLabel
        )
        return matches.first.map { normalizedInput($0, uppercase: uppercase) }
    }
}

/// 一体化可搜索选项输入框：点击聚焦即展示全部选项，输入实时匹配，无匹配直接新建（对齐 Web 端逻辑）
private struct EditableOptionField: View {
    let title: String
    let systemImage: String
    let placeholder: String
    @Binding var text: String
    let options: [String]
    var uppercase = false
    var allowClearing = false
    var showBankLogo = false
    var countryHint = ""
    var displayLabel: (String) -> String = { $0 }

    @State private var isExpanded = false
    @State private var isFiltering = false
    @State private var isSelectingOption = false
    @FocusState private var isFocused: Bool

    private var normalizedInput: String {
        WalletEditableOptionLogic.normalizedInput(text, uppercase: uppercase)
    }

    private var filteredOptions: [String] {
        WalletEditableOptionLogic.filteredOptions(
            input: text,
            options: options,
            isFiltering: isFiltering,
            uppercase: uppercase,
            displayLabel: displayLabel
        )
    }

    private var canCreateCustom: Bool {
        WalletEditableOptionLogic.canCreateCustom(
            input: text,
            options: options,
            isFiltering: isFiltering,
            uppercase: uppercase
        )
    }

    private func selectValue(_ value: String) {
        isSelectingOption = true
        text = WalletEditableOptionLogic.normalizedInput(value, uppercase: uppercase)
        isFiltering = false
        isExpanded = false
        isFocused = false
        DispatchQueue.main.async {
            isSelectingOption = false
        }
    }

    private func commitFirstOrCustom() {
        if let value = WalletEditableOptionLogic.committedValue(
            input: text,
            options: options,
            isFiltering: isFiltering,
            uppercase: uppercase,
            displayLabel: displayLabel
        ) {
            selectValue(value)
        } else {
            isExpanded = false
            isFocused = false
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Label(title, systemImage: systemImage)
                if showBankLogo && !normalizedInput.isEmpty {
                    WalletBankLogo(bank: text, country: countryHint, width: 18, height: 18)
                        .accessibilityHidden(true)
                }
                TextField(placeholder, text: Binding(
                    get: { text },
                    set: { newValue in
                        let formatted = uppercase ? newValue.uppercased() : newValue
                        guard formatted != text else { return }
                        text = formatted
                        if !isSelectingOption {
                            isFiltering = !formatted.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            if isFocused {
                                isExpanded = true
                            }
                        }
                    }
                ))
                .focused($isFocused)
                .autocorrectionDisabled()
                .textInputAutocapitalization(uppercase ? .characters : .never)
                .multilineTextAlignment(.trailing)
                .submitLabel(.done)
                .onSubmit {
                    if isExpanded {
                        commitFirstOrCustom()
                    }
                }

                if allowClearing && !text.isEmpty && (isFocused || isExpanded) {
                    Button {
                        isSelectingOption = true
                        text = ""
                        isFiltering = false
                        isFocused = true
                        isExpanded = true
                        DispatchQueue.main.async { isSelectingOption = false }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 14))
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清空")
                }

                Button {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        if isExpanded {
                            isExpanded = false
                            isFiltering = false
                        } else {
                            isFiltering = false
                            isExpanded = true
                            isFocused = true
                        }
                    }
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(isExpanded ? Color.blue : .secondary)
                        .rotationEffect(.degrees(isExpanded ? 180 : 0))
                        .frame(width: 24, height: 24)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isExpanded ? "收起选项" : "展开选项")
            }
            .onChange(of: isFocused) { _, focused in
                withAnimation(.easeInOut(duration: 0.18)) {
                    if focused {
                        isFiltering = false
                        isExpanded = true
                    } else {
                        isExpanded = false
                        isFiltering = false
                    }
                }
            }

            if isExpanded {
                let rowCount = filteredOptions.count + (canCreateCustom ? 1 : 0)
                let panelHeight = min(CGFloat(max(rowCount, 1)) * 40 + 8, 220)

                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 2) {
                        if canCreateCustom {
                            Button {
                                selectValue(normalizedInput)
                            } label: {
                                HStack(spacing: 8) {
                                    Image(systemName: "plus.circle.fill")
                                        .font(.system(size: 14))
                                        .foregroundStyle(Color.blue)
                                    Text("新建并使用“\(normalizedInput)”")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(Color.blue)
                                        .lineLimit(1)
                                    Spacer(minLength: 4)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 9)
                                .background(Color.blue.opacity(0.1), in: RoundedRectangle(cornerRadius: 8))
                                .contentShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)
                        }

                        ForEach(filteredOptions, id: \.self) { option in
                            let isSelected = normalizedInput.caseInsensitiveCompare(option) == .orderedSame
                            Button {
                                selectValue(option)
                            } label: {
                                HStack(spacing: 8) {
                                    if showBankLogo {
                                        WalletBankLogo(bank: option, country: countryHint, width: 20, height: 20)
                                            .accessibilityHidden(true)
                                    }
                                    Text(displayLabel(option))
                                        .font(.subheadline.weight(isSelected ? .semibold : .regular))
                                        .foregroundStyle(isSelected ? Color.blue : .primary)
                                        .lineLimit(1)
                                    Spacer(minLength: 4)
                                    if isSelected {
                                        Image(systemName: "checkmark")
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(Color.blue)
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 9)
                                .background(isSelected ? Color.blue.opacity(0.1) : Color.clear, in: RoundedRectangle(cornerRadius: 8))
                                .contentShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                }
                .frame(height: panelHeight)
                .background(Color(.tertiarySystemFill).opacity(0.55), in: RoundedRectangle(cornerRadius: 10))
                .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
    }
}

private extension String {
    var trimmedNilIfEmpty: String? {
        let value = trimmingCharacters(in: .whitespacesAndNewlines)
        return value.isEmpty ? nil : value
    }
}
