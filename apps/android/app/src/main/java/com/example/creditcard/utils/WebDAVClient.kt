package com.example.creditcard.utils

import android.util.Xml
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 备份文件描述模型
 */
data class BackupFile(
    val filename: String,
    val size: Long,
    val lastModified: Long
)

/**
 * 原生 WebDAV 通讯客户端
 * 采用 OkHttp 处理网络连接，使用 XmlPullParser 解析 RFC 4918 WebDAV 目录响应
 */
object WebDAVClient {

    private const val MAX_TRANSFER_RETRIES = 4
    private const val TRANSFER_RETRY_DELAY_MS = 1_500L
    private const val TRANSFER_BUFFER_BYTES = 32 * 1024
    internal const val MAX_BACKUP_RESPONSE_BYTES = 100L * 1024L * 1024L
    private const val MAX_PROPFIND_RESPONSE_BYTES = 16L * 1024L * 1024L
    private val CONTENT_RANGE_PATTERN = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)

    /** 移动双栈 Wi-Fi 下优先尝试 IPv4，保留 IPv6 回退，避免 OkHttp 串行卡在不可达的 IPv6 地址上。 */
    internal val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.size <= 1) return addresses
            val ipv4 = ArrayList<InetAddress>(addresses.size)
            val others = ArrayList<InetAddress>(addresses.size)
            for (address in addresses) {
                if (address is Inet4Address) ipv4.add(address) else others.add(address)
            }
            return if (ipv4.isEmpty() || others.isEmpty()) addresses else ipv4 + others
        }
    }

    private val sharedPool = ConnectionPool(5, 2, TimeUnit.MINUTES)

    private val client = OkHttpClient.Builder()
        .dns(ipv4FirstDns)
        .connectionPool(sharedPool)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // 断点续传下载/上传：read/writeTimeout 为单包静默断流超时，45 秒无字节即快速重连续传，不再干等 5 分钟。
    private val transferClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // 默认的备份目录
    private const val BACKUP_DIR = "credit-card-backup"
    private val ensureBackupDirLock = Any()
    @Volatile private var ensuredBackupDirKey: String? = null
    private val cancelEpoch = AtomicLong(0L)
    private val activeCalls: MutableSet<Call> = Collections.newSetFromMap(ConcurrentHashMap())

    internal class TransferCancelledException : IOException("同步请求已取消")

    private fun <T> executeTrackedCall(
        httpClient: OkHttpClient,
        request: Request,
        epoch: Long,
        isCancelled: () -> Boolean,
        handle: (okhttp3.Response) -> T
    ): T {
        if (cancelEpoch.get() != epoch || isCancelled()) {
            throw TransferCancelledException()
        }
        val call = httpClient.newCall(request)
        activeCalls.add(call)
        try {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                call.cancel()
                throw TransferCancelledException()
            }
            call.execute().use { response ->
                return handle(response)
            }
        } catch (e: IOException) {
            if (call.isCanceled() || cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            throw e
        } finally {
            activeCalls.remove(call)
        }
    }

    private fun sleepWithCancel(delayMs: Long, epoch: Long, isCancelled: () -> Boolean) {
        var remaining = delayMs
        while (remaining > 0L) {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            val step = minOf(remaining, 100L)
            try {
                Thread.sleep(step)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw TransferCancelledException()
            }
            remaining -= step
        }
    }

    fun clearCachedDirState() {
        synchronized(ensureBackupDirLock) {
            ensuredBackupDirKey = null
        }
    }

    /**
     * 测试 WebDAV 连接是否畅通
     */
    fun testConnection(url: String, user: String, pass: String): Pair<Boolean, String> {
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)
        
        // 尝试发送 PROPFIND 请求获取根目录或确保备份目录存在
        val request = Request.Builder()
            .url(cleanUrl)
            .method("PROPFIND", "".toRequestBody("text/xml".toMediaType()))
            .header("Authorization", credential)
            .header("Depth", "1")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 207) {
                    // 连接成功后，顺便确保备份目录已创建
                    ensureBackupDirExists(cleanUrl, credential)
                    Pair(true, "连接成功")
                } else if (response.code == 401) {
                    Pair(false, "认证失败：用户名或密码错误")
                } else {
                    Pair(false, "连接失败，HTTP 错误码: ${response.code}")
                }
            }
        } catch (e: Exception) {
            Pair(false, "连接失败: ${e.message ?: "未知网络错误"}")
        }
    }

    /**
     * 获取云端备份目录下的所有 JSON 备份文件列表
     */
    fun getBackupList(
        url: String,
        user: String,
        pass: String,
        isCancelled: () -> Boolean = { false }
    ): List<BackupFile> {
        val epoch = cancelEpoch.get()
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)
        ensureBackupDirExists(cleanUrl, credential, epoch, isCancelled)

        val dirUrl = backupDirUrl(cleanUrl)
        val request = Request.Builder()
            .url(dirUrl)
            .method("PROPFIND", "".toRequestBody("text/xml".toMediaType()))
            .header("Authorization", credential)
            .header("Depth", "1")
            .build()

        return try {
            executeTrackedCall(client, request, epoch, isCancelled) { response ->
                if (!response.isSuccessful && response.code != 207) {
                    throw IOException("备份列表读取失败，HTTP ${response.code}")
                }
                val responseBody = response.body ?: throw IOException("备份列表响应为空")
                val body = readUtf8WithLimit(responseBody, MAX_PROPFIND_RESPONSE_BYTES)
                parseBackupListXml(body)
            }
        } catch (e: TransferCancelledException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            throw IOException("备份列表读取失败: ${e.message ?: "未知网络错误"}", e)
        }
    }

    internal fun parseBackupListXml(body: String): List<BackupFile> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        parser.setInput(StringReader(body))

        val backupFiles = ArrayList<BackupFile>()
        var inResponse = false
        var responseDepth = -1
        var currentHref: String? = null
        var currentSize = 0L
        var currentLastModified = 0L

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val localName = parser.name?.lowercase(Locale.ROOT).orEmpty()
                    if (!inResponse && localName == "response") {
                        inResponse = true
                        responseDepth = parser.depth
                        currentHref = null
                        currentSize = 0L
                        currentLastModified = 0L
                    } else if (inResponse) {
                        when (localName) {
                            "href" -> currentHref = parser.nextText().trim()
                            "getcontentlength" -> {
                                val parsed = parser.nextText().trim().toLongOrNull()
                                if (parsed != null && parsed >= 0L) {
                                    currentSize = parsed
                                }
                            }
                            "getlastmodified" -> {
                                val parsed = parseHttpDate(parser.nextText().trim())
                                if (parsed > 0L) {
                                    currentLastModified = parsed
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val localName = parser.name?.lowercase(Locale.ROOT).orEmpty()
                    if (inResponse && localName == "response" && parser.depth == responseDepth) {
                        currentHref?.let { rawHref ->
                            val filename = extractBackupFilename(rawHref)
                            if (filename != null) {
                                backupFiles.add(BackupFile(filename, currentSize, currentLastModified))
                            }
                        }
                        inResponse = false
                        responseDepth = -1
                    }
                }
            }
            eventType = parser.next()
        }

        return backupFiles.sortedByDescending { it.lastModified }
    }

    internal fun decodePercentEncoded(raw: String): String {
        val output = ByteArrayOutputStream(raw.length)
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            if (ch == '%' && index + 2 < raw.length) {
                val high = Character.digit(raw[index + 1], 16)
                val low = Character.digit(raw[index + 2], 16)
                if (high >= 0 && low >= 0) {
                    output.write((high shl 4) or low)
                    index += 3
                    continue
                }
            }
            if (ch.code < 0x80) {
                output.write(ch.code)
            } else {
                output.write(ch.toString().toByteArray(Charsets.UTF_8))
            }
            index += 1
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun extractBackupFilename(rawHref: String): String? {
        val pathOnly = rawHref.trim().substringBefore('?').substringBefore('#')
        if (pathOnly.isEmpty() || pathOnly.endsWith("/")) return null
        val rawSegment = pathOnly.substringAfterLast("/")
        if (rawSegment.isEmpty()) return null
        val filename = decodePercentEncoded(rawSegment)
        if (filename.isEmpty() ||
            !filename.endsWith(".json") ||
            filename == "." ||
            filename == ".." ||
            filename.contains('/') ||
            filename.contains('\\')
        ) {
            return null
        }
        return filename
    }

    private fun readUtf8WithLimit(body: ResponseBody, maxBytes: Long): String {
        val advertised = body.contentLength()
        if (advertised > maxBytes) {
            throw IOException("服务端响应超出安全大小限制")
        }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("服务端响应超出安全大小限制")
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    fun cancelAll() {
        cancelEpoch.incrementAndGet()
        activeCalls.toList().forEach { call -> runCatching { call.cancel() } }
        client.dispatcher.cancelAll()
        transferClient.dispatcher.cancelAll()
    }

    internal fun uploadSyncSnapshot(
        url: String, user: String, pass: String, filename: String,
        upload: SyncUpload,
        onProgress: ((Long) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        val epoch = cancelEpoch.get()
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)
        ensureBackupDirExists(cleanUrl, credential, epoch, isCancelled)
        return uploadRequest(backupFileUrl(cleanUrl, filename), credential, upload.requestBody(onProgress), epoch, isCancelled)
    }

    private fun uploadRequest(
        fileUrl: String,
        credential: String,
        requestBody: RequestBody,
        epoch: Long,
        isCancelled: () -> Boolean
    ): Boolean {
        val request = Request.Builder()
            .url(fileUrl)
            .put(requestBody)
            .header("Authorization", credential)
            .build()

        return executeTransferWithRetry(epoch, isCancelled) {
            executeTrackedCall(transferClient, request, epoch, isCancelled) { response ->
                response.isSuccessful || response.code == 201 || response.code == 204
            }
        }
    }

    fun restoreBackupOrThrow(
        url: String,
        user: String,
        pass: String,
        filename: String,
        onProgress: ((Long) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): String {
        val epoch = cancelEpoch.get()
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)

        val fileUrl = backupFileUrl(cleanUrl, filename)
        val output = ByteArrayOutputStream()
        var totalRead = 0L
        var attempt = 0
        var lastError: IOException? = null
        onProgress?.invoke(0L)

        while (attempt < MAX_TRANSFER_RETRIES) {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            val startAt = totalRead
            val requestBuilder = Request.Builder()
                .url(fileUrl)
                .get()
                .header("Authorization", credential)
            if (startAt > 0L) {
                requestBuilder.header("Range", "bytes=$startAt-")
            }

            try {
                return executeTrackedCall(transferClient, requestBuilder.build(), epoch, isCancelled) { response ->
                    if (startAt > 0L) {
                        when (response.code) {
                            200 -> {
                                output.reset()
                                totalRead = 0L
                                onProgress?.invoke(0L)
                            }
                            206 -> {
                                validateContentRange(response.header("Content-Range"), startAt, filename)
                            }
                            else -> {
                                throw IOException("同步文件续传失败，HTTP ${response.code}: $filename")
                            }
                        }
                    } else if (!response.isSuccessful) {
                        throw IOException("同步文件下载失败，HTTP ${response.code}: $filename")
                    }

                    val body = response.body
                        ?: throw IOException("同步文件下载失败，响应为空: $filename")
                    val contentLength = body.contentLength()
                    if (contentLength > 0L && totalRead + contentLength > MAX_BACKUP_RESPONSE_BYTES) {
                        throw IOException("同步文件超出安全大小限制: $filename")
                    }

                    val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
                    body.byteStream().use { input ->
                        while (true) {
                            if (cancelEpoch.get() != epoch || isCancelled()) {
                                throw TransferCancelledException()
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (totalRead + read > MAX_BACKUP_RESPONSE_BYTES) {
                                throw IOException("同步文件超出安全大小限制: $filename")
                            }
                            output.write(buffer, 0, read)
                            totalRead += read
                            onProgress?.invoke(totalRead)
                        }
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            } catch (e: TransferCancelledException) {
                throw e
            } catch (e: IOException) {
                if (cancelEpoch.get() != epoch || isCancelled()) {
                    throw TransferCancelledException()
                }
                lastError = e
                attempt += 1
                if (attempt >= MAX_TRANSFER_RETRIES || !isRetriableTransferError(e)) {
                    e.printStackTrace()
                    throw IOException("同步文件下载失败（已重试 ${attempt} 次）: ${e.message ?: "未知网络错误"}", e)
                }
                sleepWithCancel(TRANSFER_RETRY_DELAY_MS * attempt, epoch, isCancelled)
            }
        }

        val error = lastError ?: IOException("未知网络错误")
        throw IOException("同步文件下载失败（网络过慢或连接中断，已重试 $MAX_TRANSFER_RETRIES 次）: ${error.message}", error)
    }

    internal fun validateContentRange(contentRangeHeader: String?, expectedStart: Long, filename: String) {
        val header = contentRangeHeader?.trim().orEmpty()
        val match = CONTENT_RANGE_PATTERN.matchEntire(header)
            ?: throw IOException("服务端分段续传头缺失或格式无效: $filename")
        val rangeStart = match.groupValues[1].toLongOrNull()
            ?: throw IOException("服务端分段续传起始位置无效: $filename")
        val rangeEnd = match.groupValues[2].toLongOrNull()
            ?: throw IOException("服务端分段续传结束位置无效: $filename")
        val totalToken = match.groupValues[3]
        val totalLength = if (totalToken == "*") null else totalToken.toLongOrNull()
        if (rangeStart != expectedStart ||
            rangeEnd < rangeStart ||
            (totalLength != null && (rangeEnd >= totalLength || totalLength > MAX_BACKUP_RESPONSE_BYTES))
        ) {
            throw IOException("服务端分段续传范围不匹配: $filename")
        }
    }

    /**
     * 从云端删除指定的备份文件
     */
    fun deleteBackup(
        url: String,
        user: String,
        pass: String,
        filename: String,
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        val epoch = cancelEpoch.get()
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)

        val fileUrl = backupFileUrl(cleanUrl, filename)
        val request = Request.Builder()
            .url(fileUrl)
            .delete()
            .header("Authorization", credential)
            .build()

        return try {
            executeTrackedCall(client, request, epoch, isCancelled) { response ->
                response.isSuccessful || response.code == 204
            }
        } catch (e: TransferCancelledException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // ==========================================
    // 内部辅助方法
    // ==========================================

    private fun sanitizeUrl(url: String): String {
        var clean = url.trim()
        if (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length - 1)
        }
        if (clean.endsWith("/$BACKUP_DIR")) {
            clean = clean.removeSuffix("/$BACKUP_DIR")
        }
        return clean
    }

    private fun backupDirUrl(baseUrl: String): String = "$baseUrl/$BACKUP_DIR/"

    private fun ensureCacheKey(baseUrl: String, credential: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$baseUrl\n$credential".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun backupFileUrl(baseUrl: String, filename: String): String {
        return backupDirUrl(baseUrl) + encodePathSegment(filename)
    }

    private fun encodePathSegment(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8.name())
            .replace("+", "%20")
            .replace("%28", "(")
            .replace("%29", ")")
    }

    private fun executeTransferWithRetry(
        epoch: Long,
        isCancelled: () -> Boolean,
        block: () -> Boolean
    ): Boolean {
        var attempt = 0
        while (attempt < MAX_TRANSFER_RETRIES) {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            try {
                return block()
            } catch (e: TransferCancelledException) {
                throw e
            } catch (e: IOException) {
                if (cancelEpoch.get() != epoch || isCancelled()) {
                    throw TransferCancelledException()
                }
                attempt += 1
                if (attempt >= MAX_TRANSFER_RETRIES || !isRetriableTransferError(e)) {
                    e.printStackTrace()
                    return false
                }
                sleepWithCancel(TRANSFER_RETRY_DELAY_MS * attempt, epoch, isCancelled)
            } catch (e: Exception) {
                e.printStackTrace()
                return false
            }
        }
        return false
    }

    private fun isRetriableTransferError(error: IOException): Boolean {
        if (error is TransferCancelledException) return false
        if (error is SocketTimeoutException) return true
        val message = error.message?.lowercase(Locale.ROOT).orEmpty()
        if ("canceled" in message || "cancelled" in message) return false
        return listOf(
            "timeout",
            "timed out",
            "connection",
            "socket",
            "abort",
            "reset",
            "unexpected end",
            "stream was reset"
        ).any { it in message }
    }

    /**
     * 自动检测并确保云端的 /credit-card-backup 目录存在，如果不存在则进行 MKCOL 创建
     */
    private fun ensureBackupDirExists(
        baseUrl: String,
        credential: String,
        epoch: Long = cancelEpoch.get(),
        isCancelled: () -> Boolean = { false }
    ) {
        val cacheKey = ensureCacheKey(baseUrl, credential)
        if (ensuredBackupDirKey == cacheKey) return

        synchronized(ensureBackupDirLock) {
            if (ensuredBackupDirKey == cacheKey) return
        }

        val dirUrl = backupDirUrl(baseUrl)
        
        // 先发 PROPFIND 验证目录是否存在
        val checkRequest = Request.Builder()
            .url(dirUrl)
            .method("PROPFIND", "".toRequestBody("text/xml".toMediaType()))
            .header("Authorization", credential)
            .header("Depth", "0")
            .build()

        try {
            executeTrackedCall(client, checkRequest, epoch, isCancelled) { response ->
                if (response.code == 404) {
                    // 发送 MKCOL 请求创建目录
                    val mkcolRequest = Request.Builder()
                        .url(dirUrl)
                        .method("MKCOL", null)
                        .header("Authorization", credential)
                        .build()
                    executeTrackedCall(client, mkcolRequest, epoch, isCancelled) { mkcolRes ->
                        if (mkcolRes.isSuccessful || mkcolRes.code == 201 || mkcolRes.code == 405) {
                            synchronized(ensureBackupDirLock) {
                                ensuredBackupDirKey = cacheKey
                            }
                        }
                    }
                } else if (response.isSuccessful || response.code == 207) {
                    synchronized(ensureBackupDirLock) {
                        ensuredBackupDirKey = cacheKey
                    }
                }
            }
        } catch (e: TransferCancelledException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 解析 HTTP 协议中的 GMT 格式修改日期，例如 "Thu, 28 May 2026 11:00:00 GMT"
     */
    private fun parseHttpDate(dateStr: String): Long {
        val formats = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss z",
            "EEE, dd-MMM-yy HH:mm:ss z",
            "EEE MMM d HH:mm:ss yyyy"
        )
        for (format in formats) {
            try {
                val sdf = SimpleDateFormat(format, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("GMT")
                val parsed = sdf.parse(dateStr.trim())
                if (parsed != null) return parsed.time
            } catch (e: Exception) {
                // 继续尝试下一种
            }
        }
        return 0L
    }
}
