package com.example.creditcard.utils

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.creditcard.data.CardSyncRecord
import com.example.creditcard.data.SharedCard
import com.example.creditcard.data.SyncEncryptedEnvelope
import com.example.creditcard.data.SyncEncryptionMetadata
import com.example.creditcard.data.SyncSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 34])
class SyncV4CryptoTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun deriveSyncV4KeyMatchesStandardPbkdf2HmacSha256Vector() {
        val derived = CryptoManager.deriveSyncV4Key(
            password = "password",
            salt = "salt".toByteArray(Charsets.UTF_8),
            iterations = 1
        )
        val hex = derived.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", hex)
    }

    @Test
    fun syncV4RoundTripWorksOnMinSdk23AndModernSdk() {
        val snapshot = SyncSnapshot(
            generatedAt = "2026-01-01T00:00:00Z",
            records = listOf(
                CardSyncRecord(
                    cardId = "card-v4",
                    changedAt = "2026-01-01T00:00:00Z",
                    state = "active",
                    card = SharedCard(id = "card-v4", bank = "测试银行", alias = "API23 兼容卡")
                )
            )
        )
        val dir = File(context.cacheDir, "sync-v4-crypto-test")
        SyncUpload.prepare(dir, snapshot, "sync-test-secret").use { upload ->
            val rawEnvelope = upload.file.readText()
            val decrypted = CryptoManager.decryptSyncEnvelopeV4(rawEnvelope, "sync-test-secret")
            val restored = AppJson.json.decodeFromString(SyncSnapshot.serializer(), decrypted)
            assertEquals(snapshot, restored)
        }
    }

    @Test
    fun decryptSyncEnvelopeV4RejectsInvalidParameterBounds() {
        val validSalt = Base64.encodeToString(ByteArray(16) { 1 }, Base64.NO_WRAP)
        val validIv = Base64.encodeToString(ByteArray(12) { 2 }, Base64.NO_WRAP)
        val validCiphertext = Base64.encodeToString(ByteArray(32) { 3 }, Base64.NO_WRAP)

        val invalidEnvelopes = listOf(
            // iterations below minimum
            SyncEncryptedEnvelope(
                encryption = SyncEncryptionMetadata(iterations = 99_999, salt = validSalt, iv = validIv),
                ciphertext = validCiphertext
            ),
            // iterations above maximum
            SyncEncryptedEnvelope(
                encryption = SyncEncryptionMetadata(iterations = 2_000_001, salt = validSalt, iv = validIv),
                ciphertext = validCiphertext
            ),
            // salt != 16 bytes
            SyncEncryptedEnvelope(
                encryption = SyncEncryptionMetadata(
                    iterations = 310_000,
                    salt = Base64.encodeToString(ByteArray(8) { 1 }, Base64.NO_WRAP),
                    iv = validIv
                ),
                ciphertext = validCiphertext
            ),
            // iv != 12 bytes
            SyncEncryptedEnvelope(
                encryption = SyncEncryptionMetadata(
                    iterations = 310_000,
                    salt = validSalt,
                    iv = Base64.encodeToString(ByteArray(8) { 2 }, Base64.NO_WRAP)
                ),
                ciphertext = validCiphertext
            ),
            // ciphertext < 16 bytes (GCM tag size)
            SyncEncryptedEnvelope(
                encryption = SyncEncryptionMetadata(iterations = 310_000, salt = validSalt, iv = validIv),
                ciphertext = Base64.encodeToString(ByteArray(15) { 3 }, Base64.NO_WRAP)
            )
        )

        invalidEnvelopes.forEach { envelope ->
            val raw = AppJson.json.encodeToString(SyncEncryptedEnvelope.serializer(), envelope)
            assertThrows(IllegalArgumentException::class.java) {
                CryptoManager.decryptSyncEnvelopeV4(raw, "sync-test-secret")
            }
        }
    }
}
