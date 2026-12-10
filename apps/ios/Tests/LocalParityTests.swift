import XCTest
import Security
@testable import CreditCardIOS

final class LocalParityTests: XCTestCase {
    func testFavoritesReadLatestAndPersistWithoutChangingCards() throws {
        let name = "wallet-favorites-test-" + UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        LocalCardPreferences.toggle("one", defaults: defaults)
        LocalCardPreferences.toggle("two", defaults: defaults)
        let read = { LocalCardPreferences.favoriteIDs(defaults.string(forKey: LocalCardPreferences.favoritesKey) ?? "[]") }
        XCTAssertEqual(read(), ["one", "two"])
        LocalCardPreferences.toggle("one", defaults: defaults)
        XCTAssertEqual(read(), ["two"])
        LocalCardPreferences.retain( ["one", "two", "three"], defaults: defaults)
        XCTAssertEqual(read(), ["two"])
        LocalCardPreferences.retain( ["one"], defaults: defaults)
        XCTAssertTrue(read().isEmpty)
    }
    func testMalformedFavoritePreferenceDoesNotCrash() {
        XCTAssertTrue(LocalCardPreferences.favoriteIDs("{}").isEmpty)
        XCTAssertTrue(LocalCardPreferences.favoriteIDs("broken").isEmpty)
    }
    func testStartupReminderPopupPreferenceAndLegacyFavoriteMigration() throws {
        let name = "wallet-startup-reminder-test-" + UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }

        XCTAssertFalse(LocalCardPreferences.startupReminderPopupEnabled(defaults: defaults))
        LocalCardPreferences.setStartupReminderPopupEnabled(true, defaults: defaults)
        XCTAssertTrue(LocalCardPreferences.startupReminderPopupEnabled(defaults: defaults))

        LocalCardPreferences.toggle("legacy-card", defaults: defaults)
        XCTAssertEqual(LocalCardPreferences.consumeLegacyFavoriteIDs(defaults: defaults), ["legacy-card"])
        XCTAssertTrue(LocalCardPreferences.consumeLegacyFavoriteIDs(defaults: defaults).isEmpty)
    }

    func testIndependentReminderPreferencesDefaultsAndLegacyMigration() throws {
        let name = "wallet-independent-reminders-test-" + UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }

        // 默认关闭账单提醒，开启年费和卡片过期提醒
        XCTAssertEqual(
            LocalCardPreferences.reminderPreferences(defaults: defaults),
            ReminderPreferences(bill: false, annual: true, expiry: true)
        )

        // 旧版显式关闭旧启动提醒开关时，兼容迁移为全部关闭
        LocalCardPreferences.setStartupReminderPopupEnabled(false, defaults: defaults)
        XCTAssertEqual(
            LocalCardPreferences.reminderPreferences(defaults: defaults),
            ReminderPreferences(bill: false, annual: false, expiry: false)
        )

        // 独立配置项互不干扰
        LocalCardPreferences.setReminderBillEnabled(true, defaults: defaults)
        LocalCardPreferences.setReminderExpiryEnabled(true, defaults: defaults)
        XCTAssertEqual(
            LocalCardPreferences.reminderPreferences(defaults: defaults),
            ReminderPreferences(bill: true, annual: false, expiry: true)
        )
    }

    @MainActor
    func testAutoLockTimeoutPersistenceAndBruteForceCooldown() throws {
        let suiteName = "ios-autolock-timeout-test-" + UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { defaults.removePersistentDomain(forName: suiteName) }
        defaults.set(true, forKey: "app_lock_enabled")

        let manager = AutoLockManager(defaults: defaults, loadPasswordData: { .success(Data("123456".utf8)) })
        defer { manager.updatePasswordState(password: nil) }

        XCTAssertEqual(manager.autoLockTimeout, 300)
        manager.autoLockTimeout = 900
        XCTAssertEqual(defaults.double(forKey: AutoLockManager.timeoutKey), 900)

        for _ in 0..<AutoLockManager.maxFailedAttemptsBeforeCooldown {
            XCTAssertFalse(manager.verifyPassword("000000"))
        }
        XCTAssertTrue(manager.isInCooldown)
        XCTAssertGreaterThan(manager.cooldownRemainingSeconds, 0)
        // 冷却期内即使输入正确密码也应被拒绝
        XCTAssertFalse(manager.verifyPassword("123456"))
    }

    func testSyncLedgerProcessedSnapshotFilenamesBoundedAt30() throws {
        var ledger = SyncLedger()
        let names = (1...35).map { "snap-\($0).json" }
        ledger.rememberProcessedSnapshotFilenames(names)
        XCTAssertEqual(ledger.processedWebDAVSnapshotFilenames.count, 30)
        XCTAssertEqual(ledger.processedWebDAVSnapshotFilenames.first, "snap-6.json")
        XCTAssertEqual(ledger.processedWebDAVSnapshotFilenames.last, "snap-35.json")

        let decoded = try JSONDecoder().decode(SyncLedger.self, from: JSONEncoder().encode(ledger))
        XCTAssertEqual(decoded.processedWebDAVSnapshotFilenames, ledger.processedWebDAVSnapshotFilenames)
    }
    func testFavoriteFieldEncodesOnlyWhenTrueAndSurvivesSyncRecordRoundTrip() throws {
        var card = SharedCard(id: "fav-1", country: "CN", bank: "Test Bank", cardNumber: "4111111111111111")
        let defaultJSON = try JSONDecoder().decode([String: CardJSONValue].self, from: JSONEncoder().encode(card))
        XCTAssertNil(defaultJSON["isFavorite"])

        card.isFavorite = true
        let favoritedJSON = try JSONDecoder().decode([String: CardJSONValue].self, from: JSONEncoder().encode(card))
        XCTAssertEqual(favoritedJSON["isFavorite"], .bool(true))

        let decodedRecord = try JSONDecoder().decode(CardSyncRecord.self, from: JSONEncoder().encode(CardSyncRecord.active(card)))
        XCTAssertEqual(decodedRecord.card?.isFavorite, true)
    }
    func testMutationClockNeverMovesBackwards() {
        let now = Date(timeIntervalSince1970: 1789700000)
        let first = CardSyncRecord.nextTimestamp(after: CardSyncRecord.deleted(cardId: "test", changedAt: SyncTimestamp.string(from: 1789700000000)), now: now)
        let second = CardSyncRecord.nextTimestamp(after: CardSyncRecord.deleted(cardId: "test", changedAt: first), now: now)
        XCTAssertEqual(SyncTimestamp.milliseconds(from: first), 1789700000001)
        XCTAssertEqual(SyncTimestamp.milliseconds(from: second), 1789700000002)
    }
    func testDamagedLedgerIsNotReplacedWithSeedCards() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let file = directory.appendingPathComponent("sync_ledger.json")
        let original = Data("invalid-ciphertext-do-not-replace".utf8)
        try original.write(to: file)
        let store = SyncLedgerStore(directory: directory)
        XCTAssertThrowsError(try store.load())
        XCTAssertEqual(try Data(contentsOf: file), original)
    }

    func testCrossMonthNextDueDateAndMonthEndExpiry() throws {
        let calendar = Calendar.current
        let sep10 = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 10, hour: 12)))
        let card = SharedCard(
            id: "cross-month",
            country: "中国",
            bank: "招商银行",
            cardNumber: "4111111111111111",
            accountBillDate: "25",
            dueDate: "15"
        )
        let repayment = try XCTUnwrap(DateCalculator.billingCycleReminders(for: card, now: sep10).first { $0.kind == .repayment })
        XCTAssertEqual(repayment.days, 5)
        let components = calendar.dateComponents([.year, .month, .day], from: repayment.date)
        XCTAssertEqual(components.year, 2026)
        XCTAssertEqual(components.month, 9)
        XCTAssertEqual(components.day, 15)

        let lastDayOfSep = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 30, hour: 12)))
        let firstDayOfOct = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 10, day: 1, hour: 12)))
        XCTAssertEqual(DateCalculator.cardExpiryStatus(valid: "09/26", now: lastDayOfSep), .soonExpiring)
        XCTAssertEqual(DateCalculator.cardExpiryStatus(valid: "09/26", now: firstDayOfOct), .expired)
    }

    @MainActor
    func testAutoLockManagerKeepsLockEnabledOnKeychainReadFailure() throws {
        let suiteName = "ios-autolock-test-" + UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { defaults.removePersistentDomain(forName: suiteName) }
        defaults.set(true, forKey: "app_lock_enabled")

        final class Box: @unchecked Sendable {
            var result: Result<Data?, Error> = .failure(NSError(domain: NSOSStatusErrorDomain, code: Int(errSecInteractionNotAllowed)))
        }
        let box = Box()
        let manager = AutoLockManager(defaults: defaults, loadPasswordData: { box.result })
        defer { manager.updatePasswordState(password: nil) }

        XCTAssertTrue(manager.isLocked)
        XCTAssertTrue(manager.credentialAccessFailed)
        XCTAssertTrue(defaults.bool(forKey: "app_lock_enabled"))
        XCTAssertFalse(manager.verifyPassword("123456"))
        XCTAssertTrue(manager.isLocked)
        XCTAssertTrue(defaults.bool(forKey: "app_lock_enabled"))

        box.result = .success(Data("123456".utf8))
        manager.retryCredentialAccess()
        XCTAssertFalse(manager.credentialAccessFailed)
        XCTAssertTrue(manager.isLocked)
        XCTAssertTrue(manager.verifyPassword("123456"))
        XCTAssertFalse(manager.isLocked)
    }

    func testSyncLedgerDecodesLegacyPendingCloudKitUploadAndDropsMalformedActiveRecord() throws {
        let json = """
        {
          "records": [
            {
              "cardId": "broken",
              "mutationId": "m1",
              "changedAt": "2026-09-10T00:00:00.000Z",
              "state": "active"
            }
          ],
          "processedWebDAVSnapshotIDs": ["snap-1"],
          "pendingCloudKitUpload": true,
          "pendingWebDAVUpload": true
        }
        """
        let ledger = try JSONDecoder().decode(SyncLedger.self, from: Data(json.utf8))
        XCTAssertTrue(ledger.records.isEmpty)
        XCTAssertEqual(ledger.processedWebDAVSnapshotIDs, ["snap-1"])
        XCTAssertTrue(ledger.pendingWebDAVUpload)
    }

    func testSyncSnapshotSelectionAndErrorClassification() {
        let files = [
            WebDAVBackupFile(filename: "2026-12-10T02-00-00-000Z---(114)[SyncV4][Mac][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-10T01-55-00-000Z---(114)[SyncV4][Android][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-10T01-50-00-000Z---(114)[SyncV4][Mac][自].json", size: 15_000_000, lastModified: ""),
            WebDAVBackupFile(filename: "2026-12-09T10-00-00-000Z---(114)[SyncV4][Web][自].json", size: 15_000_000, lastModified: "")
        ]
        let selected = SyncCoordinator.selectSnapshotsToRead(
            recentAutomaticFiles: files,
            hasLocalRecords: true,
            lastSnapshotFilename: "2026-12-01T09-46-00-000Z---(114)[SyncV4][Mac][自].json",
            processedFilenames: []
        )
        XCTAssertEqual(selected.map(\.filename), [files[0].filename, files[1].filename])

        let timeoutMessage = SyncCoordinator.errorMessage(for: [.download(WebDAVError.networkError(URLError(.timedOut)))])
        XCTAssertFalse(timeoutMessage.contains("密钥"))
        XCTAssertFalse(timeoutMessage.contains("解密"))
        XCTAssertTrue(timeoutMessage.contains("超时"))

        let decryptMessage = SyncCoordinator.errorMessage(for: [.decrypt])
        XCTAssertTrue(decryptMessage.contains("同步密钥"))

        XCTAssertTrue(WebDAVClient.isRetryableError(WebDAVError.networkError(URLError(.timedOut))))
        XCTAssertFalse(WebDAVClient.isRetryableError(WebDAVError.unauthorized))
        XCTAssertFalse(WebDAVClient.isRetryableError(WebDAVError.networkError(URLError(.cancelled))))
    }

    func testLossyCardImagesAndEmptyCountryBankDecoding() throws {
        let json = """
        {
          "id": "resilient-card",
          "cardNumber": "4111111111111111",
          "cardImages": [
            {"id": "ok", "data": "data:image/png;base64,AQID", "name": "front.png", "createdAt": 100},
            "bad-item",
            {"id": "missing-data"}
          ]
        }
        """
        let card = try JSONDecoder().decode(SharedCard.self, from: Data(json.utf8))
        XCTAssertEqual(card.country, "")
        XCTAssertEqual(card.bank, "")
        XCTAssertEqual(card.cardImages.map(\.id), ["ok"])
    }

    func testCardEditingSyncsSharedLimitPreservesPeerLastTimeAndRollsOverAnnualFee() throws {
        let calendar = Calendar.current
        let now = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 10, hour: 12)))
        let initialAnnual = DateCalculator.timestamp(from: now.addingTimeInterval(15 * 86400))
        let peerLastTime = DateCalculator.timestamp(from: now.addingTimeInterval(-30 * 86400))
        let original = SharedCard(
            id: "c1", country: "中国", bank: "招商银行", cardNumber: "4111111111110001",
            type: "CNY", limit: 20_000, isQualified: "2",
            nextAnnualFeeCollectionTime: initialAnnual, lastTime: nil, isSharedLimit: true
        )
        let peer = SharedCard(
            id: "c2", country: "中国", bank: "招商银行 (Visa)", cardNumber: "4111111111110002",
            type: "CNY", limit: 20_000, isQualified: "2",
            nextAnnualFeeCollectionTime: initialAnnual, lastTime: peerLastTime, isSharedLimit: true
        )
        var edited = original
        edited.limit = 50_000
        edited.isQualified = "1"
        edited.bank = "招商银行新名"

        let updated = CardEditing.applySubmission(edited, previous: original, to: [original, peer], now: now)
        let updatedOriginal = try XCTUnwrap(updated.first { $0.id == "c1" })
        let updatedPeer = try XCTUnwrap(updated.first { $0.id == "c2" })

        XCTAssertEqual(updatedOriginal.nextAnnualFeeCollectionTime, DateCalculator.timestampByAddingOneYear(initialAnnual))
        XCTAssertEqual(updatedPeer.bank, "招商银行新名")
        XCTAssertEqual(updatedPeer.limit, 50_000)
        XCTAssertEqual(updatedPeer.lastTime, peerLastTime)
    }

    func testCryptoSyncV4EmptyPlaintextAndBoundsValidation() throws {
        let password = "MySyncPassword123!"
        let encryptedEmpty = try CryptoManager.encryptSyncEnvelopeV4(plainText: "", password: password)
        XCTAssertEqual(try CryptoManager.decryptSyncEnvelopeV4(envelopeText: encryptedEmpty, password: password), "")

        let validSalt = Data(repeating: 1, count: 16).base64EncodedString()
        let validIV = Data(repeating: 2, count: 12).base64EncodedString()
        let badEnvelope = """
        {"schemaVersion":"4.0.0","encryption":{"algorithm":"AES-256-GCM","kdf":"PBKDF2-HMAC-SHA256","iterations":5000000,"salt":"\(validSalt)","iv":"\(validIV)"},"ciphertext":"\(Data(repeating: 3, count: 16).base64EncodedString())"}
        """
        XCTAssertThrowsError(try CryptoManager.decryptSyncEnvelopeV4(envelopeText: badEnvelope, password: password))
    }
}

final class CardFutureFieldsTests: XCTestCase {
    private func fixtureData() throws -> Data {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "unknown-fields", withExtension: "json", subdirectory: "fixtures"))
        return try Data(contentsOf: url)
    }
    func testCardAndImageFieldsSurviveEditingAndCodableRoundTrip() throws {
        let data = try fixtureData()
        let input = try JSONDecoder().decode([String: CardJSONValue].self, from: data)
        var card = try JSONDecoder().decode(SharedCard.self, from: data)
        card.alias = "edited"
        let encoded = try JSONEncoder().encode(card)
        let output = try JSONDecoder().decode([String: CardJSONValue].self, from: encoded)
        XCTAssertEqual(output["futureProgram"], input["futureProgram"])
        XCTAssertEqual(output["futureNull"], .null)
        XCTAssertEqual(card.cardImages.first?.extraFields["futureImage"], .object(["rotation": .number(90), "labels": .array([.string("one"), .string("two")])]))
        for key in ["showCVV", "_localOnly", "legacyId", "extraFields"] { XCTAssertNil(output[key]) }
        XCTAssertNil(card.cardImages.first?.extraFields["showCVV"])
        XCTAssertEqual(try JSONDecoder().decode(SharedCard.self, from: encoded), card)
    }
    func testOpaqueFieldsNeverOverrideKnownFieldsOrIntroducePrototypeKeys() throws {
        var card = SharedCard(id: "real", country: "", bank: "", cardNumber: "")
        card.extraFields = ["id": .string("shadow"), "limit": .number(999), "constructor": .string("bad"), "future": .null]
        let output = try JSONDecoder().decode([String: CardJSONValue].self, from: JSONEncoder().encode(card))
        XCTAssertEqual(output["id"], .string("real"))
        XCTAssertEqual(output["limit"], .number(0))
        XCTAssertNil(output["constructor"])
        XCTAssertEqual(output["future"], .null)
    }
    func testSyncRecordRoundTripPreservesOpaqueFields() throws {
        let card = try JSONDecoder().decode(SharedCard.self, from: fixtureData())
        let record = CardSyncRecord.activeUsingCardTimestamp(card)
        let decoded = try JSONDecoder().decode(CardSyncRecord.self, from: JSONEncoder().encode(record))
        XCTAssertEqual(decoded.card?.extraFields, card.extraFields)
        XCTAssertEqual(decoded.card?.cardImages, card.cardImages)
    }
}

final class EditableOptionLogicTests: XCTestCase {
    func testShowsFullOptionsOnFocusFiltersOnTypingAndAllowsCreatingNewValues() {
        let manyBanks = (1...60).map { "示例银行\($0)" } + ["招商银行", "中信银行"]
        // 聚焦未输入筛选词时直接返回全部选项（不再截断为前 40 项），且不显示新建项
        let initial = WalletEditableOptionLogic.filteredOptions(input: "招商银行", options: manyBanks, isFiltering: false)
        XCTAssertEqual(initial.count, manyBanks.count)
        XCTAssertFalse(WalletEditableOptionLogic.canCreateCustom(input: "招商银行", options: manyBanks, isFiltering: false))

        // 实时输入匹配
        let matched = WalletEditableOptionLogic.filteredOptions(input: "招商", options: manyBanks, isFiltering: true)
        XCTAssertEqual(matched, ["招商银行"])
        XCTAssertTrue(WalletEditableOptionLogic.canCreateCustom(input: "招商", options: manyBanks, isFiltering: true))

        // 输入不存在的值时新建并可直接提交
        let unknown = WalletEditableOptionLogic.filteredOptions(input: "  新锐银行  ", options: manyBanks, isFiltering: true)
        XCTAssertTrue(unknown.isEmpty)
        XCTAssertTrue(WalletEditableOptionLogic.canCreateCustom(input: "  新锐银行  ", options: manyBanks, isFiltering: true))
        XCTAssertEqual(
            WalletEditableOptionLogic.committedValue(input: "  新锐银行  ", options: manyBanks, isFiltering: true),
            "新锐银行"
        )

        // 币种大小写不敏感精确匹配时不重复新建，并支持按展示名称搜索
        let currencies = ["CNY", "USD", "HKD"]
        let labels: (String) -> String = { $0 == "HKD" ? "HKD · 港元" : $0 }
        XCTAssertFalse(WalletEditableOptionLogic.canCreateCustom(input: "hkd", options: currencies, isFiltering: true, uppercase: true))
        XCTAssertEqual(
            WalletEditableOptionLogic.committedValue(input: "hkd", options: currencies, isFiltering: true, uppercase: true, displayLabel: labels),
            "HKD"
        )
        XCTAssertEqual(
            WalletEditableOptionLogic.filteredOptions(input: "港元", options: currencies, isFiltering: true, uppercase: true, displayLabel: labels),
            ["HKD"]
        )
    }
}
