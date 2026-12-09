import XCTest
@testable import CreditCardMac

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

        XCTAssertTrue(LocalCardPreferences.startupReminderPopupEnabled(defaults: defaults))
        LocalCardPreferences.setStartupReminderPopupEnabled(false, defaults: defaults)
        XCTAssertFalse(LocalCardPreferences.startupReminderPopupEnabled(defaults: defaults))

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

        // 旧版显式关闭启动提醒弹窗时，兼容沿用关闭年费与过期提醒
        LocalCardPreferences.setStartupReminderPopupEnabled(false, defaults: defaults)
        XCTAssertEqual(
            LocalCardPreferences.reminderPreferences(defaults: defaults),
            ReminderPreferences(bill: false, annual: false, expiry: false)
        )

        // 独立配置项生效且互不影响
        LocalCardPreferences.setBillReminderEnabled(true, defaults: defaults)
        LocalCardPreferences.setExpiryReminderEnabled(true, defaults: defaults)
        XCTAssertEqual(
            LocalCardPreferences.reminderPreferences(defaults: defaults),
            ReminderPreferences(bill: true, annual: false, expiry: true)
        )
    }

    func testCardImageOCRParsesNumberAndExpiry() {
        let result = CardImageOCR.parse(lines: ["VISA", "4111 1111 1111 1111", "VALID THRU 08/29"])
        XCTAssertEqual(result.cardNumber, "4111111111111111")
        XCTAssertEqual(result.valid, "08/29")
    }
    func testFavoriteFieldEncodesOnlyWhenTrueAndSurvivesSyncRecordRoundTrip() throws {
        var card = SharedCard(id: "fav-1", country: "CN", bank: "Test Bank", cardNumber: "4111111111111111")
        let defaultJSON = try JSONDecoder().decode([String: CardJSONValue].self, from: JSONEncoder().encode(card))
        XCTAssertNil(defaultJSON["isFavorite"])

        card.isFavorite = true
        let favoritedData = try JSONEncoder().encode(card)
        let favoritedJSON = try JSONDecoder().decode([String: CardJSONValue].self, from: favoritedData)
        XCTAssertEqual(favoritedJSON["isFavorite"], .bool(true))

        let decodedRecord = try JSONDecoder().decode(CardSyncRecord.self, from: JSONEncoder().encode(CardSyncRecord.legacyActive(card)))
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
        let file = directory.appendingPathComponent("sync-ledger-v4.json")
        let original = Data("invalid-ciphertext-do-not-replace".utf8)
        try original.write(to: file)
        let store = SyncLedgerStore(directory: directory)
        XCTAssertThrowsError(try store.load())
        XCTAssertEqual(try Data(contentsOf: file), original)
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
        let record = CardSyncRecord.legacyActive(card)
        let decoded = try JSONDecoder().decode(CardSyncRecord.self, from: JSONEncoder().encode(record))
        XCTAssertEqual(decoded.card?.extraFields, card.extraFields)
        XCTAssertEqual(decoded.card?.cardImages, card.cardImages)
    }
    func testLegacyDictionaryBackupImportPreservesOpaqueFields() throws {
        let raw = try XCTUnwrap(try JSONSerialization.jsonObject(with: fixtureData()) as? [String: Any])
        let migrated = DataMigrationManager.migrateSingleCard(raw)
        let original = try JSONDecoder().decode(SharedCard.self, from: fixtureData())
        XCTAssertEqual(migrated.extraFields, original.extraFields)
        XCTAssertEqual(migrated.cardImages.first?.extraFields, original.cardImages.first?.extraFields)
    }
    func testMigrationIgnoresNSNullDatesAndUsesEmptyCountryAndBank() {
        let migrated = DataMigrationManager.migrateSingleCard([
            "id": "null-dates",
            "cardNumber": "4111111111111111",
            "accountBillDate": NSNull(),
            "dueDate": NSNull()
        ])
        XCTAssertEqual(migrated.country, "")
        XCTAssertEqual(migrated.bank, "")
        XCTAssertEqual(migrated.accountBillDate, "")
        XCTAssertEqual(migrated.dueDate, "")
    }
}
