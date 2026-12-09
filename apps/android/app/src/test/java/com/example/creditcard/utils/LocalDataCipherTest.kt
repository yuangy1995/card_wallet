package com.example.creditcard.utils
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.PKCS5S2ParametersGenerator
import org.bouncycastle.crypto.params.KeyParameter
import org.junit.Assert.*
import org.junit.Test

class LocalDataCipherTest {
    private fun cipher(): LocalRecordCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return AesLocalRecordCipher { key }
    }
    @Test fun randomIVAndAuthenticatedPurpose() {
        val cipher = cipher(); val original = "synthetic-card-payload".toByteArray()
        val a = cipher.seal(original, "card/1"); val b = cipher.seal(original, "card/1")
        assertFalse(a.contentEquals(b)); assertArrayEquals(original, cipher.open(a, "card/1"))
        assertThrows(Exception::class.java) { cipher.open(a, "card/2") }
        a[a.lastIndex] = (a.last().toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { cipher.open(a, "card/1") }
        assertThrows(Exception::class.java) { cipher().open(b, "card/1") }
    }
    @Test fun localTimesRemainMonotonicWithinSameMillisecond() {
        val now = 1789700000000L
        val a = SyncTime.nextMillis(SyncTime.isoFromMillis(now), now)
        val b = SyncTime.nextMillis(SyncTime.isoFromMillis(a), now)
        assertEquals(now + 1, a); assertEquals(now + 2, b)
    }

    @Test fun envelopeCipherRoundTripLegacyFallbackAndLockClear() {
        val master = cipher()
        val tempDir = Files.createTempDirectory("dek-test").toFile()
        try {
            val dekFile = File(tempDir, "local.dek")
            val envCipher = EnvelopeLocalRecordCipher(master, dekFile, "dek-wrap-v2/test", dekFile.absolutePath)

            // 1. 新数据走 ENV2 信封加密
            val payload = "envelope-encrypted-card-json".toByteArray()
            val sealedV2 = envCipher.seal(payload, "cards/1")
            assertTrue(dekFile.exists())
            assertEquals('E'.code.toByte(), sealedV2[0])
            assertArrayEquals(payload, envCipher.open(sealedV2, "cards/1"))

            // 2. 清除内存 DEK 缓存后，仍可透明从磁盘解封 DEK 读取
            EnvelopeLocalRecordCipher.clearCachedDeks()
            assertArrayEquals(payload, envCipher.open(sealedV2, "cards/1"))

            // 3. 旧版主密钥直接加密的 v1 密文可无缝读取
            val legacyV1 = master.seal(payload, "cards/legacy")
            assertArrayEquals(payload, envCipher.open(legacyV1, "cards/legacy"))

            // 4. 篡改密文或错误 purpose 必须失败
            assertThrows(Exception::class.java) { envCipher.open(sealedV2, "cards/wrong") }
            sealedV2[sealedV2.lastIndex] = (sealedV2.last().toInt() xor 1).toByte()
            assertThrows(Exception::class.java) { envCipher.open(sealedV2, "cards/1") }
        } finally {
            EnvelopeLocalRecordCipher.clearCachedDeks()
            tempDir.deleteRecursively()
        }
    }

    @Test fun nativePbkdf2MatchesBouncyCastleReference() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val password = "SyncPassword123!"
        val rounds = 1000
        val expected = PKCS5S2ParametersGenerator(SHA256Digest()).run {
            init(password.toByteArray(Charsets.UTF_8), salt, rounds)
            (generateDerivedParameters(256) as KeyParameter).key
        }
        assertArrayEquals(expected, CryptoManager.deriveSyncV4Key(password, salt, rounds))
        assertArrayEquals(expected, PinCredential.derive(password, salt, rounds))
    }
}
