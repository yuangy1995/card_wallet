import XCTest
import SwiftUI
@testable import CreditCardMac

final class WalletPresentationTests: XCTestCase {
    func testSelectionColorsFollowSkinAndAppearance() {
        for scheme in [ColorScheme.light, .dark] {
            XCTAssertNotEqual(WalletPalette(skin: .ice, scheme: scheme).selection, WalletPalette(skin: .forest, scheme: scheme).selection)
        }
        for skin in WalletSkin.allCases {
            XCTAssertNotEqual(WalletPalette(skin: skin, scheme: .light).selection, WalletPalette(skin: skin, scheme: .dark).selection)
        }
    }

    func testAppIconHasTransparentCornersAndOpaqueArtwork() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "AppIcon", withExtension: "png"))
        let bitmap = try XCTUnwrap(NSBitmapImageRep(data: Data(contentsOf: url)))
        XCTAssertEqual(bitmap.pixelsWide, 1024)
        XCTAssertEqual(bitmap.pixelsHigh, 1024)
        XCTAssertEqual(bitmap.colorAt(x: 0, y: 0)?.alphaComponent, 0)
        XCTAssertEqual(bitmap.colorAt(x: 512, y: 512)?.alphaComponent, 1)
    }

    func testDetailAndEditorSheetsStayInsideParentWindow() {
        for parent in [CGSize(width: 980, height: 660), CGSize(width: 1160, height: 800), CGSize(width: 1600, height: 1000)] {
            let sheet = WalletSheetLayout.size(in: parent)
            XCTAssertLessThanOrEqual(sheet.width, parent.width - 64)
            XCTAssertLessThanOrEqual(sheet.height, parent.height - 80)
            XCTAssertLessThanOrEqual(sheet.height, 680)
        }
        XCTAssertEqual(WalletSheetLayout.size(in: CGSize(width: 980, height: 660)).height, 580)
    }

    func testCacheCleanupKeepsOtherApplicationsFiles() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("wallet-cache-test-" + UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let own = WalletCacheStorage.directory(in: root)
        let other = root.appendingPathComponent("other-application", isDirectory: true)
        try FileManager.default.createDirectory(at: own, withIntermediateDirectories: true)
        try FileManager.default.createDirectory(at: other, withIntermediateDirectories: true)
        try Data([1]).write(to: own.appendingPathComponent("cache"))
        try Data([2]).write(to: other.appendingPathComponent("keep"))
        try WalletCacheStorage.clear(in: root)
        XCTAssertTrue(try FileManager.default.contentsOfDirectory(atPath: own.path).isEmpty)
        XCTAssertTrue(FileManager.default.fileExists(atPath: other.appendingPathComponent("keep").path))
    }

    func testCacheCleanupDoesNotFollowDirectorySymlinks() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("wallet-cache-link-test-" + UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let other = root.appendingPathComponent("keep", isDirectory: true)
        try FileManager.default.createDirectory(at: other, withIntermediateDirectories: true)
        try Data([1]).write(to: other.appendingPathComponent("important"))
        try FileManager.default.createSymbolicLink(at: WalletCacheStorage.directory(in: root), withDestinationURL: other)
        XCTAssertThrowsError(try WalletCacheStorage.clear(in: root))
        XCTAssertTrue(FileManager.default.fileExists(atPath: other.appendingPathComponent("important").path))
    }

    private func card(_ id: String, bank: String = "招商银行", limit: Double? = 80000, currency: String = "CNY", shared: Bool = true, category: String = "credit", country: String = "中国") -> SharedCard {
        SharedCard(id: id, cardCategory: category, country: country, bank: bank, cardNumber: "411111111111" + id,
                   alias: "测试卡片", type: currency, limit: limit, valid: "08/29", isQualified: "2",
                   accountBillDate: "10", dueDate: "28", lastModifyTime: 1000, isSharedLimit: shared)
    }

    func testSharedLimitUsesMaximumRegardlessOfCardOrder() {
        let small = card("0001", limit: 20000), large = card("0002", limit: 80000)
        XCTAssertEqual(CardCatalog.creditLimits(cards: [small, large])["CNY"], 80000)
        XCTAssertEqual(CardCatalog.creditLimits(cards: [large, small])["CNY"], 80000)
    }

    func testCurrenciesCountriesAndIndependentLimitsRemainSeparate() {
        let cards = [card("0001", limit: 20000), card("0002", limit: 80000),
                     card("0003", limit: 10000, shared: false), card("0004", limit: 5000, currency: "USD"),
                     card("0005", limit: 40000, country: "香港特别行政区"), card("0006", limit: 999999, category: "debit")]
        let totals = CardCatalog.creditLimits(cards: cards)
        XCTAssertEqual(totals["CNY"], 130000)
        XCTAssertEqual(totals["USD"], 5000)
    }

    func testBankAliasesShareOneCatalogGroupAndStatisticsTotal() {
        let cards = [card("0001", bank: "招商银行 (Visa)", limit: 20000), card("0002", limit: 80000)]
        let query = CardCatalogQuery(group: .bank)
        let groups = CardCatalog.groups(items: cards.map(CardCatalogItem.init), query: query)
        XCTAssertEqual(groups.count, 1)
        XCTAssertEqual(groups.first?.title, "招商银行")
        XCTAssertEqual(groups.first?.limits["CNY"], 80000)
        let statistics = CardStatistics(cards: cards)
        XCTAssertEqual(statistics.bankLimits.count, 1)
        XCTAssertEqual(statistics.bankLimits.first?.amount, 80000)
        XCTAssertEqual(statistics.totalLimits["CNY"], 80000)
    }

    func testSearchCategoryAndBankFiltersCompose() {
        let items = [card("0001"), card("0002", bank: "中国银行", category: "debit"), card("0003", bank: "中国银行")].map(CardCatalogItem.init)
        let query = CardCatalogQuery(search: "0002", bank: "中国银行", category: .debit)
        XCTAssertEqual(CardCatalog.groups(items: items, query: query).flatMap(\.items).map(\.id), ["0002"])
        XCTAssertTrue(CardCatalog.groups(items: items, query: CardCatalogQuery(search: "不存在的卡片")).isEmpty)
    }

    func testAmountSortIsDeterministicForTies() {
        let items = [card("0003", limit: 40000), card("0002", limit: 80000), card("0001", limit: 80000)].map(CardCatalogItem.init)
        XCTAssertEqual(CardCatalog.groups(items: items, query: CardCatalogQuery(sort: .limitDesc)).flatMap(\.items).map(\.id), ["0001", "0002", "0003"])
        XCTAssertEqual(CardCatalog.groups(items: items, query: CardCatalogQuery(sort: .limitAsc)).flatMap(\.items).map(\.id), ["0003", "0001", "0002"])
    }

    func testInvalidBillingDatesAndDebitCardsSortAfterKnownPeriods() {
        var invalid = card("0001")
        invalid.accountBillDate = ""
        let valid = card("0002"), debit = card("0003", category: "debit")
        let items = [invalid, debit, valid].map(CardCatalogItem.init)
        XCTAssertNil(items.first?.interestFreeDays)
        for sort in [SortOption.daysAsc, .daysDesc] {
            XCTAssertEqual(CardCatalog.groups(items: items, query: CardCatalogQuery(sort: sort)).flatMap(\.items).first?.id, valid.id)
        }
    }

    func testSubmissionUpdatesOnlyEligibleSharedPeers() {
        let original = card("0001", limit: 20000)
        let peer = card("0002", limit: 20000)
        let independent = card("0003", limit: 7000, shared: false)
        let otherCurrency = card("0004", limit: 6000, currency: "USD")
        let debit = card("0005", limit: 0, category: "debit")
        var edited = original
        edited.limit = 80000
        let result = CardEditing.applySubmission(edited, previous: original, to: [original, peer, independent, otherCurrency, debit])
        XCTAssertEqual(result.first { $0.id == peer.id }?.limit, 80000)
        XCTAssertEqual(result.first { $0.id == independent.id }?.limit, 7000)
        XCTAssertEqual(result.first { $0.id == otherCurrency.id }?.limit, 6000)
        XCTAssertEqual(result.first { $0.id == debit.id }?.limit, 0)
    }

    func testBankRenameUpdatesRelatedCardsWithoutLosingImages() {
        var original = card("0001")
        original.cardImages = [CardImageAsset(id: "photo", data: "data:image/png;base64,AQID")]
        let peer = card("0002", bank: "招商银行 (Visa)"), unrelated = card("0003", bank: "中国银行")
        var edited = original
        edited.bank = "招商银行新名称"
        let result = CardEditing.applySubmission(edited, previous: original, to: [original, peer, unrelated])
        XCTAssertEqual(result.first { $0.id == peer.id }?.bank, edited.bank)
        XCTAssertEqual(result.first { $0.id == unrelated.id }?.bank, unrelated.bank)
        XCTAssertEqual(result.first { $0.id == original.id }?.cardImages, original.cardImages)
    }

    func testSavingDeletedCardDoesNotResurrectIt() {
        let deleted = card("0001"), retained = card("0002")
        XCTAssertEqual(CardEditing.applySubmission(deleted, previous: deleted, to: [retained]), [retained])
    }

    func testAnnualConfirmationAdvancesOnceAndPreservesOtherFields() {
        let now = Calendar.current.date(from: DateComponents(year: 2026, month: 9, day: 8, hour: 12))!
        var original = card("0001")
        original.nextAnnualFeeCollectionTime = DateCalculator.timestamp(from: now.addingTimeInterval(10 * 86400))
        let confirmed = CardEditing.settingAnnualStatus("1", for: original, now: now)
        XCTAssertEqual(confirmed.isQualified, "1")
        XCTAssertEqual(confirmed.nextAnnualFeeCollectionTime, DateCalculator.timestampByAddingOneYear(original.nextAnnualFeeCollectionTime))
        XCTAssertEqual(CardEditing.settingAnnualStatus("1", for: confirmed, now: now), confirmed)
        XCTAssertEqual(confirmed.bank, original.bank)
        XCTAssertEqual(confirmed.cardNumber, original.cardNumber)
    }

    func testLifetimeWaiverClearsAnnualDateAndDoesNotModifyDebitCards() {
        var original = card("0001")
        original.nextAnnualFeeCollectionTime = 1000
        XCTAssertNil(CardEditing.settingAnnualStatus("3", for: original).nextAnnualFeeCollectionTime)
        let debit = card("0002", category: "debit")
        XCTAssertEqual(CardEditing.settingAnnualStatus("1", for: debit), debit)
    }

    func testStatisticsExcludesUnspecifiedLimitsFromLowLimitReview() {
        let snapshot = CardStatistics(cards: [card("0001", limit: nil), card("0002", limit: 3000), card("0003", limit: 900, currency: "USD")])
        XCTAssertEqual(snapshot.lowLimitCards.map(\.id), ["0002"])
    }

    func testSyncStatusNeverReportsNewChangesAsCompleted() {
        XCTAssertEqual(WalletSyncState.resolve(enabled: true, syncing: false, message: "本机有新修改，正在继续同步", latestStatus: "success", lastSuccess: Date()), .pending)
        XCTAssertEqual(WalletSyncState.resolve(enabled: true, syncing: false, message: "请填写同步密钥", latestStatus: "success", lastSuccess: Date()), .attention)
        XCTAssertEqual(WalletSyncState.resolve(enabled: true, syncing: false, message: "云同步还未设置", latestStatus: "success", lastSuccess: Date()), .unconfigured)
    }

    func testInFlightSyncRemainsVisibleWhenAutomaticSyncIsDisabled() {
        XCTAssertEqual(WalletSyncState.resolve(enabled: false, syncing: true, message: "云端同步已关闭", latestStatus: nil, lastSuccess: nil), .syncing)
        XCTAssertEqual(WalletSyncState.resolve(enabled: false, syncing: false, message: "", latestStatus: nil, lastSuccess: nil), .disabled)
    }

    func testHistoryMasksCardNumberAndSecurityCode() {
        XCTAssertEqual(WalletSyncState.safeValue(label: "卡号", value: "4111111111118806"), "•••• 8806")
        XCTAssertEqual(WalletSyncState.safeValue(label: "CVV 安全码", value: "123"), "•••")
        XCTAssertEqual(WalletSyncState.safeValue(label: "额度", value: "80000"), "80000")
    }

    func testCSVQuotesFieldsAndProtectsSpreadsheetFormulas() {
        XCTAssertEqual(CardStatistics.csvRow(["银行,名称", "含\"引号"]), "\"银行,名称\",\"含\"\"引号\"\n")
        XCTAssertEqual(CardStatistics.csvRow(["=1+1", "80000"]), "\"'=1+1\",\"80000\"\n")
        XCTAssertEqual(CardStatistics.csvRow(["  =1+1", "\t@SUM(A1)"]), "\"'  =1+1\",\"'\t@SUM(A1)\"\n")
    }

    @MainActor
    func testSkinAndAppearancePreferencesPersistIndependently() {
        let suiteName = "wallet-tests-" + UUID().uuidString
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }
        let appearance = WalletAppearance(defaults: defaults)
        XCTAssertEqual(appearance.skin, .ice)
        XCTAssertEqual(appearance.colorMode, .system)
        XCTAssertEqual(appearance.appIcon, .navy)
        appearance.skin = .forest
        appearance.colorMode = .dark
        appearance.appIcon = .frosted
        appearance.animationsEnabled = false
        appearance.reduceTransparency = true
        let restored = WalletAppearance(defaults: defaults)
        XCTAssertEqual(restored.skin, .forest)
        XCTAssertEqual(restored.colorMode, .dark)
        XCTAssertEqual(restored.appIcon, .frosted)
        XCTAssertFalse(restored.animationsEnabled)
        XCTAssertTrue(restored.reduceTransparency)
        XCTAssertNotEqual(WalletPalette(skin: .ice, scheme: .light).accent, WalletPalette(skin: .ice, scheme: .dark).accent)
    }

    @MainActor
    func testSensitiveViewsFailClosedWithoutSessionEnvironment() {
        XCTAssertTrue(EnvironmentValues().walletIsLocked)
    }

    func testTraditionalChineseSkinResourcesAreBundled() throws {
        let path = try XCTUnwrap(Bundle.main.path(forResource: "zh-Hant", ofType: "lproj"))
        let bundle = try XCTUnwrap(Bundle(path: path))
        XCTAssertEqual(bundle.localizedString(forKey: "配色皮肤", value: nil, table: "Localizable"), "配色皮膚")
        XCTAssertEqual(bundle.localizedString(forKey: "冰蓝", value: nil, table: "Localizable"), "冰藍")
        XCTAssertEqual(bundle.localizedString(forKey: "森绿", value: nil, table: "Localizable"), "森綠")
        XCTAssertEqual(bundle.localizedString(forKey: "应用图标", value: nil, table: "Localizable"), "應用程式圖示")
        XCTAssertEqual(bundle.localizedString(forKey: "深海私银", value: nil, table: "Localizable"), "深海私銀")
    }

    @MainActor
    func testImageSizesWithoutDecodingLargeBitmaps() {
        XCTAssertEqual(CardImageView.byteCount(CardImageAsset(data: "data:image/png;base64,AQID")), 3)
        XCTAssertEqual(CardImageView.byteCount(CardImageAsset(data: "AQ==")), 1)
        XCTAssertEqual(CardImageView.byteCount(CardImageAsset(data: "AQI=")), 2)
    }

    func testSearchablePickerShowsAllOnFocusFiltersOnTypingAndCreatesUnknownValue() {
        let countries = ["中国", "美国", "新加坡"]
        // 聚焦但尚未开始输入筛选时，即使已有旧值也展示全部预置项，且不出现新建项
        let initial = WalletSearchablePickerLogic.entries(input: "中国", options: countries, isFiltering: false)
        XCTAssertEqual(initial, countries.map(WalletSearchablePickerEntry.option))

        // 输入部分关键词时，顶部出现新建项，下方展示实时匹配项
        let partial = WalletSearchablePickerLogic.entries(input: "新加", options: countries, isFiltering: true)
        XCTAssertEqual(partial, [.create("新加"), .option("新加坡")])

        // 输入不存在的值时，仅展示新建项，回车提交直接确认该新值
        let created = WalletSearchablePickerLogic.entries(input: "  火星银行  ", options: countries, isFiltering: true)
        XCTAssertEqual(created, [.create("火星银行")])
        XCTAssertEqual(WalletSearchablePickerLogic.committedValue(entries: created, highlightedIndex: 0), "火星银行")

        // 币种大小写不敏感精确匹配及按展示文案筛选时不重复生成新建项
        let currencies = ["CNY", "USD", "HKD"]
        let labels: (String) -> String = { code in
            switch code {
            case "CNY": return "CNY · 人民币"
            case "HKD": return "HKD · 港元"
            default: return code
            }
        }
        let exact = WalletSearchablePickerLogic.entries(
            input: "cny",
            options: currencies,
            isFiltering: true,
            uppercase: true,
            displayLabel: labels
        )
        XCTAssertEqual(exact, [.option("CNY")])
        XCTAssertEqual(WalletSearchablePickerLogic.committedValue(entries: exact, highlightedIndex: 0, uppercase: true), "CNY")

        let byDisplayName = WalletSearchablePickerLogic.entries(
            input: "港元",
            options: currencies,
            isFiltering: true,
            uppercase: true,
            displayLabel: labels
        )
        XCTAssertEqual(byDisplayName, [.create("港元"), .option("HKD")])
    }

    func testSearchablePickerFocusGateBlocksInitialAutoFocusUntilUserOrReady() {
        let gate = WalletSearchablePickerFocusGate()
        XCTAssertFalse(gate.allowsFocusAutoOpen)
        XCTAssertFalse(gate.shouldOpenOnFocusChange(true))
        XCTAssertFalse(gate.shouldOpenOnFocusChange(false))

        gate.markUserInteractionOrReady()
        XCTAssertTrue(gate.allowsFocusAutoOpen)
        XCTAssertTrue(gate.shouldOpenOnFocusChange(true))
        XCTAssertFalse(gate.shouldOpenOnFocusChange(false))

        gate.reset()
        XCTAssertFalse(gate.shouldOpenOnFocusChange(true))
    }

    func testSyncFailureDetailSeparatesTimeoutFromSyncKeyErrors() {
        let timeoutMsg = WebDAVBridgeService.errorMessage(for: [.download(WebDAVError.networkError(URLError(.timedOut)))])
        XCTAssertFalse(timeoutMsg.contains("密钥"))
        XCTAssertFalse(timeoutMsg.contains("解密"))
        XCTAssertEqual(
            WalletSyncState.failureDetail(for: timeoutMsg),
            "云端文件下载超时，请检查网络或代理设置后重试。本机卡片仍保留。"
        )
        XCTAssertEqual(
            WalletSyncState.attentionDetail(message: timeoutMsg, latestError: nil),
            "云端文件下载超时，请检查网络或代理设置后重试。本机卡片仍保留。"
        )

        let decryptMsg = WebDAVBridgeService.errorMessage(for: [.decrypt])
        XCTAssertEqual(
            WalletSyncState.failureDetail(for: decryptMsg),
            "无法读取云端卡片，请确认各设备使用相同的同步密钥。"
        )

        let formatMsg = WebDAVBridgeService.errorMessage(for: [.format])
        XCTAssertEqual(
            WalletSyncState.failureDetail(for: formatMsg),
            "云端同步文件格式异常，暂未改动本机卡片。"
        )

        // 旧版本历史记录里混合文案不再武断指责同步密钥
        XCTAssertEqual(
            WalletSyncState.failureDetail(for: "部分同步文件未能读取或解密；已保留本机数据和云端备份"),
            "未能完成云端读取，可能是网络超时或同步密钥不一致，请检查后重试。本机卡片仍保留。"
        )
    }

    func testDecodeDownloadedSnapshotClassifiesDownloadDecryptAndFormatFailures() throws {
        let downloadFailure = WebDAVBridgeService.decodeDownloadedSnapshot(
            result: .failure(WebDAVError.networkError(URLError(.timedOut))),
            password: "MySyncPassword123!"
        )
        if case .failure(.download(let error)) = downloadFailure {
            XCTAssertTrue(WebDAVClient.isTimeoutError(error))
        } else {
            XCTFail("网络超时应归类为 download 错误")
        }

        let validEnvelope = try CryptoManager.encryptSyncEnvelopeV4(
            plainText: "{\"schemaVersion\":\"4.0.0\",\"snapshotId\":\"s1\",\"generatedAt\":\"2026-12-10T00:00:00.000Z\",\"source\":\"macos\",\"records\":[]}",
            password: "CorrectPassword123!"
        )
        let wrongKeyFailure = WebDAVBridgeService.decodeDownloadedSnapshot(
            result: .success(validEnvelope),
            password: "WrongPassword123!"
        )
        if case .failure(.decrypt) = wrongKeyFailure {
            // 符合预期
        } else {
            XCTFail("密文有效但密钥错误时应归类为 decrypt 错误")
        }

        let formatFailure = WebDAVBridgeService.decodeDownloadedSnapshot(
            result: .success("<html>502 Bad Gateway</html>"),
            password: "CorrectPassword123!"
        )
        if case .failure(.format) = formatFailure {
            // 符合预期
        } else {
            XCTFail("非信封格式响应应归类为 format 错误，不应误报密钥错误")
        }
    }

    func testSelectSnapshotsToReadDeduplicatesSameSourceAndKeepsConcurrentCrossClient() {
        let files = [
            WebDAVBackupFile(filename: "2026-12-10T02-00-00-000Z---(114)[SyncV4][Mac][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-10T01-55-00-000Z---(114)[SyncV4][Android][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-10T01-50-00-000Z---(114)[SyncV4][Mac][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-09T10-00-00-000Z---(114)[SyncV4][Web][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-11-30T10-00-00-000Z---(114)[SyncV4][Mac][自].json", size: 15_000_000, lastModified: "")
        ]

        // 已有本地数据且上次同步在 12-01：仅读取最新 Mac + 15 分钟窗口内并发的 Android，跳过同端旧快照、超窗旧快照和 12-01 之前的旧快照
        let selected = WebDAVBridgeService.selectSnapshotsToRead(
            recentAutomaticFiles: files,
            hasLocalRecords: true,
            lastSnapshotFilename: "2026-12-01T09-46-00-000Z---(114)[SyncV4][Mac][自].json",
            processedFilenames: []
        )
        XCTAssertEqual(selected.map(\.filename), [files[0].filename, files[1].filename])

        // 连续 3 份来自同一端的快照仅下载最新 1 份，避免重复拉取数十 MB 历史快照
        let sameSourceOnly = [files[0], files[2], files[4]]
        let emptyVaultSelected = WebDAVBridgeService.selectSnapshotsToRead(
            recentAutomaticFiles: sameSourceOnly,
            hasLocalRecords: false,
            lastSnapshotFilename: nil,
            processedFilenames: []
        )
        XCTAssertEqual(emptyVaultSelected.map(\.filename), [files[0].filename])
    }

    func testWebDAVClientRetryClassificationAndRegistryCancellation() {
        XCTAssertTrue(WebDAVClient.isRetryableError(WebDAVError.networkError(URLError(.timedOut))))
        XCTAssertTrue(WebDAVClient.isRetryableError(WebDAVError.networkError(URLError(.networkConnectionLost))))
        XCTAssertTrue(WebDAVClient.isRetryableError(WebDAVError.httpError(statusCode: 503, message: "busy")))
        XCTAssertFalse(WebDAVClient.isRetryableError(WebDAVError.unauthorized))
        XCTAssertFalse(WebDAVClient.isRetryableError(WebDAVError.networkError(URLError(.cancelled))))

        let registry = WebDAVRequestRegistry()
        let generation = registry.currentGeneration
        let cancelled = expectation(description: "待执行重试应在取消时立即触发 onCancelled")
        registry.scheduleRetry(
            after: 10,
            generation: generation,
            execute: { XCTFail("已取消的重试不得执行") },
            onCancelled: { cancelled.fulfill() }
        )
        registry.cancelAll()
        wait(for: [cancelled], timeout: 2)
    }
}
