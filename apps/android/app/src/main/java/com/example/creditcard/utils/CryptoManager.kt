package com.example.creditcard.utils

import android.os.Build
import android.util.Base64
import com.example.creditcard.data.SyncEncryptedEnvelope
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.PKCS5S2ParametersGenerator
import org.bouncycastle.crypto.params.KeyParameter
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 信用卡数据加解密管理工具类
 * 与 Web 端及 Mac 端 CryptoJS/OpenSSL AES 算法 100% 互通
 */
object CryptoManager {
    private const val DEFAULT_PASSWORD = "defAult.@.Password."
    private val MAGIC_NUMBER = "Salted__".toByteArray(Charsets.UTF_8)
    private const val SYNC_V4_SCHEMA_VERSION = "4.0.0"
    private const val SYNC_V4_MIN_ITERATIONS = 100_000
    private const val SYNC_V4_MAX_ITERATIONS = 2_000_000
    private const val SYNC_V4_SALT_BYTES = 16
    private const val SYNC_V4_IV_BYTES = 12
    private const val SYNC_V4_TAG_BYTES = 16

    /**
     * 还原 OpenSSL EVP_BytesToKey / CryptoJS 密钥派生算法
     * 派生出 48 字节数据 (32 字节 Key + 16 字节 IV)
     */
    private fun deriveKeyAndIV(password: String, salt: ByteArray): Pair<ByteArray, ByteArray> {
        val keyAndIV = ByteArray(48)
        var lastDigest = ByteArray(0)
        val passwordBytes = password.toByteArray(Charsets.UTF_8)

        var offset = 0
        val md = MessageDigest.getInstance("MD5")
        while (offset < 48) {
            md.reset()
            md.update(lastDigest)
            md.update(passwordBytes)
            md.update(salt)
            lastDigest = md.digest()

            val bytesToCopy = minOf(lastDigest.size, 48 - offset)
            System.arraycopy(lastDigest, 0, keyAndIV, offset, bytesToCopy)
            offset += bytesToCopy
        }

        val key = keyAndIV.copyOfRange(0, 32)
        val iv = keyAndIV.copyOfRange(32, 48)
        return Pair(key, iv)
    }

    /**
     * 100% 互通解密 Web/Mac 端 CryptoJS 生成的 AES 密文
     *
     * @param cipherText 加密密文（带 default: 或 encrypted: 前缀）
     * @param password 自定义密码（若前缀是 encrypted:，该值必填）
     * @return 解密后的原始 JSON 字符串
     */
    fun decrypt(cipherText: String, password: String? = null): String {
        // 过滤由于数据传输或 JSON 包装产生的两侧双引号、空白和换行符，进行极致清洗
        val cleanCipher = cipherText.trim().removeSurrounding("\"")
        val isDefault = cleanCipher.startsWith("default:")
        val isEncrypted = cleanCipher.startsWith("encrypted:")

        if (!isDefault && !isEncrypted) {
            throw IllegalArgumentException("密文损坏：魔数验证失败")
        }

        // 剥离前缀
        val prefixLength = if (isDefault) 8 else 10
        val actualBase64 = cleanCipher.substring(prefixLength).trim()
        val decodedBytes = Base64.decode(actualBase64, Base64.DEFAULT)

        // 校验 OpenSSL "Salt__" 头 (8 字节魔数: 0x53616c7465645f5f)
        if (decodedBytes.size <= 16 || !decodedBytes.copyOfRange(0, 8).contentEquals(MAGIC_NUMBER)) {
            throw IllegalArgumentException("密文损坏：不是 CryptoJS 格式")
        }

        // 提取盐值 (8 字节) 和真正密文
        val salt = decodedBytes.copyOfRange(8, 16)
        val encryptedData = decodedBytes.copyOfRange(16, decodedBytes.size)

        // 决定使用默认密码还是自定义密码
        val activePassword = if (isDefault) {
            DEFAULT_PASSWORD
        } else {
            password ?: throw IllegalArgumentException("请输入自定义解密密码")
        }

        // 派生 Key 和 IV
        val (key, iv) = deriveKeyAndIV(activePassword, salt)

        // 执行 AES/CBC/PKCS5Padding 解密
        try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            val decryptedBytes = cipher.doFinal(encryptedData)
            return String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            throw IllegalArgumentException("解密失败，可能密码错误或数据损坏", e)
        }
    }

    /**
     * 生成兼容 CryptoJS 格式的 AES 密文，供同步或导出使用
     *
     * @param plainText 要加密的 JSON 原始字符串
     * @param password 自定义加密密码，留空则使用内置默认密码
     * @return 加密密文（自动加上前缀）
     */
    fun encrypt(plainText: String, password: String? = null): String {
        val isDefault = password.isNullOrEmpty()
        val activePassword = if (isDefault) DEFAULT_PASSWORD else password

        // 生成 8 字节随机盐值
        val salt = ByteArray(8)
        SecureRandom().nextBytes(salt)

        // 派生 Key 和 IV
        val (key, iv) = deriveKeyAndIV(activePassword, salt)

        // 执行 AES/CBC/PKCS5Padding 加密
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val encryptedData = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        // 拼装 OpenSSL 密文结构: MagicNumber (8字节) + Salt (8字节) + EncryptedBytes
        val outputBytes = ByteArray(MAGIC_NUMBER.size + salt.size + encryptedData.size)
        System.arraycopy(MAGIC_NUMBER, 0, outputBytes, 0, MAGIC_NUMBER.size)
        System.arraycopy(salt, 0, outputBytes, MAGIC_NUMBER.size, salt.size)
        System.arraycopy(encryptedData, 0, outputBytes, MAGIC_NUMBER.size + salt.size, encryptedData.size)

        val base64Cipher = Base64.encodeToString(outputBytes, Base64.NO_WRAP)
        val prefix = if (isDefault) "default:" else "encrypted:"
        return "$prefix$base64Cipher"
    }

    internal fun deriveSyncV4Key(password: String, salt: ByteArray, iterations: Int): ByteArray {
        // API 26+ ASCII 密钥走原生 BoringSSL/Conscrypt 加速，非 ASCII 或旧系统自动回退 BouncyCastle。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && password.all { it.code < 128 }) {
            val chars = password.toCharArray()
            val spec = PBEKeySpec(chars, salt, iterations, 256)
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } catch (_: Exception) {
                // 回退至 BouncyCastle 实现
            } finally {
                chars.fill('\u0000')
                spec.clearPassword()
            }
        }
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        return try {
            val generator = PKCS5S2ParametersGenerator(SHA256Digest())
            generator.init(passwordBytes, salt, iterations)
            (generator.generateDerivedParameters(256) as KeyParameter).key
        } finally {
            passwordBytes.fill(0)
        }
    }

    fun decryptSyncEnvelopeV4(rawEnvelope: String, password: String): String {
        val normalizedPassword = password.trim()
        require(normalizedPassword.isNotEmpty()) { "请输入同步加密密码" }

        val envelope = AppJson.json.decodeFromString(SyncEncryptedEnvelope.serializer(), rawEnvelope)
        if (envelope.schemaVersion != SYNC_V4_SCHEMA_VERSION ||
            envelope.encryption.algorithm != "AES-256-GCM" ||
            envelope.encryption.kdf != "PBKDF2-HMAC-SHA256"
        ) {
            throw IllegalArgumentException("不是有效的云同步加密文件")
        }

        if (envelope.encryption.iterations !in SYNC_V4_MIN_ITERATIONS..SYNC_V4_MAX_ITERATIONS) {
            throw IllegalArgumentException("云同步加密参数无效")
        }

        val salt = try {
            Base64.decode(envelope.encryption.salt, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("云同步加密数据格式无效", e)
        }
        val iv = try {
            Base64.decode(envelope.encryption.iv, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("云同步加密数据格式无效", e)
        }
        val ciphertext = try {
            Base64.decode(envelope.ciphertext, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("云同步加密数据格式无效", e)
        }

        if (salt.size != SYNC_V4_SALT_BYTES || iv.size != SYNC_V4_IV_BYTES || ciphertext.size < SYNC_V4_TAG_BYTES) {
            throw IllegalArgumentException("云同步加密参数无效")
        }

        val key = deriveSyncV4Key(normalizedPassword, salt, envelope.encryption.iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            throw IllegalArgumentException("云同步解密失败，请检查同步密钥是否正确", e)
        } finally {
            key.fill(0)
        }
    }
}
