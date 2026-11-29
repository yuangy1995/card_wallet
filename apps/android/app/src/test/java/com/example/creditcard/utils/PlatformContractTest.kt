package com.example.creditcard.utils

import com.example.creditcard.data.SharedCard
import com.example.creditcard.data.CardSyncRecord
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlatformContractTest {
    private fun cases(name: String): JsonArray {
        val input = checkNotNull(javaClass.classLoader?.getResourceAsStream("$name.json"))
        return input.bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonArray }
    }
    @Test fun creditPoolsAreOrderIndependent() {
        cases("credit-limits").forEach { value ->
            val item = value.jsonObject
            val cards = AppJson.json.decodeFromJsonElement<List<SharedCard>>(item.getValue("cards"))
            val expected = item.getValue("expected").jsonObject.mapValues { it.value.jsonPrimitive.double }
            assertEquals(item.getValue("name").toString(), expected, WalletCardRules.creditLimits(cards))
            assertEquals(expected, WalletCardRules.creditLimits(cards.reversed()))
        }
    }
    @Test fun datesUseActualMonthEnd() {
        cases("billing-dates").forEach { value ->
            val item = value.jsonObject
            val card = AppJson.json.decodeFromJsonElement<SharedCard>(item.getValue("card"))
            val today = LocalDate.parse(item.getValue("today").jsonPrimitive.content)
            assertEquals(item.getValue("name").toString(), item.getValue("expected").jsonPrimitive.int, WalletCardRules.interestFreeDays(card, today))
        }
    }
    @Test fun syncPermutationIdempotenceAndRoundTrip() {
        fun outcomes(records: List<CardSyncRecord>) = records.map {
            buildJsonObject { put("cardId", it.cardId); put("state", it.state); put("mutationId", it.mutationId) }
        }
        cases("sync-cases").forEach { value ->
            val item = value.jsonObject
            val collections = AppJson.json.decodeFromJsonElement<List<List<CardSyncRecord>>>(item.getValue("collections"))
            val expected = item.getValue("expected").jsonArray.toList()
            val merged = SyncMergeEngine.merge(*collections.toTypedArray())
            assertEquals(expected, outcomes(merged))
            assertEquals(expected, outcomes(SyncMergeEngine.merge(*collections.reversed().toTypedArray())))
            assertEquals(expected, outcomes(SyncMergeEngine.merge(merged, merged)))
            val decoded = AppJson.json.decodeFromString<List<CardSyncRecord>>(AppJson.json.encodeToString(merged))
            assertEquals(expected, outcomes(SyncMergeEngine.merge(decoded)))
        }
    }
    @org.junit.Test fun commonSearchAndSorting() {
        val search = cases("search")
        search.forEach { value ->
            val item = value.jsonObject
            val cards = AppJson.json.decodeFromJsonElement<List<SharedCard>>(item.getValue("cards"))
            val expected = item.getValue("expected").jsonArray.map { it.jsonPrimitive.content }
            assertEquals(expected, cards.filter { WalletCardRules.matches(it, item.getValue("query").jsonPrimitive.content) }.map { it.id }.sorted())
        }
        cases("sorting").forEach { value ->
            val item = value.jsonObject
            val cards = AppJson.json.decodeFromJsonElement<List<SharedCard>>(item.getValue("cards"))
            val expected = item.getValue("expected").jsonArray.map { it.jsonPrimitive.content }
            val key = item.getValue("key").jsonPrimitive.content
            val day = LocalDate.parse(item.getValue("today").jsonPrimitive.content)
            assertEquals(expected, WalletCardRules.sorted(cards, key, day).map { it.id })
            assertEquals(expected, WalletCardRules.sorted(cards.reversed(), key, day).map { it.id })
        }
    }
    @Test fun imageLimitsAndExistingImagePreservation() {
        val input = checkNotNull(javaClass.classLoader?.getResourceAsStream("card-images.json"))
        val spec = input.bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonObject }
        assertEquals(20, CardImageCodec.MAX_COUNT)
        assertEquals(10485760, CardImageCodec.MAX_INPUT_BYTES)
        assertEquals(2097152, CardImageCodec.MAX_STORED_BYTES)
        spec.getValue("appendCases").jsonArray.forEach { value ->
            val c=value.jsonObject
            assertEquals(c.getValue("expected").jsonPrimitive.boolean, CardImageCodec.canAppend(c.getValue("existing").jsonPrimitive.int,c.getValue("incoming").jsonPrimitive.int))
        }
    }
    @Test fun annualConfirmationUsesCommonCases() {
        cases("annual-fees").forEach { value ->
            val c=value.jsonObject
            val card=SharedCard(id=c.getValue("id").jsonPrimitive.content, cardCategory=c.getValue("cardCategory").jsonPrimitive.content,
                isQualified=c.getValue("isQualified").jsonPrimitive.content, nextAnnualFeeCollectionTime=c.getValue("nextAnnualFeeCollectionTime").jsonPrimitive.long,
                cardImages=listOf(com.example.creditcard.data.CardImageAsset(id="existing",data="preserved")))
            val result=CardReminderRules.confirmAnnualFeeQualified(card,c.getValue("now").jsonPrimitive.long)
            assertEquals(c.getValue("expectedStatus").jsonPrimitive.content,result.isQualified)
            assertEquals(c.getValue("expectedDate").jsonPrimitive.long,result.nextAnnualFeeCollectionTime)
            assertEquals(card.cardImages,result.cardImages)
        }
    }

    @Test fun crossMonthDueDateAndEndOfMonthExpiryRules() {
        val crossMonthCard = SharedCard(
            id = "cross-month",
            cardCategory = "credit",
            accountBillDate = "20",
            dueDate = "10"
        )
        val reminders = CardReminderRules.billingCycleReminders(crossMonthCard, today = LocalDate.of(2026, 1, 5))
        val repayment = reminders.single { it.kind == BillingCycleReminderKind.REPAYMENT }
        assertEquals(LocalDate.of(2026, 1, 10), repayment.date)
        assertEquals(5, repayment.days)

        val sameDayCard = SharedCard(
            id = "same-day",
            cardCategory = "credit",
            accountBillDate = "15",
            dueDate = "15"
        )
        val sameDayReminders = CardReminderRules.billingCycleReminders(sameDayCard, today = LocalDate.of(2026, 3, 15))
        assertEquals(LocalDate.of(2026, 3, 15), sameDayReminders.single { it.kind == BillingCycleReminderKind.BILL }.date)
        assertEquals(LocalDate.of(2026, 3, 15), sameDayReminders.single { it.kind == BillingCycleReminderKind.REPAYMENT }.date)
        val nextDayReminders = CardReminderRules.billingCycleReminders(sameDayCard, today = LocalDate.of(2026, 3, 16))
        assertTrue(nextDayReminders.isEmpty())

        assertEquals(CardExpiryStatus.SOON_EXPIRING, CardReminderRules.cardExpiryStatus("03/26", LocalDate.of(2026, 3, 31)))
        assertEquals(CardExpiryStatus.EXPIRED, CardReminderRules.cardExpiryStatus("03/26", LocalDate.of(2026, 4, 1)))
        assertEquals(CardExpiryStatus.SOON_EXPIRING, CardReminderRules.cardExpiryStatus("2026-03", LocalDate.of(2026, 3, 31)))
        assertEquals(CardExpiryStatus.EXPIRED, CardReminderRules.cardExpiryStatus("2026-03", LocalDate.of(2026, 4, 1)))
    }

    @Test fun bilingualNetworkSearchAndEmvExpiryScan() {
        val visa = SharedCard(id = "v", cardNumber = "4111111111111111")
        val mc = SharedCard(id = "m", cardNumber = "5500000000000004")
        val amex = SharedCard(id = "a", cardNumber = "378282246310005")
        val union = SharedCard(id = "u", cardNumber = "6225888888881234")
        val discover = SharedCard(id = "d", cardNumber = "6011111111111117")
        val diners = SharedCard(id = "dn", cardNumber = "30569309025904")
        val jcb = SharedCard(id = "j", cardNumber = "3530111333300000")

        assertTrue(WalletCardRules.matches(visa, "维萨") && WalletCardRules.matches(visa, "Visa"))
        assertTrue(WalletCardRules.matches(mc, "万事达") && WalletCardRules.matches(mc, "MasterCard"))
        assertTrue(WalletCardRules.matches(amex, "美国运通") && WalletCardRules.matches(amex, "Amex"))
        assertTrue(WalletCardRules.matches(union, "银联") && WalletCardRules.matches(union, "UnionPay"))
        assertTrue(WalletCardRules.matches(discover, "发现") && WalletCardRules.matches(discover, "Discover"))
        assertTrue(WalletCardRules.matches(diners, "大莱") && WalletCardRules.matches(diners, "Diners Club"))
        assertTrue(WalletCardRules.matches(jcb, "JCB"))

        assertEquals("12/29", EmvCardReader.findExpiry("5F2401FF005F24032912319000"))
    }
}
