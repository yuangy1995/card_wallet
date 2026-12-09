package com.example.creditcard.utils

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Local-only encryption. Never use this key or envelope for SyncV4/export files. */
interface LocalRecordCipher {
    fun seal(plaintext: ByteArray, purpose: String): ByteArray
    fun open(envelope: ByteArray, purpose: String): ByteArray
}

class AesLocalRecordCipher(private val key: (Boolean) -> SecretKey) : LocalRecordCipher {
    override fun seal(plaintext: ByteArray, purpose: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true)) // AndroidKeyStore generates the unique IV.
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        return cipher.iv + cipher.doFinal(plaintext)
    }
    override fun open(envelope: ByteArray, purpose: String): ByteArray {
        require(envelope.size >= 28) { "本地数据格式不完整；原数据已保留" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, envelope.copyOfRange(0, 12)))
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(envelope, 12, envelope.size - 12)
    }
}

/**
 * 信封加密（Envelope Encryption）包装层：
 * 使用主密钥（AndroidKeyStore）封装一次随机 256-bit DEK 并持久化密文；
 * 解锁期间将 DEK 缓存于进程内存，所有分片加解密走本机硬件指令集 AES-256-GCM，
 * 避免每片 64KB 重复触发 Binder/TEE 通信；锁定或重置时立即覆零并清除内存 DEK。
 * 读取时对旧版未封装密文（无 ENV2 魔数）保持 100% 透明兼容。
 */
internal class EnvelopeLocalRecordCipher(
    private val masterCipher: LocalRecordCipher,
    private val dekFile: File,
    private val dekPurpose: String,
    private val cacheKey: String
) : LocalRecordCipher {
    private val random = SecureRandom()

    override fun seal(plaintext: ByteArray, purpose: String): ByteArray {
        val dek = loadOrCreateDek(allowCreation = true)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        val body = cipher.doFinal(plaintext)
        val out = ByteArray(MAGIC.size + iv.size + body.size)
        System.arraycopy(MAGIC, 0, out, 0, MAGIC.size)
        System.arraycopy(iv, 0, out, MAGIC.size, iv.size)
        System.arraycopy(body, 0, out, MAGIC.size + iv.size, body.size)
        return out
    }

    override fun open(envelope: ByteArray, purpose: String): ByteArray {
        if (hasEnvelopeMagic(envelope)) {
            val dek = runCatching { loadOrCreateDek(allowCreation = false) }.getOrNull()
            if (dek != null) {
                try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(dek, "AES"),
                        GCMParameterSpec(128, envelope, MAGIC.size, 12)
                    )
                    cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
                    return cipher.doFinal(envelope, MAGIC.size + 12, envelope.size - MAGIC.size - 12)
                } catch (e: Exception) {
                    // 极小概率（2^-32）旧版随机 IV 碰巧与 ENV2 魔数一致时尝试旧版解密，仍失败则抛出原始异常
                    return runCatching { masterCipher.open(envelope, purpose) }.getOrElse { throw e }
                }
            }
            // 若 dekFile 不存在，先兼容尝试旧版主密钥（防 2^-32 随机 IV 碰撞），否则严格报错不清空数据
            return runCatching { masterCipher.open(envelope, purpose) }.getOrElse {
                error("未能读取本地加密密钥；请保留原数据并从备份恢复")
            }
        }
        return masterCipher.open(envelope, purpose)
    }

    private fun hasEnvelopeMagic(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size + 28) return false
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) return false
        }
        return true
    }

    private fun loadOrCreateDek(allowCreation: Boolean): ByteArray = synchronized(dekCacheLock) {
        dekCache[cacheKey]?.let { return@synchronized it }
        if (dekFile.exists()) {
            val wrapped = dekFile.readBytes()
            val unwrapped = masterCipher.open(wrapped, dekPurpose)
            check(unwrapped.size == 32) { "本地数据密钥格式损坏；原数据已保留" }
            dekCache[cacheKey] = unwrapped
            return@synchronized unwrapped
        }
        check(allowCreation) { "未能读取本地加密密钥；请保留原数据并从备份恢复" }
        val freshDek = ByteArray(32).also(random::nextBytes)
        val wrapped = masterCipher.seal(freshDek, dekPurpose)
        dekFile.parentFile?.mkdirs()
        val tmp = File(dekFile.parentFile, "${dekFile.name}.tmp")
        tmp.writeBytes(wrapped)
        if (!tmp.renameTo(dekFile)) {
            dekFile.writeBytes(wrapped)
            tmp.delete()
        }
        dekCache[cacheKey] = freshDek
        freshDek
    }

    companion object {
        private val MAGIC = byteArrayOf(0x45, 0x4E, 0x56, 0x32) // "ENV2"
        private val dekCacheLock = Any()
        private val dekCache = mutableMapOf<String, ByteArray>()

        /** 锁屏或清空数据时立即覆零并释放全部进程内存 DEK。 */
        fun clearCachedDeks() = synchronized(dekCacheLock) {
            dekCache.values.forEach { it.fill(0) }
            dekCache.clear()
        }
    }
}

class AndroidLocalDataCipher(context: Context, private val alias: String = "card_wallet_local_data_v1") : LocalRecordCipher {
    private val appFilesDir = context.applicationContext.filesDir
    private val marker = File(appFilesDir, "$alias.marker")
    // Cache only the non-exportable Keystore handle for this short-lived cipher instance.
    private var keyHandle: SecretKey? = null
    private val masterDelegate = AesLocalRecordCipher { allowCreation -> loadKey(allowCreation) }
    private val envelopeDelegate = EnvelopeLocalRecordCipher(
        masterCipher = masterDelegate,
        dekFile = File(appFilesDir, "$alias.dek"),
        dekPurpose = "dek-wrap-v2/$alias",
        cacheKey = "${appFilesDir.absolutePath}/$alias"
    )
    override fun seal(plaintext: ByteArray, purpose: String) = envelopeDelegate.seal(plaintext, purpose)
    override fun open(envelope: ByteArray, purpose: String) = envelopeDelegate.open(envelope, purpose)

    private fun loadKey(allowCreation: Boolean): SecretKey = synchronized(keyLock) {
        keyHandle?.let { return@synchronized it }
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let {
            keyHandle = it
            return@synchronized it
        }
        check(allowCreation && !marker.exists()) { "未能读取本地加密密钥；请保留原数据并从备份恢复" }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        val key = generator.generateKey()
        marker.parentFile?.mkdirs()
        marker.writeText("1")
        keyHandle = key
        key
    }
    companion object {
        private val keyLock = Any()
        fun clearCachedKeys() = EnvelopeLocalRecordCipher.clearCachedDeks()
    }
}

/** Only legacy reads use the old fixed-password wrapper; successful writes upgrade atomically. */
object LocalSecretEnvelope {
    const val PREFIX = "local-secret-v1:"
    fun seal(value: String, purpose: String, cipher: LocalRecordCipher): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        return try { PREFIX + Base64.encodeToString(cipher.seal(bytes, purpose), Base64.NO_WRAP) }
        finally { bytes.fill(0) }
    }
    fun open(value: String, purpose: String, cipher: LocalRecordCipher): String {
        if (!value.startsWith(PREFIX)) return CryptoManager.decrypt(value)
        val bytes = cipher.open(Base64.decode(value.removePrefix(PREFIX), Base64.NO_WRAP), purpose)
        return try { bytes.toString(Charsets.UTF_8) } finally { bytes.fill(0) }
    }
}
