package com.example.creditcard.utils

import android.util.Log
import android.util.Xml
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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

    private const val LOG_TAG = "CardWalletSync"
    private const val MAX_METADATA_RETRIES = 3
    private const val MAX_TRANSFER_RETRIES = 6
    private const val MAX_TOTAL_DOWNLOAD_ATTEMPTS = 80
    private const val TRANSFER_RETRY_DELAY_MS = 2_000L
    private const val TRANSFER_BUFFER_BYTES = 32 * 1024
    private const val STALL_CHECK_INTERVAL_MS = 10_000L
    private const val STALL_MIN_BYTES_PER_WINDOW = 64L * 1024L
    private const val STALL_CHECK_MAX_PROBES = 2
    private const val STALL_CHECK_MAX_OFFSET_BYTES = 1024L * 1024L
    private const val RESUME_PROGRESS_RESET_BYTES = 16L * 1024L
    private const val PARTIAL_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    private const val PARTIAL_CACHE_MAX_FILES = 4
    private const val PARALLEL_CHUNK_BYTES = 256L * 1024L
    private const val PARALLEL_CHUNK_WORKERS = 6
    private const val MAX_CHUNK_RETRIES = 8
    private const val CHUNK_SLOW_RECONNECT_MS = 10_000L
    internal const val MAX_BACKUP_RESPONSE_BYTES = 100L * 1024L * 1024L
    private const val MAX_PROPFIND_RESPONSE_BYTES = 16L * 1024L * 1024L
    private const val PROPFIND_ALLPROP_XML =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?><d:propfind xmlns:d=\"DAV:\"><d:allprop/></d:propfind>"
    private val CONTENT_RANGE_PATTERN = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)

    /**
     * 双栈自适应 DNS：默认 IPv4 优先并保留 IPv6 自动回退（避免移动双栈 Wi-Fi 命中的 IPv6 慢路由/MTU 黑洞）；
     * 短期缓存最近成功解析结果，在息屏唤醒或短暂 DNS 抖动时回退缓存地址避免中断长时间续传。
     */
    internal object AdaptiveDualStackDns : Dns {
        private const val CACHE_TTL_MS = 30L * 60L * 1000L
        private data class CachedEntry(val addresses: List<InetAddress>, val resolvedAtMs: Long)
        private val cache = ConcurrentHashMap<String, CachedEntry>()
        @Volatile var preferIpv6: Boolean = false

        fun flipPreference() {
            preferIpv6 = !preferIpv6
        }

        fun clearCache() {
            cache.clear()
        }

        internal fun reorder(addresses: List<InetAddress>, ipv6First: Boolean = preferIpv6): List<InetAddress> {
            if (addresses.size <= 1) return addresses
            val ipv4 = ArrayList<InetAddress>(addresses.size)
            val ipv6 = ArrayList<InetAddress>(addresses.size)
            for (address in addresses) {
                if (address is Inet4Address) ipv4.add(address) else ipv6.add(address)
            }
            if (ipv4.isEmpty() || ipv6.isEmpty()) return addresses
            return if (ipv6First) ipv6 + ipv4 else ipv4 + ipv6
        }

        internal fun lookupWithFallback(
            hostname: String,
            nowMs: Long = System.currentTimeMillis(),
            resolver: (String) -> List<InetAddress> = { Dns.SYSTEM.lookup(it) }
        ): List<InetAddress> {
            return try {
                val resolved = resolver(hostname)
                if (resolved.isNotEmpty()) {
                    cache[hostname] = CachedEntry(resolved, nowMs)
                }
                reorder(resolved)
            } catch (e: UnknownHostException) {
                val cached = cache[hostname]
                if (cached != null && nowMs - cached.resolvedAtMs <= CACHE_TTL_MS && cached.addresses.isNotEmpty()) {
                    logSync("dns: fallback cached addresses (${cached.addresses.size})", warn = true)
                    reorder(cached.addresses)
                } else {
                    throw e
                }
            }
        }

        override fun lookup(hostname: String): List<InetAddress> = lookupWithFallback(hostname)
    }

    // 元数据与大文件传输使用完全独立的 HTTP/1.1 连接池：
    // 1. 避免 OkHttp 4.12 在部分 WebDAV 服务端/代理上的 HTTP/2 Http2Stream 读取挂死与 RST_STREAM 污染；
    // 2. 双栈自适应 DNS 默认 IPv4 优先，纯 IPv6 站点自动回退 IPv6，遇低速假死自动翻转重试；
    // 3. 取消或超时时可单独清空连接池，防止后续请求复用僵死连接。
    private val metadataPool = ConnectionPool(3, 60, TimeUnit.SECONDS)
    private val transferPool = ConnectionPool(8, 60, TimeUnit.SECONDS)

    private val client = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .dns(AdaptiveDualStackDns)
        .connectionPool(metadataPool)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // 断点续传下载/上传：read/writeTimeout 设为 90 秒，减少弱直连链路上的无效重握手，同时保持断流恢复能力。
    private val transferClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .dns(AdaptiveDualStackDns)
        .connectionPool(transferPool)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // 并发分片下载客户端：单片仅 256 KB，45 秒单包读超时配合弱网自动降并发，兼顾高速吞吐与直连慢网稳态。
    private val chunkClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .dns(AdaptiveDualStackDns)
        .connectionPool(transferPool)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun logSync(message: String, warn: Boolean = false) {
        runCatching {
            if (warn) Log.w(LOG_TAG, message) else Log.i(LOG_TAG, message)
        }
    }

    private fun propfindRequest(
        url: String,
        credential: String,
        depth: String,
        useXmlBody: Boolean = false
    ): Request {
        val body = if (useXmlBody) {
            PROPFIND_ALLPROP_XML.toRequestBody("application/xml; charset=utf-8".toMediaType())
        } else {
            null
        }
        return Request.Builder()
            .url(url)
            .method("PROPFIND", body)
            .header("Authorization", credential)
            .header("Depth", depth)
            .build()
    }

    private fun drainAndDiscard(body: ResponseBody?) {
        if (body == null) return
        runCatching {
            val buf = ByteArray(4096)
            var total = 0
            body.byteStream().use { input ->
                while (total < 64 * 1024) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                }
            }
        }
    }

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
        val epoch = cancelEpoch.get()
        return try {
            var useXmlBody = false
            var result: Pair<Boolean, String>? = null
            repeat(2) {
                val request = propfindRequest(cleanUrl, credential, depth = "0", useXmlBody = useXmlBody)
                val outcome = executeTrackedCall(client, request, epoch, { false }) { response ->
                    drainAndDiscard(response.body)
                    when {
                        response.isSuccessful || response.code == 207 -> Pair(true, "连接成功")
                        response.code == 401 -> Pair(false, "认证失败：用户名或密码错误")
                        !useXmlBody && response.code in listOf(400, 411, 415) -> null
                        else -> Pair(false, "连接失败，HTTP 错误码: ${response.code}")
                    }
                }
                if (outcome != null) {
                    result = outcome
                    return@repeat
                }
                useXmlBody = true
            }
            val finalResult = result ?: Pair(false, "连接失败，HTTP 请求被拒绝")
            if (finalResult.first) {
                ensureBackupDirExists(cleanUrl, credential, epoch, { false })
            }
            finalResult
        } catch (e: Exception) {
            Pair(false, "连接失败: ${e.message ?: "未知网络错误"}")
        }
    }

    /**
     * 获取云端备份目录下的所有 JSON 备份文件列表（直接发 Depth: 1，仅在 404 时才创建目录）。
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
        val cacheKey = ensureCacheKey(cleanUrl, credential)
        val dirUrl = backupDirUrl(cleanUrl)

        var useXmlBody = false
        var attempt = 0
        var lastError: Exception? = null
        while (attempt < MAX_METADATA_RETRIES) {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            val startedMs = System.currentTimeMillis()
            try {
                val request = propfindRequest(dirUrl, credential, depth = "1", useXmlBody = useXmlBody)
                val parsed = executeTrackedCall(client, request, epoch, isCancelled) { response ->
                    val code = response.code
                    if (code == 404) {
                        drainAndDiscard(response.body)
                        logSync("list: dir 404 in ${System.currentTimeMillis() - startedMs}ms, creating")
                        createBackupDir(dirUrl, credential, cacheKey, epoch, isCancelled)
                        return@executeTrackedCall emptyList<BackupFile>()
                    }
                    if (!useXmlBody && code in listOf(400, 411, 415)) {
                        drainAndDiscard(response.body)
                        logSync("list: http=$code without body, retrying with XML body")
                        return@executeTrackedCall null
                    }
                    if (!response.isSuccessful && code != 207) {
                        drainAndDiscard(response.body)
                        throw IOException("备份列表读取失败，HTTP $code")
                    }
                    synchronized(ensureBackupDirLock) {
                        ensuredBackupDirKey = cacheKey
                    }
                    val responseBody = response.body ?: throw IOException("备份列表响应为空")
                    val body = readUtf8WithLimit(responseBody, MAX_PROPFIND_RESPONSE_BYTES)
                    val list = parseBackupListXml(body)
                    logSync("list: ok http=$code proto=${response.protocol} bytes=${body.length} files=${list.size} ms=${System.currentTimeMillis() - startedMs}")
                    list
                }
                if (parsed == null) {
                    useXmlBody = true
                    continue
                }
                return parsed
            } catch (e: TransferCancelledException) {
                throw e
            } catch (e: IOException) {
                if (cancelEpoch.get() != epoch || isCancelled()) {
                    throw TransferCancelledException()
                }
                lastError = e
                attempt += 1
                logSync("list: err attempt=$attempt ms=${System.currentTimeMillis() - startedMs} msg=${e.javaClass.simpleName}:${e.message}", warn = true)
                metadataPool.evictAll()
                AdaptiveDualStackDns.flipPreference()
                if (attempt >= MAX_METADATA_RETRIES || !isRetriableTransferError(e)) {
                    e.printStackTrace()
                    throw IOException("备份列表读取失败：${friendlyNetworkErrorMessage(e)}", e)
                }
                sleepWithCancel(1_500L * attempt, epoch, isCancelled)
            } catch (e: Exception) {
                e.printStackTrace()
                throw IOException("备份列表读取失败：${friendlyNetworkErrorMessage(e)}", e)
            }
        }
        throw IOException("备份列表读取失败：${friendlyNetworkErrorMessage(lastError)}", lastError)
    }

    private fun createBackupDir(
        dirUrl: String,
        credential: String,
        cacheKey: String,
        epoch: Long,
        isCancelled: () -> Boolean
    ) {
        val mkcolRequest = Request.Builder()
            .url(dirUrl)
            .method("MKCOL", null)
            .header("Authorization", credential)
            .build()
        executeTrackedCall(client, mkcolRequest, epoch, isCancelled) { mkcolRes ->
            drainAndDiscard(mkcolRes.body)
            if (mkcolRes.isSuccessful || mkcolRes.code == 201 || mkcolRes.code == 405) {
                synchronized(ensureBackupDirLock) {
                    ensuredBackupDirKey = cacheKey
                }
            }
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
        chunkClient.dispatcher.cancelAll()
        metadataPool.evictAll()
        transferPool.evictAll()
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

    private class LowSpeedStallException(message: String) : SocketTimeoutException(message)
    private class RangeResetException(message: String) : IOException(message)
    private class RateLimitedException(val statusCode: Int) : IOException("HTTP $statusCode")

    fun clearPartialDownloadCache(cacheDir: File?) {
        if (cacheDir == null || !cacheDir.exists()) return
        runCatching {
            cacheDir.listFiles()?.forEach { entry ->
                if (entry.isFile && entry.name.endsWith(".part")) {
                    entry.delete()
                } else if (entry.isDirectory && entry.name.startsWith("chunks-")) {
                    entry.deleteRecursively()
                }
            }
        }
    }

    private fun prunePartialCacheDir(partialCacheDir: File, keepName: String) {
        val now = System.currentTimeMillis()
        runCatching {
            val entries = partialCacheDir.listFiles()
                ?.filter { it.name != keepName && (it.name.endsWith(".part") || it.name.startsWith("chunks-")) }
                .orEmpty()
            entries.forEach { entry ->
                if (now - entry.lastModified() > PARTIAL_CACHE_TTL_MS) {
                    if (entry.isDirectory) entry.deleteRecursively() else entry.delete()
                }
            }
            val remaining = partialCacheDir.listFiles()
                ?.filter { it.name != keepName && (it.name.endsWith(".part") || it.name.startsWith("chunks-")) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            remaining.drop(PARTIAL_CACHE_MAX_FILES - 1).forEach { entry ->
                if (entry.isDirectory) entry.deleteRecursively() else entry.delete()
            }
        }
    }

    private fun preparePartialCacheFile(
        partialCacheDir: File?,
        fileUrl: String,
        expectedSize: Long,
        expectedLastModified: Long
    ): File? {
        if (partialCacheDir == null) return null
        if (!partialCacheDir.exists() && !partialCacheDir.mkdirs()) return null
        val key = ensureCacheKey(fileUrl, "$expectedSize:$expectedLastModified").take(24)
        val target = File(partialCacheDir, "$key.part")
        prunePartialCacheDir(partialCacheDir, target.name)
        return target
    }

    private fun prepareChunkCacheDir(
        partialCacheDir: File,
        fileUrl: String,
        expectedSize: Long,
        expectedLastModified: Long
    ): File? {
        if (!partialCacheDir.exists() && !partialCacheDir.mkdirs()) return null
        val key = ensureCacheKey(fileUrl, "$expectedSize:$expectedLastModified").take(24)
        val dir = File(partialCacheDir, "chunks-$key")
        prunePartialCacheDir(partialCacheDir, dir.name)
        if (!dir.exists() && !dir.mkdirs()) return null
        return dir
    }

    private sealed interface ChunkProbeResult {
        data class FullBody(val content: String) : ChunkProbeResult
        data object SupportsBoundedRange : ChunkProbeResult
        data object FallbackSingleStream : ChunkProbeResult
    }

    /**
     * 多连接并发分段下载：将大快照切分为 256 KB 分片并用 6 条并发 HTTP/1.1 Range 连接并行拉取，
     * 既绕开单条 TCP 拥塞/限速瓶颈，又能把每片落盘缓存实现跨次续传；若服务端不支持 Range 则无缝回退单流。
     */
    private fun downloadParallelChunksOrFallback(
        fileUrl: String,
        credential: String,
        filename: String,
        expectedSize: Long,
        expectedLastModified: Long,
        partialCacheDir: File,
        epoch: Long,
        onProgress: ((Long) -> Unit)?,
        isCancelled: () -> Boolean
    ): String? {
        val chunkDir = prepareChunkCacheDir(partialCacheDir, fileUrl, expectedSize, expectedLastModified) ?: return null
        val chunkCount = ((expectedSize + PARALLEL_CHUNK_BYTES - 1L) / PARALLEL_CHUNK_BYTES).toInt()
        if (chunkCount < 2) return null

        fun chunkStart(index: Int): Long = index.toLong() * PARALLEL_CHUNK_BYTES
        fun chunkEnd(index: Int): Long = minOf(expectedSize - 1L, chunkStart(index) + PARALLEL_CHUNK_BYTES - 1L)
        fun chunkLen(index: Int): Long = chunkEnd(index) - chunkStart(index) + 1L
        fun chunkFile(index: Int): File = File(chunkDir, "%04d.chk".format(index))
        fun chunkTempFile(index: Int): File = File(chunkDir, "%04d.tmp".format(index))

        val downloadedBytes = AtomicLong(0L)
        val pendingIndices = ArrayList<Int>(chunkCount)
        for (i in 0 until chunkCount) {
            val file = chunkFile(i)
            val expectedLen = chunkLen(i)
            if (file.isFile && file.length() == expectedLen) {
                downloadedBytes.addAndGet(expectedLen)
            } else {
                if (file.exists()) file.delete()
                pendingIndices.add(i)
            }
        }
        val initialBytes = downloadedBytes.get()
        onProgress?.invoke(initialBytes)
        val startedMs = System.currentTimeMillis()
        logSync("chunked: start chunks=$chunkCount pending=${pendingIndices.size} cachedBytes=$initialBytes totalBytes=$expectedSize")

        fun downloadSingleChunk(
            index: Int,
            forceClose: Boolean,
            allowFull200Fallback: Boolean,
            enableStallCheck: Boolean = true
        ): ChunkProbeResult {
            val start = chunkStart(index)
            val end = chunkEnd(index)
            val expectedLen = chunkLen(index)
            val requestBuilder = Request.Builder()
                .url(fileUrl)
                .get()
                .header("Authorization", credential)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=$start-$end")
            if (forceClose) {
                requestBuilder.header("Connection", "close")
            }
            return executeTrackedCall(chunkClient, requestBuilder.build(), epoch, isCancelled) { response ->
                when (response.code) {
                    200 -> {
                        if (!allowFull200Fallback) {
                            drainAndDiscard(response.body)
                            return@executeTrackedCall ChunkProbeResult.FallbackSingleStream
                        }
                        val body = response.body ?: throw IOException("同步文件下载失败，服务端响应为空")
                        val contentLength = body.contentLength()
                        if (contentLength > 0L && contentLength > MAX_BACKUP_RESPONSE_BYTES) {
                            throw IOException("同步文件超出安全大小限制")
                        }
                        val fullOut = ByteArrayOutputStream(expectedSize.coerceAtMost(32L * 1024L * 1024L).toInt())
                        val buf = ByteArray(TRANSFER_BUFFER_BYTES)
                        var readTotal = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                if (cancelEpoch.get() != epoch || isCancelled()) throw TransferCancelledException()
                                val n = input.read(buf)
                                if (n == -1) break
                                readTotal += n
                                if (readTotal > MAX_BACKUP_RESPONSE_BYTES) {
                                    throw IOException("同步文件超出安全大小限制")
                                }
                                fullOut.write(buf, 0, n)
                                onProgress?.invoke(readTotal)
                            }
                        }
                        chunkDir.deleteRecursively()
                        return@executeTrackedCall ChunkProbeResult.FullBody(fullOut.toString(Charsets.UTF_8.name()))
                    }
                    206 -> {
                        val rangeHeader = response.header("Content-Range")?.trim().orEmpty()
                        val match = CONTENT_RANGE_PATTERN.matchEntire(rangeHeader)
                            ?: return@executeTrackedCall ChunkProbeResult.FallbackSingleStream
                        val rangeStart = match.groupValues[1].toLongOrNull() ?: -1L
                        val rangeEnd = match.groupValues[2].toLongOrNull() ?: -1L
                        val totalToken = match.groupValues[3]
                        val totalLen = if (totalToken == "*") null else totalToken.toLongOrNull()
                        if (rangeStart != start || rangeEnd != end || (totalLen != null && totalLen != expectedSize)) {
                            drainAndDiscard(response.body)
                            return@executeTrackedCall ChunkProbeResult.FallbackSingleStream
                        }
                        val body = response.body ?: throw IOException("同步文件下载失败，服务端响应为空")
                        val tmpFile = chunkTempFile(index)
                        val targetFile = chunkFile(index)
                        val buf = ByteArray(TRANSFER_BUFFER_BYTES)
                        var localWritten = 0L
                        var windowStartMs = System.currentTimeMillis()
                        var windowBytes = 0L
                        try {
                            BufferedOutputStream(FileOutputStream(tmpFile, false), TRANSFER_BUFFER_BYTES).use { out ->
                                body.byteStream().use { input ->
                                    while (true) {
                                        if (cancelEpoch.get() != epoch || isCancelled()) throw TransferCancelledException()
                                        val n = input.read(buf)
                                        if (n == -1) break
                                        if (localWritten + n > expectedLen) {
                                            throw IOException("分段数据超出预期长度")
                                        }
                                        out.write(buf, 0, n)
                                        localWritten += n
                                        windowBytes += n
                                        onProgress?.invoke(downloadedBytes.addAndGet(n.toLong()))
                                        val now = System.currentTimeMillis()
                                        if (enableStallCheck && now - windowStartMs >= STALL_CHECK_INTERVAL_MS) {
                                            if (windowBytes < STALL_MIN_BYTES_PER_WINDOW) {
                                                throw LowSpeedStallException("网络下载速度过慢，正在切换连接重试")
                                            }
                                            windowStartMs = now
                                            windowBytes = 0L
                                        }
                                    }
                                }
                                out.flush()
                            }
                            if (localWritten != expectedLen) {
                                throw IOException("分段数据不完整 ($localWritten/$expectedLen)")
                            }
                            if (targetFile.exists()) targetFile.delete()
                            if (!tmpFile.renameTo(targetFile)) {
                                tmpFile.copyTo(targetFile, overwrite = true)
                                tmpFile.delete()
                            }
                            ChunkProbeResult.SupportsBoundedRange
                        } catch (t: Throwable) {
                            tmpFile.delete()
                            if (localWritten > 0L) {
                                onProgress?.invoke(downloadedBytes.addAndGet(-localWritten).coerceAtLeast(0L))
                            }
                            throw t
                        }
                    }
                    429, 503 -> {
                        drainAndDiscard(response.body)
                        throw RateLimitedException(response.code)
                    }
                    else -> {
                        drainAndDiscard(response.body)
                        throw IOException("同步文件分段下载失败，HTTP ${response.code}")
                    }
                }
            }
        }

        // 若还没有已落盘分片，先用第 0 片探测服务端是否支持有界 Range（不支持则直接流式读完 200 响应）
        if (pendingIndices.isNotEmpty() && initialBytes == 0L) {
            val probeIndex = pendingIndices.first()
            var probeAttempt = 0
            var probeDone = false
            while (!probeDone && probeAttempt < MAX_TRANSFER_RETRIES) {
                if (cancelEpoch.get() != epoch || isCancelled()) throw TransferCancelledException()
                probeAttempt += 1
                try {
                    when (val outcome = downloadSingleChunk(probeIndex, forceClose = probeAttempt > 1, allowFull200Fallback = true)) {
                        is ChunkProbeResult.FullBody -> return outcome.content
                        ChunkProbeResult.FallbackSingleStream -> {
                            chunkDir.deleteRecursively()
                            return null
                        }
                        ChunkProbeResult.SupportsBoundedRange -> {
                            pendingIndices.removeAt(0)
                            probeDone = true
                        }
                    }
                } catch (e: TransferCancelledException) {
                    throw e
                } catch (e: IOException) {
                    if (cancelEpoch.get() != epoch || isCancelled()) throw TransferCancelledException()
                    transferPool.evictAll()
                    AdaptiveDualStackDns.flipPreference()
                    logSync("chunked: probe err attempt=$probeAttempt msg=${e.javaClass.simpleName}:${e.message}", warn = true)
                    if (probeAttempt >= MAX_TRANSFER_RETRIES || !isRetriableTransferError(e)) {
                        throw IOException("同步文件下载失败（已重试 $probeAttempt 次）：${friendlyNetworkErrorMessage(e)}", e)
                    }
                    sleepWithCancel(1_500L * probeAttempt, epoch, isCancelled)
                }
            }
        }

        if (pendingIndices.isNotEmpty()) {
            val queue = ConcurrentLinkedQueue<Int>(pendingIndices)
            val retriesByChunk = ConcurrentHashMap<Int, Int>()
            val workerCount = minOf(PARALLEL_CHUNK_WORKERS, pendingIndices.size)
            val maxActiveWorkers = AtomicInteger(workerCount)
            val rateLimitUntilMs = AtomicLong(0L)
            val fallbackSingleStream = AtomicReference<Boolean>(false)
            val fatalError = AtomicReference<Throwable?>(null)
            val stallCounter = AtomicInteger(0)
            val pool = Executors.newFixedThreadPool(workerCount)
            try {
                val futures = (0 until workerCount).map { workerId ->
                    pool.submit {
                        var forceFreshNext = false
                        while (fatalError.get() == null && !fallbackSingleStream.get()) {
                            if (cancelEpoch.get() != epoch || isCancelled()) {
                                fatalError.compareAndSet(null, TransferCancelledException())
                                break
                            }
                            if (workerId >= maxActiveWorkers.get()) {
                                break
                            }
                            val waitUntil = rateLimitUntilMs.get()
                            val sleepNeed = waitUntil - System.currentTimeMillis()
                            if (sleepNeed > 0L) {
                                try {
                                    sleepWithCancel(sleepNeed, epoch, isCancelled)
                                } catch (c: TransferCancelledException) {
                                    fatalError.compareAndSet(null, c)
                                    break
                                }
                            }
                            val index = queue.poll() ?: break
                            val chunkStartMs = System.currentTimeMillis()
                            try {
                                when (
                                    downloadSingleChunk(
                                        index,
                                        forceClose = forceFreshNext,
                                        allowFull200Fallback = false,
                                        enableStallCheck = maxActiveWorkers.get() > 1
                                    )
                                ) {
                                    ChunkProbeResult.SupportsBoundedRange -> {
                                        val elapsed = System.currentTimeMillis() - chunkStartMs
                                        forceFreshNext = elapsed >= CHUNK_SLOW_RECONNECT_MS
                                        stallCounter.set(0)
                                    }
                                    ChunkProbeResult.FallbackSingleStream -> {
                                        fallbackSingleStream.set(true)
                                        break
                                    }
                                    is ChunkProbeResult.FullBody -> break
                                }
                            } catch (c: TransferCancelledException) {
                                fatalError.compareAndSet(null, c)
                                break
                            } catch (e: RateLimitedException) {
                                val nextLimit = maxOf(1, maxActiveWorkers.get() / 2)
                                maxActiveWorkers.set(nextLimit)
                                rateLimitUntilMs.set(System.currentTimeMillis() + 2_000L)
                                val attempt = (retriesByChunk[index] ?: 0) + 1
                                retriesByChunk[index] = attempt
                                logSync("chunked: http=${e.statusCode} reducing workers->$nextLimit chunk=$index attempt=$attempt", warn = true)
                                if (attempt >= MAX_CHUNK_RETRIES) {
                                    fatalError.compareAndSet(null, IOException("同步文件下载失败：服务端繁忙，请稍后重试", e))
                                    break
                                }
                                forceFreshNext = true
                                queue.offer(index)
                            } catch (e: IOException) {
                                if (cancelEpoch.get() != epoch || isCancelled()) {
                                    fatalError.compareAndSet(null, TransferCancelledException())
                                    break
                                }
                                val attempt = (retriesByChunk[index] ?: 0) + 1
                                retriesByChunk[index] = attempt
                                forceFreshNext = true
                                if (e is SocketTimeoutException) {
                                    val stalls = stallCounter.incrementAndGet()
                                    if (stalls % 3 == 0) {
                                        val currentWorkers = maxActiveWorkers.get()
                                        val nextWorkers = when {
                                            currentWorkers > 3 -> 3
                                            currentWorkers > 1 -> 1
                                            else -> 1
                                        }
                                        if (nextWorkers < currentWorkers && maxActiveWorkers.compareAndSet(currentWorkers, nextWorkers)) {
                                            logSync("chunked: congestion step-down workers $currentWorkers->$nextWorkers", warn = true)
                                        }
                                        AdaptiveDualStackDns.flipPreference()
                                    }
                                } else {
                                    AdaptiveDualStackDns.flipPreference()
                                }
                                logSync(
                                    "chunked: err chunk=$index attempt=$attempt workers=${maxActiveWorkers.get()} bytes=${downloadedBytes.get()} msg=${e.javaClass.simpleName}:${e.message}",
                                    warn = true
                                )
                                val canRetry = e is LowSpeedStallException || isRetriableTransferError(e)
                                if (!canRetry || attempt >= MAX_CHUNK_RETRIES) {
                                    fatalError.compareAndSet(
                                        null,
                                        IOException("同步文件下载失败（已重试 $attempt 次）：${friendlyNetworkErrorMessage(e)}", e)
                                    )
                                    break
                                }
                                try {
                                    val backoff = if (e is LowSpeedStallException) 500L else minOf(8_000L, 1_500L * attempt)
                                    sleepWithCancel(backoff, epoch, isCancelled)
                                } catch (c: TransferCancelledException) {
                                    fatalError.compareAndSet(null, c)
                                    break
                                }
                                queue.offer(index)
                            }
                        }
                    }
                }
                futures.forEach { future ->
                    try {
                        future.get()
                    } catch (e: Exception) {
                        fatalError.compareAndSet(null, e.cause ?: e)
                    }
                }
            } finally {
                pool.shutdownNow()
            }
            if (fallbackSingleStream.get()) {
                chunkDir.deleteRecursively()
                return null
            }
            val err = fatalError.get()
            if (err != null) {
                if (err is TransferCancelledException) throw err
                if (err is IOException) throw err
                throw IOException("同步文件下载失败：${friendlyNetworkErrorMessage(err)}", err)
            }
        }

        // 所有分片落盘校验并拼接为完整 UTF-8 密文
        val assembled = ByteArrayOutputStream(expectedSize.coerceAtMost(MAX_BACKUP_RESPONSE_BYTES).toInt())
        val buf = ByteArray(TRANSFER_BUFFER_BYTES)
        var assembledBytes = 0L
        for (i in 0 until chunkCount) {
            val file = chunkFile(i)
            val expectedLen = chunkLen(i)
            if (!file.isFile || file.length() != expectedLen) {
                throw IOException("同步文件分段校验失败，请重试")
            }
            file.inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    assembled.write(buf, 0, n)
                    assembledBytes += n
                }
            }
        }
        if (assembledBytes != expectedSize) {
            throw IOException("同步文件完整性校验失败，请重试")
        }
        val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
        val kbps = ((assembledBytes - initialBytes).coerceAtLeast(0L) * 1000L) / (elapsedMs * 1024L)
        logSync("chunked: ok chunks=$chunkCount bytes=$assembledBytes ms=$elapsedMs avgKBps=$kbps")
        chunkDir.deleteRecursively()
        return assembled.toString(Charsets.UTF_8.name())
    }

    fun restoreBackupOrThrow(
        url: String,
        user: String,
        pass: String,
        filename: String,
        onProgress: ((Long) -> Unit)? = null,
        isCancelled: () -> Boolean = { false },
        partialCacheDir: File? = null,
        expectedSize: Long = -1L,
        expectedLastModified: Long = 0L
    ): String {
        val epoch = cancelEpoch.get()
        val cleanUrl = sanitizeUrl(url)
        val credential = Credentials.basic(user, pass)

        val fileUrl = backupFileUrl(cleanUrl, filename)
        if (partialCacheDir != null &&
            expectedSize >= 2L * PARALLEL_CHUNK_BYTES &&
            expectedSize <= MAX_BACKUP_RESPONSE_BYTES
        ) {
            val chunked = downloadParallelChunksOrFallback(
                fileUrl = fileUrl,
                credential = credential,
                filename = filename,
                expectedSize = expectedSize,
                expectedLastModified = expectedLastModified,
                partialCacheDir = partialCacheDir,
                epoch = epoch,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
            if (chunked != null) {
                return chunked
            }
        }
        val partialFile = preparePartialCacheFile(partialCacheDir, fileUrl, expectedSize, expectedLastModified)
        val memoryOutput = if (partialFile == null) ByteArrayOutputStream(64 * 1024) else null
        var totalRead = 0L
        if (partialFile != null && partialFile.exists()) {
            val existingLen = partialFile.length()
            val validResume = existingLen > 0L &&
                existingLen < MAX_BACKUP_RESPONSE_BYTES &&
                (expectedSize <= 0L || existingLen < expectedSize)
            if (validResume) {
                totalRead = existingLen
                logSync("download: resume cached part bytes=$totalRead")
            } else {
                partialFile.delete()
            }
        }
        var consecutiveNoProgressErrors = 0
        var stallProbeCount = 0
        var totalAttempts = 0
        var lastError: IOException? = null
        onProgress?.invoke(totalRead)

        while (consecutiveNoProgressErrors < MAX_TRANSFER_RETRIES && totalAttempts < MAX_TOTAL_DOWNLOAD_ATTEMPTS) {
            if (cancelEpoch.get() != epoch || isCancelled()) {
                throw TransferCancelledException()
            }
            totalAttempts += 1
            if (partialFile != null && totalRead > 0L) {
                val diskLen = if (partialFile.exists()) partialFile.length() else 0L
                if (diskLen != totalRead) {
                    partialFile.delete()
                    totalRead = 0L
                    onProgress?.invoke(0L)
                }
            }
            val startAt = totalRead
            val requestBuilder = Request.Builder()
                .url(fileUrl)
                .get()
                .header("Authorization", credential)
                .header("Accept-Encoding", "identity")
            if (startAt > 0L) {
                requestBuilder.header("Range", "bytes=$startAt-")
            }

            try {
                return executeTrackedCall(transferClient, requestBuilder.build(), epoch, isCancelled) { response ->
                    var resetFromZero = false
                    if (startAt > 0L) {
                        when (response.code) {
                            200 -> {
                                resetFromZero = true
                                memoryOutput?.reset()
                                totalRead = 0L
                                onProgress?.invoke(0L)
                            }
                            206 -> {
                                validateContentRange(response.header("Content-Range"), startAt, filename)
                            }
                            416 -> {
                                drainAndDiscard(response.body)
                                partialFile?.delete()
                                memoryOutput?.reset()
                                totalRead = 0L
                                onProgress?.invoke(0L)
                                throw RangeResetException("分段续传位置已重置")
                            }
                            else -> {
                                throw IOException("同步文件续传失败，HTTP ${response.code}")
                            }
                        }
                    } else if (!response.isSuccessful) {
                        throw IOException("同步文件下载失败，HTTP ${response.code}")
                    }

                    val body = response.body
                        ?: throw IOException("同步文件下载失败，服务端响应为空")
                    val contentLength = body.contentLength()
                    if (contentLength > 0L && totalRead + contentLength > MAX_BACKUP_RESPONSE_BYTES) {
                        throw IOException("同步文件超出安全大小限制")
                    }

                    val buffer = ByteArray(TRANSFER_BUFFER_BYTES)
                    var windowStartMs = System.currentTimeMillis()
                    var windowBytes = 0L
                    val segmentStartMs = windowStartMs
                    val appendMode = totalRead > 0L && !resetFromZero
                    val targetOut = if (partialFile != null) {
                        BufferedOutputStream(FileOutputStream(partialFile, appendMode), TRANSFER_BUFFER_BYTES)
                    } else {
                        null
                    }
                    try {
                        body.byteStream().use { input ->
                            while (true) {
                                if (cancelEpoch.get() != epoch || isCancelled()) {
                                    throw TransferCancelledException()
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (totalRead + read > MAX_BACKUP_RESPONSE_BYTES) {
                                    throw IOException("同步文件超出安全大小限制")
                                }
                                if (targetOut != null) {
                                    targetOut.write(buffer, 0, read)
                                } else {
                                    memoryOutput!!.write(buffer, 0, read)
                                }
                                totalRead += read
                                windowBytes += read
                                onProgress?.invoke(totalRead)
                                val now = System.currentTimeMillis()
                                if (totalRead < STALL_CHECK_MAX_OFFSET_BYTES &&
                                    stallProbeCount < STALL_CHECK_MAX_PROBES &&
                                    now - windowStartMs >= STALL_CHECK_INTERVAL_MS
                                ) {
                                    if (windowBytes < STALL_MIN_BYTES_PER_WINDOW) {
                                        logSync("download: stall bytes=$windowBytes elapsedMs=${now - windowStartMs}", warn = true)
                                        throw LowSpeedStallException("网络下载速度过慢，正在切换连接重试")
                                    }
                                    windowStartMs = now
                                    windowBytes = 0L
                                }
                            }
                        }
                        targetOut?.flush()
                    } finally {
                        runCatching { targetOut?.close() }
                    }
                    logSync(
                        "download: ok proto=${response.protocol} http=${response.code} bytes=$totalRead ms=${System.currentTimeMillis() - segmentStartMs} attempts=$totalAttempts"
                    )
                    if (partialFile != null) {
                        val content = partialFile.readText(Charsets.UTF_8)
                        partialFile.delete()
                        content
                    } else {
                        memoryOutput!!.toString(Charsets.UTF_8.name())
                    }
                }
            } catch (e: TransferCancelledException) {
                throw e
            } catch (e: RangeResetException) {
                logSync("download: range reset (416), restarting from 0", warn = true)
                sleepWithCancel(500L, epoch, isCancelled)
            } catch (e: IOException) {
                if (cancelEpoch.get() != epoch || isCancelled()) {
                    throw TransferCancelledException()
                }
                lastError = e
                val advancedBytes = totalRead - startAt
                val isStallProbe = e is LowSpeedStallException
                if (isStallProbe) {
                    stallProbeCount += 1
                } else if (advancedBytes >= RESUME_PROGRESS_RESET_BYTES) {
                    // 断点续传本段已有明显字节推进，重置连续无进展计数，避免弱网分段下载被提前中止
                    consecutiveNoProgressErrors = 0
                } else {
                    consecutiveNoProgressErrors += 1
                }
                transferPool.evictAll()
                AdaptiveDualStackDns.flipPreference()
                logSync(
                    "download: err total=$totalAttempts noProg=$consecutiveNoProgressErrors probes=$stallProbeCount bytes=$totalRead delta=$advancedBytes ipv6First=${AdaptiveDualStackDns.preferIpv6} msg=${e.javaClass.simpleName}:${e.message}",
                    warn = true
                )
                if (!isStallProbe && (consecutiveNoProgressErrors >= MAX_TRANSFER_RETRIES || !isRetriableTransferError(e))) {
                    e.printStackTrace()
                    throw IOException("同步文件下载失败（已重试 ${totalAttempts} 次）：${friendlyNetworkErrorMessage(e)}", e)
                }
                if (totalAttempts >= MAX_TOTAL_DOWNLOAD_ATTEMPTS) {
                    e.printStackTrace()
                    throw IOException("同步文件下载失败（网络波动次数过多，已重试 ${totalAttempts} 次）：${friendlyNetworkErrorMessage(e)}", e)
                }
                val delayMs = when {
                    isStallProbe || consecutiveNoProgressErrors == 0 -> 1_000L
                    e is UnknownHostException -> minOf(10_000L, 3_000L * consecutiveNoProgressErrors)
                    else -> minOf(10_000L, TRANSFER_RETRY_DELAY_MS * consecutiveNoProgressErrors)
                }
                sleepWithCancel(delayMs, epoch, isCancelled)
            }
        }

        val error = lastError ?: IOException("未知网络错误")
        throw IOException("同步文件下载失败（网络过慢或连接中断，已重试 $totalAttempts 次）：${friendlyNetworkErrorMessage(error)}", error)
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
                transferPool.evictAll()
                AdaptiveDualStackDns.flipPreference()
                logSync("upload: err attempt=$attempt ipv6First=${AdaptiveDualStackDns.preferIpv6} msg=${e.javaClass.simpleName}:${e.message}", warn = true)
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

    private fun friendlyNetworkErrorMessage(error: Throwable?): String {
        if (error == null) return "网络连接异常，请稍后重试"
        val message = error.message?.trim().orEmpty()
        val lower = message.lowercase(Locale.ROOT)
        return when {
            error is UnknownHostException || "unable to resolve host" in lower ->
                "当前网络暂时无法解析服务器地址，请检查网络或切换网络后重试"
            error is SocketTimeoutException || "timeout" in lower || "timed out" in lower ->
                "网络连接超时，请检查网络状况后重试"
            error is ConnectException || "failed to connect" in lower ->
                "无法连接到云同步服务器，请检查网络或服务器地址"
            error is SSLException ->
                "安全连接中断，请稍后重试"
            error is EOFException || error is SocketException ||
                "unexpected end" in lower || "abort" in lower || "reset" in lower ->
                "网络连接意外中断，进度已保留，请重试继续同步"
            message.isNotEmpty() -> message
            else -> "网络连接异常，请稍后重试"
        }
    }

    private fun isRetriableTransferError(error: IOException): Boolean {
        if (error is TransferCancelledException) return false
        val message = error.message?.lowercase(Locale.ROOT).orEmpty()
        if ("canceled" in message || "cancelled" in message) return false
        if (error is SocketTimeoutException ||
            error is UnknownHostException ||
            error is ConnectException ||
            error is EOFException ||
            error is SocketException ||
            error is SSLException
        ) {
            return true
        }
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
        val checkRequest = propfindRequest(dirUrl, credential, depth = "0", useXmlBody = false)

        try {
            executeTrackedCall(client, checkRequest, epoch, isCancelled) { response ->
                drainAndDiscard(response.body)
                if (response.code == 404) {
                    createBackupDir(dirUrl, credential, cacheKey, epoch, isCancelled)
                } else if (response.isSuccessful || response.code == 207) {
                    synchronized(ensureBackupDirLock) {
                        ensuredBackupDirKey = cacheKey
                    }
                }
            }
        } catch (e: TransferCancelledException) {
            throw e
        } catch (e: Exception) {
            metadataPool.evictAll()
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
