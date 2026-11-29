import XCTest
@testable import CreditCardMac

final class SyncMergeTests: XCTestCase {
    func testNewerEventWinsAndUpdatesActiveCardTimestamp() {
        let old = CardSyncRecord.active(card("one"), changedAt: "2026-05-26T10:00:00.000Z")
        let updated = CardSyncRecord.active(card("one", bank: "新银行"), changedAt: "2026-05-26T10:00:01.000Z")

        let merged = CardSyncMergeEngine.merge([[old], [updated]])

        XCTAssertEqual(merged.count, 1)
        XCTAssertEqual(merged[0].card?.bank, "新银行")
        XCTAssertEqual(merged[0].card?.lastModifyTime, DataMigrationManager.timestampMilliseconds(from: "2026-05-26T10:00:01.000Z"))
    }

    func testDeletionWinsAtSameTimeAndPreventsResurrection() {
        let active = CardSyncRecord.active(card("one"), changedAt: "2026-05-26T10:00:00.000Z")
        let deleted = CardSyncRecord.deleted(cardId: "one", changedAt: "2026-05-26T10:00:00.000Z")

        let merged = CardSyncMergeEngine.merge([[active], [deleted]])

        XCTAssertEqual(merged[0].state, .deleted)
        XCTAssertTrue(CardSyncMergeEngine.activeCards(from: merged).isEmpty)
    }

    func testSnapshotRoundTripIncludesTombstoneWithoutCardPayload() throws {
        let snapshot = WebDAVSyncSnapshotV4(
            source: "macos",
            records: [CardSyncRecord.deleted(cardId: "removed", changedAt: "2026-05-26T10:00:00.000Z")]
        )
        let data = try JSONEncoder().encode(snapshot)
        let decoded = try JSONDecoder().decode(WebDAVSyncSnapshotV4.self, from: data)

        XCTAssertEqual(decoded.schemaVersion, "4.0.0")
        XCTAssertEqual(decoded.records[0].state, .deleted)
        XCTAssertNil(decoded.records[0].card)
    }

    func testDecodedRecordNormalizesEmbeddedCardIdAndTimestamp() throws {
        let json = """
        {
          "cardId": "web-id",
          "mutationId": "mutation",
          "changedAt": "2026-05-26T10:00:00.000Z",
          "state": "active",
          "card": {
            "id": "stale-local-id",
            "country": "中国",
            "bank": "东亚银行",
            "cardNumber": "6224000000005468",
            "lastModifyTime": 0,
            "billingDaySpendingToNextBill": true,
            "isSharedLimit": true
          }
        }
        """

        let decoded = try JSONDecoder().decode(CardSyncRecord.self, from: Data(json.utf8))

        XCTAssertEqual(decoded.cardId, "web-id")
        XCTAssertEqual(decoded.card?.id, "web-id")
        XCTAssertEqual(decoded.card?.lastModifyTime, DataMigrationManager.timestampMilliseconds(from: "2026-05-26T10:00:00.000Z"))
    }

    func testLegacyMigrationPreservesCardIdAliasInsteadOfGeneratingNewID() {
        let migrated = DataMigrationManager.migrateSingleCard([
            "cardId": "stable-legacy-id",
            "country": "中国",
            "bank": "东亚银行",
            "cardNumber": "6224000000005468",
            "lastModifyTime": "2026-05-27T10:00:00.000Z"
        ])

        XCTAssertEqual(migrated.id, "stable-legacy-id")
    }

    func testSameCardNumberWithDifferentIDsDoesNotRekeyCardIdentity() {
        let local = CardSyncRecord.active(
            card("mac-id", bank: "东亚银行", cardNumber: "6224000000005468", limit: 50_000),
            changedAt: "2026-05-27T10:00:00.000Z"
        )
        let remote = CardSyncRecord.active(
            card("web-id", bank: "东亚银行", cardNumber: "6224000000005468", limit: 150_000),
            changedAt: "2026-05-26T10:00:00.000Z"
        )

        let merged = CardSyncMergeEngine.merge([[local], [remote]])
        let activeCards = CardSyncMergeEngine.activeCards(from: merged)

        XCTAssertEqual(activeCards.count, 2)
        XCTAssertTrue(activeCards.contains { $0.id == "mac-id" && $0.limit == 50_000 })
        XCTAssertTrue(activeCards.contains { $0.id == "web-id" && $0.limit == 150_000 })
    }

    func testSameIDCanUpdateCardNumberWithoutChangingIdentity() {
        let oldCard = CardSyncRecord.active(
            card("stable-id", cardNumber: "6224000000005468", limit: 90_000),
            changedAt: "2026-05-27T10:00:00.000Z"
        )
        let replacedCard = CardSyncRecord.active(
            card("stable-id", cardNumber: "6224000000009999", limit: 40_000),
            changedAt: "2026-05-27T11:00:00.000Z"
        )

        let merged = CardSyncMergeEngine.merge([[oldCard], [replacedCard]])
        let activeCards = CardSyncMergeEngine.activeCards(from: merged)

        XCTAssertEqual(activeCards.count, 1)
        XCTAssertEqual(activeCards.first?.id, "stable-id")
        XCTAssertEqual(activeCards.first?.cardNumber, "6224000000009999")
        XCTAssertEqual(activeCards.first?.limit, 40_000)
    }

    func testMergeDropsRecordsWithoutCardIdentity() {
        let valid = CardSyncRecord.active(card("valid"), changedAt: "2026-05-27T10:00:00.000Z")
        let invalid = CardSyncRecord.active(card(""), changedAt: "2026-05-27T11:00:00.000Z")

        let merged = CardSyncMergeEngine.merge([[valid, invalid]])

        XCTAssertEqual(merged.map(\.cardId), ["valid"])
    }

    func testDecodedLedgerNormalizesDuplicateRecords() throws {
        let json = """
        {
          "records": [
            {
              "cardId": "same",
              "mutationId": "old",
              "changedAt": "2026-05-27T10:00:00.000Z",
              "state": "active",
              "card": {
                "id": "same",
                "country": "中国",
                "bank": "旧银行",
                "cardNumber": "1234",
                "lastModifyTime": 0,
                "billingDaySpendingToNextBill": true,
                "isSharedLimit": true
              }
            },
            {
              "cardId": "same",
              "mutationId": "new",
              "changedAt": "2026-05-27T11:00:00.000Z",
              "state": "active",
              "card": {
                "id": "same",
                "country": "中国",
                "bank": "新银行",
                "cardNumber": "1234",
                "lastModifyTime": 0,
                "billingDaySpendingToNextBill": true,
                "isSharedLimit": true
              }
            }
          ]
        }
        """

        let ledger = try JSONDecoder().decode(SyncLedger.self, from: Data(json.utf8))

        XCTAssertEqual(ledger.records.count, 1)
        XCTAssertEqual(ledger.records.first?.card?.bank, "新银行")
    }

    func testMergeDropsMalformedActiveRecordWithoutCard() {
        let valid = CardSyncRecord.active(card("valid"), changedAt: "2026-05-27T10:00:00.000Z")
        let malformed = CardSyncRecord(
            cardId: "broken",
            mutationId: "m1",
            changedAt: "2026-05-27T11:00:00.000Z",
            state: .active,
            card: nil
        )

        let merged = CardSyncMergeEngine.merge([[valid, malformed]])

        XCTAssertEqual(merged.map(\.cardId), ["valid"])
    }

    func testLossyCardImagesDecodingKeepsValidImages() throws {
        let json = """
        {
          "id": "card-images-resilient",
          "country": "中国",
          "bank": "招商银行",
          "cardNumber": "4111111111111111",
          "cardImages": [
            {"id": "ok-1", "data": "data:image/png;base64,AQID", "name": "front.png", "createdAt": 100},
            "not-an-object",
            {"id": "bad-missing-data"},
            {"id": "ok-2", "data": "data:image/png;base64,BAUG", "name": "back.png", "createdAt": 200}
          ]
        }
        """

        let decoded = try JSONDecoder().decode(SharedCard.self, from: Data(json.utf8))

        XCTAssertEqual(decoded.cardImages.map(\.id), ["ok-1", "ok-2"])
    }

    func testMissingCountryAndBankDecodeAsEmptyStrings() throws {
        let json = """
        {
          "id": "empty-fields",
          "cardNumber": "4111111111111111",
          "limit": 10000
        }
        """

        let decoded = try JSONDecoder().decode(SharedCard.self, from: Data(json.utf8))

        XCTAssertEqual(decoded.country, "")
        XCTAssertEqual(decoded.bank, "")
    }

    func testWebDAVXMLParserPreservesChunkedLastModifiedSpacesAndParsesDate() throws {
        let parserDelegate = WebDAVXMLParser()
        let dummy = XMLParser(data: Data())
        parserDelegate.parser(dummy, didStartElement: "D:response", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, didStartElement: "D:href", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, foundCharacters: "/credit-card-backup/cards-backup-auto-2026-09-10T12-00-00-000Z.json")
        parserDelegate.parser(dummy, didEndElement: "D:href", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, didStartElement: "D:getlastmodified", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, foundCharacters: "Thu, 10 ")
        parserDelegate.parser(dummy, foundCharacters: "Sep 2026 ")
        parserDelegate.parser(dummy, foundCharacters: "12:00:00 GMT")
        parserDelegate.parser(dummy, didEndElement: "D:getlastmodified", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, didStartElement: "D:getcontentlength", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, foundCharacters: "420")
        parserDelegate.parser(dummy, didEndElement: "D:getcontentlength", namespaceURI: nil, qualifiedName: nil)
        parserDelegate.parser(dummy, didEndElement: "D:response", namespaceURI: nil, qualifiedName: nil)

        let file = try XCTUnwrap(parserDelegate.files.first)
        XCTAssertEqual(file.filename, "cards-backup-auto-2026-09-10T12-00-00-000Z.json")
        XCTAssertEqual(file.lastModified, "Thu, 10 Sep 2026 12:00:00 GMT")
        XCTAssertEqual(file.size, 420)
        let parsedDate = try XCTUnwrap(file.lastModifiedDate)
        let expectedDate = try XCTUnwrap(ISO8601DateFormatter().date(from: "2026-09-10T12:00:00Z"))
        XCTAssertEqual(parsedDate.timeIntervalSince1970, expectedDate.timeIntervalSince1970, accuracy: 1)
    }

    private func card(
        _ id: String,
        bank: String = "银行",
        cardNumber: String = "1234",
        limit: Double = 0
    ) -> SharedCard {
        SharedCard(id: id, country: "中国", bank: bank, cardNumber: cardNumber, limit: limit, lastModifyTime: 0)
    }
}
