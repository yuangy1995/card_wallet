package com.example.creditcard.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.creditcard.data.CardChangeDetail
import com.example.creditcard.data.CardSyncRecord
import com.example.creditcard.data.DatabaseHelper
import com.example.creditcard.data.FieldChangeDetail
import com.example.creditcard.data.SharedCard
import com.example.creditcard.data.SyncHistoryEntry
import com.example.creditcard.data.SyncSnapshot
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * WebDAV 配置信息实体
 */
data class WebDAVConfig(
    val url: String = "",
    val user: String = "",
    val pass: String = "",
    val syncPassword: String = "",
    val isEnabled: Boolean = true,
    val networkPreference: SyncNetworkPreference = SyncNetworkPreference.WIFI_ONLY
) {
    val isReadyForSync: Boolean
        get() = url.isNotBlank() &&
            user.isNotBlank() &&
            pass.isNotBlank() &&
            syncPassword.isNotBlank()

    fun syncUnavailableMessage(): String? {
        return when {
            url.isBlank() || user.isBlank() || pass.isBlank() || syncPassword.isBlank() ->
                "WebDAV 配置不完整，请先填齐服务器、账号、应用密码和同步密钥"
            else -> null
        }
    }
}

enum class SyncNetworkPreference(val storedValue: String, val title: String) {
    WIFI_ONLY("wifi_only", "仅 Wi‑Fi"),
    WIFI_AND_CELLULAR("wifi_and_cellular", "Wi‑Fi + 流量");

    companion object {
        fun fromStoredValue(value: String?): SyncNetworkPreference {
            return entries.firstOrNull { it.storedValue == value } ?: WIFI_ONLY
        }
    }
}

/**
 * 同步状态信息
 */
data class SyncStatus(
    val message: String = "未配置云同步，卡片数据将保存在本地",
    val type: String = "info", // "info", "success", "warning", "error"
    val isSyncing: Boolean = false,
    val pending: Boolean = false,
    val elapsedMs: Long = 0L,
    val lastDurationMs: Long = 0L
)

data class SyncProgress(
    val phase: String = "空闲",
    val step: Int = 0,
    val total: Int = 0,
    val detail: String = "",
    val totalBytes: Long = 0L,
    val transferredBytes: Long = 0L
)

/**
 * 云端同步协调器
 * 负责本地 SQLite 与云端 WebDAV 的 CRDT 合流同步核心业务调度
 */
object SyncCoordinator {

    private const val PREFS_NAME = "credit_card_sync_prefs"
    private const val KEY_URL = "webdav_url"
    private const val KEY_USER = "webdav_user"
    private const val KEY_PASS = "webdav_pass"
    private const val KEY_SYNC_PASSWORD = "webdav_sync_password_v4"
    private const val KEY_ENABLED = "webdav_enabled"
    private const val KEY_NETWORK_PREFERENCE = "webdav_sync_network_preference"
    private const val KEY_PENDING = "sync_pending"
    private const val KEY_SYNC_HISTORY = "sync_history"
    private const val KEY_PENDING_MUTATIONS = "pending_mutation_details"
    private const val KEY_MUTATION_REVISION = "local_mutation_revision"
    private const val KEY_LAST_WEBDAV_SNAPSHOT = "last_webdav_snapshot_filename"
    private const val KEY_PROCESSED_SNAPSHOTS = "processed_webdav_snapshot_filenames_v1"
    private const val PROGRESS_UI_INTERVAL_MS = 250L
    private const val MAX_SNAPSHOTS_TO_MERGE = 5
    private const val MAX_PROCESSED_SNAPSHOTS = 30
    private const val LOCAL_UPLOAD_DEBOUNCE_MS = 800L
    private const val CONCURRENT_SNAPSHOT_WINDOW_MS = 15L * 60L * 1000L
    private val SNAPSHOT_UTC_PREFIX = Regex("^(\\d{4}-\\d{2}-\\d{2})T(\\d{2})-(\\d{2})-(\\d{2})(?:-(\\d{1,3}))?Z")
    private val SNAPSHOT_SOURCE_TAG = Regex("\\[SyncV4\\]\\[([^\\]]+)\\]")

    // 用 MutableStateFlow 进行全局同步状态发布，Compose 侧可极其优雅地消费它
    private val _syncStatus = MutableStateFlow(SyncStatus())
    val syncStatus: StateFlow<SyncStatus> = _syncStatus

    // 独立同步耗时流：避免同步期间每秒更新 _syncStatus 触发首页 6000 行 Composable 整树重组
    private val _syncElapsedMs = MutableStateFlow(0L)
    val syncElapsedMs: StateFlow<Long> = _syncElapsedMs

    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress: StateFlow<SyncProgress> = _syncProgress

    private val _syncHistory = MutableStateFlow<List<SyncHistoryEntry>>(emptyList())
    val syncHistory: StateFlow<List<SyncHistoryEntry>> = _syncHistory

    private val _needsCellularSyncConfirmation = MutableStateFlow(false)
    val needsCellularSyncConfirmation: StateFlow<Boolean> = _needsCellularSyncConfirmation

    // 本地缓存的卡片列表流，供主页监听
    private val _cardsFlow = MutableStateFlow<List<SharedCard>>(emptyList())
    val cardsFlow: StateFlow<List<SharedCard>> = _cardsFlow

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val dbWriteLock = Any()
    private val backgroundSyncLock = Any()
    private val activeSyncJobs = mutableSetOf<Job>()
    private val syncRunEpoch = AtomicLong(0L)
    private var lastNetworkCapabilitiesState: Triple<Boolean, Boolean, Boolean>? = null
    @Volatile private var cancelRequested = false
    @Volatile private var backgroundSyncScheduled = false
    @Volatile private var backgroundSyncPublishLocalChanges = false
    @Volatile private var syncStartedAtMillis = 0L
    @Volatile private var syncElapsedJob: Job? = null
    @Volatile private var networkCallbackRegistered = false

    /**
     * 加载本地缓存好的卡包数据，作为应用启动的主入口数据源
     */
    @Volatile private var isSuspended = false
    private val localLoader = LocalCardLoader(
        syncScope,
        isLocked = { isSuspended || SecurityLockManager.state.value.locked },
        publishCards = { _cardsFlow.value = it }
    )
    val localDataState: StateFlow<LocalCardLoadState> = localLoader.state
    private val localDataReady: Boolean get() = localDataState.value == LocalCardLoadState.READY
    private val _syncConfigured = MutableStateFlow(false)
    val syncConfigured: StateFlow<Boolean> = _syncConfigured

    fun setSuspended(context: Context, locked: Boolean) {
        val changed = isSuspended != locked
        isSuspended = locked
        if (locked) {
            WebDAVClient.clearCachedDirState()
            AndroidLocalDataCipher.clearCachedKeys()
            CardImageCodec.clearCache()
            localLoader.lock {
                _needsCellularSyncConfirmation.value = false
                _cardsFlow.value = emptyList()
                _syncHistory.value = emptyList()
                _syncConfigured.value = false
            }
            cancelCurrentSync(context, onlyIfRunning = true)
        } else if (changed || !localDataReady) {
            initLocalData(context)
        }
    }

    private fun checkUnlocked() {
        check(!isSuspended && !SecurityLockManager.state.value.locked) { "应用已锁定，请解锁后重试" }
    }

    fun initLocalData(context: Context) {
        val appContext = context.applicationContext
        localLoader.load(
            readCards = {
                val coroutine = currentCoroutineContext()
                synchronized(dbWriteLock) {
                    checkUnlocked()
                    DatabaseHelper(appContext).use { db -> db.getAllCards { coroutine.ensureActive() } }
                }
            },
            afterReady = { ticket, cards ->
                try {
                    if (localLoader.withCurrent(ticket) { migrateLegacyFavoritesIfNeeded(appContext, cards) }) {
                        // A broken history or credential envelope must not hide valid local cards.
                        try {
                            val history = loadSyncHistory(appContext)
                            currentCoroutineContext().ensureActive()
                            localLoader.withCurrent(ticket) { _syncHistory.value = history }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            localLoader.withCurrent(ticket) {
                                updateStatus("同步记录暂时无法读取，本机卡片已载入；原记录已保留", "warning", isPending(appContext))
                            }
                        }
                        val config = loadConfig(appContext)
                        currentCoroutineContext().ensureActive()
                        if (localLoader.withCurrent(ticket) { _syncConfigured.value = config.isReadyForSync }) {
                            registerNetworkCallback(appContext)
                            if (config.isReadyForSync) requestBackgroundSync(appContext, publishLocalChanges = false)
                            else updateStatus(config.syncUnavailableMessage() ?: "未配置云同步，卡片数据将保存在本地", "info", isPending(appContext))
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    localLoader.withCurrent(ticket) {
                        updateStatus("本机卡片已载入，同步配置暂时无法读取；原配置已保留", "error", isPending(appContext))
                    }
                }
            },
            onReadError = {
                updateStatus("未能读取本机数据；原数据和云端备份已保留，请解锁设备后重试", "error", isPending(appContext))
            }
        )
    }

    private fun migrateLegacyFavoritesIfNeeded(context: Context, cards: List<SharedCard>) {
        val prefs = context.getSharedPreferences("card_list_preferences", Context.MODE_PRIVATE)
        if (!prefs.contains("wallet_favorite_card_ids")) return
        val legacyFavorites = prefs.getStringSet("wallet_favorite_card_ids", emptySet()).orEmpty().toSet()
        prefs.edit().remove("wallet_favorite_card_ids").apply()
        if (legacyFavorites.isEmpty()) return
        val now = System.currentTimeMillis()
        val migrated = cards.filter { it.id in legacyFavorites && !it.isFavorite }
            .map { it.copy(isFavorite = true, lastModifyTime = now) }
        if (migrated.isNotEmpty()) {
            commitCardChanges(context, migrated)
        }
    }

    /**
     * 保存 WebDAV 云同步配置
     */
    fun saveConfig(context: Context, config: WebDAVConfig) {
        checkUnlocked()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cipher = AndroidLocalDataCipher(context)
        // Encrypt everything first: any failure leaves all previous settings untouched.
        val values = mapOf(KEY_URL to config.url, KEY_USER to config.user, KEY_PASS to config.pass, KEY_SYNC_PASSWORD to config.syncPassword)
            .mapValues { (key, value) -> if (value.isEmpty()) "" else LocalSecretEnvelope.seal(value, key, cipher) }
        val editor = prefs.edit()
        values.forEach { (key, value) -> if (value.isNotEmpty() || key == KEY_URL || key == KEY_USER) editor.putString(key, value) }
        check(editor.putBoolean(KEY_ENABLED, true).putString(KEY_NETWORK_PREFERENCE, config.networkPreference.storedValue).commit()) { "未能保存同步配置，请重试" }
        WebDAVClient.clearCachedDirState()
        synchronized(backgroundSyncLock) {
            lastNetworkCapabilitiesState = null
        }
        localLoader.withUnlocked { _syncConfigured.value = config.isReadyForSync }
        updateStatus("云同步配置已保存", "info", isPending(context))
    }

    fun loadConfig(context: Context): WebDAVConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cipher = AndroidLocalDataCipher(context)
        val keys = listOf(KEY_URL, KEY_USER, KEY_PASS, KEY_SYNC_PASSWORD)
        val raw = keys.associateWith { prefs.getString(it, "").orEmpty() }
        val values = raw.mapValues { (key, value) ->
            when {
                value.isEmpty() -> ""
                value.startsWith(LocalSecretEnvelope.PREFIX) -> LocalSecretEnvelope.open(value, key, cipher)
                key == KEY_URL || key == KEY_USER -> value
                else -> CryptoManager.decrypt(value)
            }
        }
        val migrate = raw.any { (_, value) -> value.isNotEmpty() && !value.startsWith(LocalSecretEnvelope.PREFIX) }
        if (migrate) {
            val sealed = values.mapValues { (key, value) -> if (value.isEmpty()) "" else LocalSecretEnvelope.seal(value, key, cipher) }
            val editor = prefs.edit()
            sealed.forEach { (key, value) -> editor.putString(key, value) }
            check(editor.commit()) { "未能迁移本机同步凭证；原配置已保留" }
        }
        if (prefs.contains(KEY_ENABLED) && !prefs.getBoolean(KEY_ENABLED, true)) prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        return WebDAVConfig(values.getValue(KEY_URL), values.getValue(KEY_USER), values.getValue(KEY_PASS), values.getValue(KEY_SYNC_PASSWORD), true,
            SyncNetworkPreference.fromStoredValue(prefs.getString(KEY_NETWORK_PREFERENCE, null)))
    }

    /**
     * 标记本地有改动需要待同步
     */
    fun markPending(context: Context, pending: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_PENDING, pending).apply()
        
        // 同时更新状态
        _syncStatus.update { it.copy(pending = pending) }
    }

    private fun isPending(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_PENDING, false)
    }

    private fun mutationRevision(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_MUTATION_REVISION, 0L)
    }

    private fun lastWebDAVSnapshotFilename(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_WEBDAV_SNAPSHOT, "") ?: ""
    }

    private fun saveLastWebDAVSnapshotFilename(context: Context, filename: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_WEBDAV_SNAPSHOT, filename)
            .apply()
    }

    private fun loadProcessedSnapshotFilenames(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROCESSED_SNAPSHOTS, "").orEmpty()
        val list = if (raw.isBlank()) {
            mutableListOf()
        } else {
            runCatching {
                AppJson.json.decodeFromString(ListSerializer(String.serializer()), raw).toMutableList()
            }.getOrElse { mutableListOf() }
        }
        val last = prefs.getString(KEY_LAST_WEBDAV_SNAPSHOT, "").orEmpty()
        if (last.isNotBlank() && last !in list) list.add(last)
        return list.takeLast(MAX_PROCESSED_SNAPSHOTS)
    }

    private fun rememberProcessedSnapshotFilenames(context: Context, filenames: Collection<String>) {
        val cleaned = filenames.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return
        val current = loadProcessedSnapshotFilenames(context).toMutableList()
        cleaned.forEach { name ->
            current.remove(name)
            current.add(name)
        }
        val trimmed = current.takeLast(MAX_PROCESSED_SNAPSHOTS)
        val encoded = AppJson.json.encodeToString(ListSerializer(String.serializer()), trimmed)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROCESSED_SNAPSHOTS, encoded)
            .apply()
    }

    private fun bumpMutationRevision(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getLong(KEY_MUTATION_REVISION, 0L) + 1L
        prefs.edit().putLong(KEY_MUTATION_REVISION, next).apply()
        return next
    }

    private fun updateStatus(
        msg: String,
        type: String,
        pending: Boolean,
        isSyncing: Boolean = false,
        elapsedMs: Long? = null,
        lastDurationMs: Long? = null
    ) {
        _syncStatus.update { current ->
            val resolvedElapsed = (elapsedMs ?: if (isSyncing) current.elapsedMs else 0L).coerceAtLeast(0L)
            val resolvedLastDuration = (lastDurationMs ?: current.lastDurationMs).coerceAtLeast(0L)
            SyncStatus(msg, type, isSyncing, pending, resolvedElapsed, resolvedLastDuration)
        }
    }

    private fun updateProgress(
        phase: String,
        step: Int,
        total: Int,
        detail: String = "",
        totalBytes: Long = 0L,
        transferredBytes: Long = 0L
    ) {
        if (isSuspended) return
        _syncProgress.value = SyncProgress(
            phase = phase,
            step = step,
            total = total,
            detail = detail,
            totalBytes = totalBytes.coerceAtLeast(0L),
            transferredBytes = transferredBytes.coerceAtLeast(0L)
        )
    }

    private fun startSyncElapsedTicker(startedAtMillis: Long) {
        syncStartedAtMillis = startedAtMillis
        _syncElapsedMs.value = 0L
        syncElapsedJob?.cancel()
        syncElapsedJob = syncScope.launch {
            while (true) {
                delay(1000)
                val started = syncStartedAtMillis
                if (started <= 0L) break
                _syncElapsedMs.value = (SyncTime.nowMillis() - started).coerceAtLeast(0L)
            }
        }
    }

    private fun syncDurationSince(startedAtMillis: Long): Long {
        return if (startedAtMillis > 0L) {
            (SyncTime.nowMillis() - startedAtMillis).coerceAtLeast(0L)
        } else {
            _syncElapsedMs.value.coerceAtLeast(0L)
        }
    }

    private fun stopSyncElapsedTicker(durationMs: Long = syncDurationSince(syncStartedAtMillis)): Long {
        val normalizedDuration = durationMs.coerceAtLeast(0L)
        syncElapsedJob?.cancel()
        syncElapsedJob = null
        syncStartedAtMillis = 0L
        _syncElapsedMs.value = 0L
        _syncStatus.update { current ->
            current.copy(
                isSyncing = false,
                elapsedMs = 0L,
                lastDurationMs = normalizedDuration
            )
        }
        return normalizedDuration
    }

    private fun readLocalText(context: Context, key: String): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, "").orEmpty()
        if (raw.isEmpty()) return ""
        val cipher = AndroidLocalDataCipher(context)
        if (raw.startsWith(LocalSecretEnvelope.PREFIX)) return LocalSecretEnvelope.open(raw, key, cipher)
        // Parse before migrating, so malformed legacy history is not overwritten.
        kotlinx.serialization.json.Json.parseToJsonElement(raw)
        check(prefs.edit().putString(key, LocalSecretEnvelope.seal(raw, key, cipher)).commit())
        return raw
    }
    private fun writeLocalText(context: Context, key: String, value: String) {
        // Refuse to overwrite an existing unreadable envelope.
        readLocalText(context, key)
        val sealed = LocalSecretEnvelope.seal(value, key, AndroidLocalDataCipher(context))
        check(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(key, sealed).commit())
    }
    private fun loadSyncHistory(context: Context): List<SyncHistoryEntry> {
        val raw = readLocalText(context, KEY_SYNC_HISTORY)
        return if (raw.isEmpty()) emptyList() else AppJson.json.decodeFromString(ListSerializer(SyncHistoryEntry.serializer()), raw)
    }
    private fun saveSyncHistory(context: Context, entries: List<SyncHistoryEntry>) {
        val trimmed = entries.take(30)
        writeLocalText(context, KEY_SYNC_HISTORY, AppJson.json.encodeToString(ListSerializer(SyncHistoryEntry.serializer()), trimmed))
        localLoader.withUnlocked { _syncHistory.value = trimmed }
    }
    private fun appendSyncHistory(context: Context, entry: SyncHistoryEntry) {
        try { saveSyncHistory(context, listOf(entry) + loadSyncHistory(context)) }
        catch (_: Exception) { /* Keep damaged history intact; never turn a valid card commit into data loss. */ }
    }
    private fun loadPendingMutations(context: Context): List<CardChangeDetail> {
        val raw = readLocalText(context, KEY_PENDING_MUTATIONS)
        return if (raw.isEmpty()) emptyList() else AppJson.json.decodeFromString(ListSerializer(CardChangeDetail.serializer()), raw)
    }
    private fun savePendingMutations(context: Context, entries: List<CardChangeDetail>) {
        val collapsed = entries.groupBy { it.cardId }.map { (_, items) -> collapseCardChanges(items) }.sortedBy { it.cardName }
        writeLocalText(context, KEY_PENDING_MUTATIONS, AppJson.json.encodeToString(ListSerializer(CardChangeDetail.serializer()), collapsed))
    }

    private fun clearPendingMutations(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_MUTATIONS)
            .apply()
    }

    private fun clearLastWebDAVSnapshotFilename(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_WEBDAV_SNAPSHOT)
            .remove(KEY_PROCESSED_SNAPSHOTS)
            .commit()
    }

    private fun hasInitializedProcessedSnapshots(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PROCESSED_SNAPSHOTS, "").isNullOrBlank()
    }

    internal fun snapshotUtcTimestampFromName(filename: String): Long {
        val match = SNAPSHOT_UTC_PREFIX.find(filename) ?: return 0L
        val date = match.groupValues[1]
        val hour = match.groupValues[2]
        val minute = match.groupValues[3]
        val second = match.groupValues[4]
        val millis = match.groupValues[5].takeIf { it.isNotEmpty() }?.padEnd(3, '0')
        val iso = if (millis != null) {
            "${date}T${hour}:${minute}:${second}.${millis}Z"
        } else {
            "${date}T${hour}:${minute}:${second}Z"
        }
        return SyncTime.parseMillis(iso) ?: 0L
    }

    internal fun snapshotUtcTimestamp(file: BackupFile): Long {
        val parsed = snapshotUtcTimestampFromName(file.filename)
        return if (parsed > 0L) parsed else file.lastModified
    }

    internal fun snapshotSourceTag(filename: String): String {
        return SNAPSHOT_SOURCE_TAG.find(filename)?.groupValues?.getOrNull(1).orEmpty()
    }

    /**
     * 每份 SyncV4 都是全量快照；无论空库首次恢复还是增量同步，均仅读取最新未读快照
     * 以及“15 分钟并发窗口内来自不同端”的未读快照，避免把同端历史或已被新快照覆盖的 5 份大文件（近百 MB）全部重复拉取。
     */
    internal fun selectSnapshotsToRead(
        recentAutomaticFiles: List<BackupFile>,
        hasLocalRecords: Boolean,
        newestAlreadySynced: Boolean,
        processedSet: Set<String>,
        lastSnapshotUtc: Long
    ): List<BackupFile> {
        if (recentAutomaticFiles.isEmpty()) return emptyList()
        if (hasLocalRecords && newestAlreadySynced) return emptyList()
        val unread = if (!hasLocalRecords) {
            recentAutomaticFiles
        } else {
            recentAutomaticFiles.filter { file ->
                if (file.filename in processedSet) return@filter false
                if (lastSnapshotUtc > 0L && snapshotUtcTimestamp(file) < lastSnapshotUtc) return@filter false
                true
            }
        }
        if (unread.size <= 1) return unread
        val newest = unread.first()
        val newestUtc = snapshotUtcTimestamp(newest)
        val coveredSources = LinkedHashSet<String>()
        snapshotSourceTag(newest.filename).takeIf { it.isNotEmpty() }?.let(coveredSources::add)
        val selected = mutableListOf(newest)
        for (file in unread.drop(1)) {
            val fileUtc = snapshotUtcTimestamp(file)
            if (newestUtc > 0L && fileUtc > 0L && newestUtc - fileUtc > CONCURRENT_SNAPSHOT_WINDOW_MS) continue
            val source = snapshotSourceTag(file.filename)
            if (source.isNotEmpty() && !coveredSources.add(source)) continue
            selected.add(file)
        }
        return selected
    }

    private fun safeLoadPendingMutations(context: Context): List<CardChangeDetail> {
        return runCatching { loadPendingMutations(context) }.getOrElse { emptyList() }
    }

    private fun collapseCardChanges(items: List<CardChangeDetail>): CardChangeDetail {
        if (items.any { it.kind == "deleted" }) {
            return items.last { it.kind == "deleted" }
        }
        val first = items.first()
        val last = items.last()
        if (first.kind == "added") {
            return last.copy(kind = "added")
        }
        return last
    }

    private fun diffCards(before: List<SharedCard>, after: List<SharedCard>): List<CardChangeDetail> {
        val beforeById = before.associateBy { it.id }
        val afterById = after.associateBy { it.id }
        val cardIds = (beforeById.keys + afterById.keys).sorted()
        return cardIds.mapNotNull { id ->
            val oldCard = beforeById[id]
            val newCard = afterById[id]
            when {
                oldCard == null && newCard != null -> buildCardChange("added", null, newCard)
                oldCard != null && newCard == null -> buildCardChange("deleted", oldCard, null)
                oldCard != null && newCard != null -> buildCardChange("modified", oldCard, newCard)
                else -> null
            }
        }
    }

    private fun buildCardChange(kind: String, before: SharedCard?, after: SharedCard?): CardChangeDetail? {
        val card = after ?: before ?: return null
        val fields = when (kind) {
            "added" -> snapshotFields(card, isNew = true)
            "deleted" -> snapshotFields(card, isNew = false)
            else -> compareFields(before ?: return null, after ?: return null)
        }
        if (kind == "modified" && fields.isEmpty()) return null
        return CardChangeDetail(
            kind = kind,
            cardId = card.id,
            cardName = cardDisplayName(card),
            fields = fields
        )
    }

    private fun snapshotFields(card: SharedCard, isNew: Boolean): List<FieldChangeDetail> {
        return listOf(
            "卡类别" to cardCategoryText(card),
            "国家 / 地区" to card.country,
            "发卡银行" to card.bank,
            "卡片别名" to card.alias,
            "卡片等级" to card.level,
            "卡号" to maskCardNumber(card.cardNumber),
            "有效期" to card.valid,
            "额度" to "${card.type} ${formatAmount(card.limit)}",
            "结算币种" to card.type,
            "共享额度" to if (card.isSharedLimit) "是" else "否",
            "账单日" to card.accountBillDate,
            "还款日" to card.dueDate,
            "账单日消费计入" to if (card.billingDaySpendingToNextBill) "下期账单" else "当期账单",
            "年费金额" to "${card.type} ${formatAmount(card.annualFee)}",
            "年费状态" to qualificationText(card.isQualified),
            "下次年费收取日" to formatDate(card.nextAnnualFeeCollectionTime),
            "上次提额时间" to formatDate(card.lastTime),
            "权益" to card.equity,
            "备注" to card.remark,
            "收藏" to if (card.isFavorite) "已收藏" else "未设置",
            "卡片图片" to imageCountText(card.cardImages.size)
        ).mapNotNull { (label, value) ->
            if (value.isBlank() || value == "未设置") return@mapNotNull null
            FieldChangeDetail(
                label = label,
                oldValue = if (isNew) "" else formatValue(value),
                newValue = if (isNew) formatValue(value) else ""
            )
        }
    }

    private fun compareFields(before: SharedCard, after: SharedCard): List<FieldChangeDetail> {
        val fields = listOf(
            Triple("卡类别", cardCategoryText(before), cardCategoryText(after)),
            Triple("国家 / 地区", before.country, after.country),
            Triple("发卡银行", before.bank, after.bank),
            Triple("卡片别名", before.alias, after.alias),
            Triple("卡片等级", before.level, after.level),
            Triple("卡号", maskCardNumber(before.cardNumber), maskCardNumber(after.cardNumber)),
            Triple("有效期", before.valid, after.valid),
            Triple("额度", "${before.type} ${formatAmount(before.limit)}", "${after.type} ${formatAmount(after.limit)}"),
            Triple("结算币种", before.type, after.type),
            Triple("共享额度", if (before.isSharedLimit) "是" else "否", if (after.isSharedLimit) "是" else "否"),
            Triple("账单日", before.accountBillDate, after.accountBillDate),
            Triple("还款日", before.dueDate, after.dueDate),
            Triple(
                "账单日消费计入",
                if (before.billingDaySpendingToNextBill) "下期账单" else "当期账单",
                if (after.billingDaySpendingToNextBill) "下期账单" else "当期账单"
            ),
            Triple("年费金额", "${before.type} ${formatAmount(before.annualFee)}", "${after.type} ${formatAmount(after.annualFee)}"),
            Triple("年费状态", qualificationText(before.isQualified), qualificationText(after.isQualified)),
            Triple("下次年费收取日", formatDate(before.nextAnnualFeeCollectionTime), formatDate(after.nextAnnualFeeCollectionTime)),
            Triple("上次提额时间", formatDate(before.lastTime), formatDate(after.lastTime)),
            Triple("权益", before.equity, after.equity),
            Triple("备注", before.remark, after.remark),
            Triple("收藏", if (before.isFavorite) "已收藏" else "未收藏", if (after.isFavorite) "已收藏" else "未收藏"),
            Triple("卡片图片", imageCountText(before.cardImages.size), imageCountText(after.cardImages.size))
        )
        return fields.mapNotNull { (label, oldValue, newValue) ->
            val oldText = formatValue(oldValue)
            val newText = formatValue(newValue)
            if (oldText == newText) null else FieldChangeDetail(label, oldText, newText)
        }
    }

    private fun cardDisplayName(card: SharedCard): String {
        val alias = card.alias.trim()
        val bank = card.bank.trim().ifEmpty { "未知银行" }
        val suffix = maskCardNumber(card.cardNumber)
        return listOf(bank, alias, suffix).filter { it.isNotBlank() && it != "未设置" }.joinToString(" / ")
    }

    private fun cardCategoryText(card: SharedCard): String {
        return if (card.cardCategory == "debit") "储蓄卡" else "信用卡"
    }

    private fun maskCardNumber(value: String): String {
        val digits = value.filter { it.isDigit() }
        if (digits.isBlank()) return "未设置"
        return "**** **** **** ${digits.takeLast(4)}"
    }

    private fun formatAmount(value: Double): String = String.format(Locale.US, "%,.0f", value)

    private fun formatValue(value: String): String = value.trim().ifEmpty { "未设置" }

    private fun formatDurationText(durationMs: Long): String {
        val totalSeconds = ((durationMs.coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val hours = minutes / 60L
        val remainingMinutes = minutes % 60L
        return when {
            hours > 0L -> "${hours}小时${remainingMinutes}分${seconds}秒"
            minutes > 0L -> "${minutes}分${seconds}秒"
            else -> "${seconds}秒"
        }
    }

    private fun qualificationText(value: String): String = when (value) {
        "1" -> "已达标"
        "2" -> "未达标"
        "3" -> "终免年费"
        else -> "未达标"
    }

    private fun formatDate(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "未设置"
        return SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(epochMs))
    }

    private fun imageCountText(count: Int): String {
        return if (count <= 0) "未设置" else "$count 张"
    }

    private fun loadMergedLocalRecords(db: DatabaseHelper): List<CardSyncRecord> {
        var localRecords = db.getAllSyncRecords()
        if (localRecords.isEmpty()) {
            val existingCards = db.getAllCards()
            if (existingCards.isNotEmpty()) {
                val legacyRecords = existingCards.map { card ->
                    CardSyncRecord(
                        cardId = card.id,
                        changedAt = SyncTime.isoFromMillis(card.lastModifyTime),
                        state = "active",
                        card = card
                    )
                }
                db.saveSyncRecords(legacyRecords)
                localRecords = legacyRecords
            }
        }
        return SyncMergeEngine.merge(localRecords)
    }

    /**
     * 产生一条新增或修改的本地变动，写入本地账本
     */
    fun commitCardChange(context: Context, card: SharedCard) = commitCardChanges(context, listOf(card))
    fun commitCardDelete(context: Context, cardId: String) = commitCardChanges(context, emptyList(), setOf(cardId))

    /** 供 UI 事件调用的非阻塞异步落库入口，避免 SQLite 写入与加密阻塞主线程渲染。 */
    fun commitCardChangeAsync(context: Context, card: SharedCard) = commitCardChangesAsync(context, listOf(card))
    fun commitCardDeleteAsync(context: Context, cardId: String) = commitCardChangesAsync(context, emptyList(), setOf(cardId))
    fun commitCardChangesAsync(context: Context, changedCards: List<SharedCard>, deletedCardIDs: Set<String> = emptySet()) {
        val appContext = context.applicationContext
        syncScope.launch {
            runCatching { commitCardChanges(appContext, changedCards, deletedCardIDs) }
        }
    }

    fun commitCardChanges(context: Context, changedCards: List<SharedCard>, deletedCardIDs: Set<String> = emptySet()) {
        checkUnlocked()
        if (changedCards.isEmpty() && deletedCardIDs.isEmpty()) return
        val appContext = context.applicationContext
        val latestCards = synchronized(dbWriteLock) {
            checkUnlocked()
            DatabaseHelper(appContext).use { db ->
                val changes = mutableListOf<CardChangeDetail>()
                val records = mutableListOf<CardSyncRecord>()
                val cards = changedCards.filter { it.id !in deletedCardIDs }.distinctBy { it.id }.map { input ->
                    val id = input.id.ifBlank { UUID.randomUUID().toString() }
                    val before = db.getCardById(id)
                    val now = SyncTime.nextMillis(db.getSyncRecordById(id)?.changedAt)
                    val card = input.copy(id = id, cardCategory = if (input.cardCategory == "debit") "debit" else "credit", lastModifyTime = now)
                    records += CardSyncRecord(cardId = id, changedAt = SyncTime.isoFromMillis(now), state = "active", card = card)
                    buildCardChange(if (before == null) "added" else "modified", before, card)?.let(changes::add)
                    card
                }
                deletedCardIDs.forEach { id ->
                    val before = db.getCardById(id)
                    val now = SyncTime.nextMillis(db.getSyncRecordById(id)?.changedAt)
                    records += CardSyncRecord(cardId = id, changedAt = SyncTime.isoFromMillis(now), state = "deleted")
                    buildCardChange("deleted", before, null)?.let(changes::add)
                }
                checkUnlocked()
                db.commitLocalChanges(records, cards, deletedCardIDs)
                // Ledger+cards are already durable. A history failure must not conceal that commit.
                try { savePendingMutations(appContext, loadPendingMutations(appContext) + changes) } catch (_: Exception) { }
                bumpMutationRevision(appContext)
                markPending(appContext, true)
                // 增量更新内存卡片列表，避免每次收藏/单卡保存都触发全表解密重读
                val baseList = _cardsFlow.value
                if (localDataReady) {
                    val map = baseList.associateByTo(LinkedHashMap()) { it.id }
                    deletedCardIDs.forEach { map.remove(it) }
                    cards.forEach { map[it.id] = it }
                    map.values.sortedWith(compareBy<SharedCard> { it.bank }.thenBy { it.alias }.thenBy { it.id })
                } else {
                    db.getAllCards()
                }
            }
        }
        localLoader.withUnlocked { _cardsFlow.value = latestCards }
        requestBackgroundSync(appContext, publishLocalChanges = true, debounceMs = LOCAL_UPLOAD_DEBOUNCE_MS)
    }

    /**
     * 核心双向同步机制（协程挂起函数）
     * @param publishLocalChanges 是否强制发布当前本机数据；后台本地变更同步也会使用此参数
     * @param manualRequest 是否由用户主动发起，用于移动数据确认策略
     */
    suspend fun synchronize(
        context: Context,
        publishLocalChanges: Boolean = false,
        manualRequest: Boolean = false,
        cellularConfirmed: Boolean = false
    ) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (isSuspended || SecurityLockManager.state.value.locked) return@withLock
            val appContext = context.applicationContext
            val config = try { loadConfig(appContext) } catch (_: Exception) {
                updateStatus("未能读取同步凭证；原配置已保留", "error", isPending(appContext))
                return@withLock
            }
            val syncUnavailableMessage = config.syncUnavailableMessage()
            if (syncUnavailableMessage != null) {
                stopSyncElapsedTicker(0L)
                withContext(Dispatchers.Main) {
                    updateStatus(syncUnavailableMessage, if (config.isEnabled) "warning" else "info", isPending(appContext))
                    updateProgress("等待配置", 0, 0, syncUnavailableMessage)
                }
                return@withLock
            }
            if (isUsingCellular(appContext)) {
                if (manualRequest && !cellularConfirmed) {
                    _needsCellularSyncConfirmation.value = true
                    return@withLock
                }
                if (!manualRequest && config.networkPreference == SyncNetworkPreference.WIFI_ONLY) {
                    withContext(Dispatchers.Main) {
                        updateStatus("已暂停自动同步：当前使用移动数据", "warning", isPending(appContext))
                        updateProgress("等待 Wi‑Fi", 0, 0, "自动同步仅使用 Wi‑Fi，连接 Wi‑Fi 后将自动重试")
                    }
                    return@withLock
                }
            }

            currentCoroutineContext().ensureActive()
            cancelRequested = false
            val myRunEpoch = syncRunEpoch.incrementAndGet()
            fun isRunCancelled(): Boolean =
                isSuspended || SecurityLockManager.state.value.locked || cancelRequested || syncRunEpoch.get() != myRunEpoch
            fun ensureRunActive() {
                if (isRunCancelled()) {
                    throw CancellationException("同步已被手动终止")
                }
            }
            fun updateRunProgress(
                phase: String,
                step: Int,
                total: Int,
                detail: String = "",
                totalBytes: Long = 0L,
                transferredBytes: Long = 0L
            ) {
                if (isRunCancelled()) return
                updateProgress(phase, step, total, detail, totalBytes, transferredBytes)
            }
            val startedAtMillis = SyncTime.nowMillis()
            val startedAt = SyncTime.isoFromMillis(startedAtMillis)
            startSyncElapsedTicker(startedAtMillis)
            var pendingLocalChangesAtStart = emptyList<CardChangeDetail>()
            var localChangesForHistory = emptyList<CardChangeDetail>()
            var downloadedFilenames = emptyList<String>()
            var uploadedFilename = ""
            var remoteChangeDetails = emptyList<CardChangeDetail>()
            var needsFollowUpSync = false

            val db = DatabaseHelper(appContext)
            try {
                pendingLocalChangesAtStart = safeLoadPendingMutations(appContext)
                localChangesForHistory = pendingLocalChangesAtStart

                withContext(Dispatchers.Main) {
                    if (!isRunCancelled()) {
                        updateStatus("正在同步云端数据...", "info", isPending(appContext), isSyncing = true, elapsedMs = 0L, lastDurationMs = 0L)
                        updateRunProgress("准备同步", 1, 6, "正在整理本机修改")
                    }
                }

                // 仅做 O(1) 存在性探测，避免在检查云端是否有变化前整表解密全部卡片与图片。
                val hasLocalRecords = synchronized(dbWriteLock) {
                    db.hasAnyLocalData()
                }
                ensureRunActive()

                withContext(Dispatchers.Main) {
                    updateRunProgress("读取云端", 2, 6, "正在查找云同步文件")
                }

                // 2. 从云端拉取备份列表并筛选自动同步文件
                val rawFiles = WebDAVClient.getBackupList(config.url, config.user, config.pass, isCancelled = ::isRunCancelled)
                ensureRunActive()
                val automaticFiles = rawFiles.filter { file ->
                    file.filename.contains("[SyncV4]") && file.filename.contains("[自]")
                }.sortedWith(
                    compareByDescending<BackupFile> { snapshotUtcTimestamp(it) }
                        .thenByDescending { it.lastModified }
                        .thenByDescending { it.filename }
                )
                val recentAutomaticFiles = automaticFiles.take(MAX_SNAPSHOTS_TO_MERGE)
                val newestFilename = automaticFiles.firstOrNull()?.filename.orEmpty()
                val lastSnapshotFilename = lastWebDAVSnapshotFilename(appContext)
                val newestAlreadySynced = newestFilename.isNotBlank() && newestFilename == lastSnapshotFilename
                val processedSet = loadProcessedSnapshotFilenames(appContext).toSet()
                val processedInitialized = hasInitializedProcessedSnapshots(appContext)
                val lastSnapshotUtc = if (!processedInitialized && lastSnapshotFilename.isNotBlank()) {
                    snapshotUtcTimestampFromName(lastSnapshotFilename)
                } else {
                    0L
                }
                val hasPendingAtStart = isPending(appContext)
                val unreadRecentFiles = selectSnapshotsToRead(
                    recentAutomaticFiles = recentAutomaticFiles,
                    hasLocalRecords = hasLocalRecords,
                    newestAlreadySynced = newestAlreadySynced,
                    processedSet = processedSet,
                    lastSnapshotUtc = lastSnapshotUtc
                )
                val filesToRead = if (unreadRecentFiles.isEmpty() && publishLocalChanges && !hasPendingAtStart && !newestAlreadySynced && recentAutomaticFiles.isNotEmpty()) {
                    recentAutomaticFiles.take(1)
                } else {
                    unreadRecentFiles
                }
                downloadedFilenames = filesToRead.map { it.filename }
                val canSkipSnapshotDownload = !publishLocalChanges &&
                    !hasPendingAtStart &&
                    hasLocalRecords &&
                    newestFilename.isNotBlank() &&
                    (newestAlreadySynced || filesToRead.isEmpty())

                val totalFilesText = if (automaticFiles.size > filesToRead.size) {
                    "，云端共有 ${automaticFiles.size} 份，仅读取最近 ${filesToRead.size} 份"
                } else {
                    ""
                }

                if (!publishLocalChanges && automaticFiles.isEmpty()) {
                    appendSyncHistory(
                        appContext,
                        SyncHistoryEntry(
                            id = UUID.randomUUID().toString(),
                            startedAt = startedAt,
                            finishedAt = SyncTime.nowIso(),
                            status = "warning",
                            message = "云端还没有同步文件",
                            durationMs = syncDurationSince(startedAtMillis),
                            downloadedFiles = rawFiles.map { it.filename },
                            localChanges = pendingLocalChangesAtStart
                        )
                    )
                    withContext(Dispatchers.Main) {
                        val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                        updateStatus("云端还没有新版同步文件，可点击“立即同步”用当前本机数据初始化云同步", "warning", true, lastDurationMs = durationMs)
                        updateProgress("等待初始化", 0, 0, "耗时 ${formatDurationText(durationMs)}；旧版同步文件不会参与本次同步")
                    }
                    return@withLock
                }

                if (canSkipSnapshotDownload) {
                    rememberProcessedSnapshotFilenames(appContext, recentAutomaticFiles.map { it.filename })
                    appendSyncHistory(
                        appContext,
                        SyncHistoryEntry(
                            id = UUID.randomUUID().toString(),
                            startedAt = startedAt,
                            finishedAt = SyncTime.nowIso(),
                            status = "success",
                            message = "云端文件未变化，已跳过下载解析",
                            durationMs = syncDurationSince(startedAtMillis),
                            downloadedFiles = emptyList(),
                            localChanges = emptyList(),
                            remoteChanges = emptyList()
                        )
                    )
                    withContext(Dispatchers.Main) {
                        val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                        updateStatus("云端文件未变化，已跳过下载解析", "success", false, lastDurationMs = durationMs)
                        updateProgress("同步完成", 6, 6, "耗时 ${formatDurationText(durationMs)}；云端最新文件未变化")
                    }
                    return@withLock
                }

                val totalDownloadBytes = filesToRead.sumOf { it.size.coerceAtLeast(0L) }
                runCatching {
                    android.util.Log.i(
                        "CardWalletSync",
                        "plan: total=${automaticFiles.size} read=${filesToRead.size} bytes=$totalDownloadBytes hasLocal=$hasLocalRecords"
                    )
                }
                val downloadDetail = if (filesToRead.size == 1) {
                    "正在下载最新云同步快照$totalFilesText，网络慢时会自动续传"
                } else {
                    "正在逐份下载 ${filesToRead.size} 份云同步文件$totalFilesText，网络慢时会自动续传"
                }
                val downloadProgressLock = Any()
                var downloadedBytes = 0L
                var lastDownloadProgressReportAt = 0L
                fun reportDownloadDelta(delta: Long, force: Boolean = false) {
                    if (isRunCancelled() || delta == 0L || totalDownloadBytes <= 0L) return
                    val now = SyncTime.nowMillis()
                    val (currentBytes, shouldReport) = synchronized(downloadProgressLock) {
                        downloadedBytes = (downloadedBytes + delta).coerceIn(0L, totalDownloadBytes)
                        val canReport = force ||
                            downloadedBytes >= totalDownloadBytes ||
                            now - lastDownloadProgressReportAt >= PROGRESS_UI_INTERVAL_MS
                        if (canReport) {
                            lastDownloadProgressReportAt = now
                        }
                        downloadedBytes to canReport
                    }
                    if (!shouldReport || isRunCancelled()) return
                    updateRunProgress(
                        "读取文件",
                        3,
                        6,
                        downloadDetail,
                        totalBytes = totalDownloadBytes,
                        transferredBytes = currentBytes
                    )
                }

                if (filesToRead.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        updateRunProgress(
                            "读取文件",
                            3,
                            6,
                            downloadDetail,
                            totalBytes = totalDownloadBytes,
                            transferredBytes = 0L
                        )
                    }
                }

                // 3. 顺序下载并边解码边增量合并，避免并发大文件请求触发 WebDAV 限流/断连并降低峰值内存占用。
                var remoteRecords = emptyList<CardSyncRecord>()
                var newestSnapshotRecords: List<CardSyncRecord>? = null

                suspend fun readAndMergeSnapshot(index: Int, file: BackupFile): String? {
                    ensureRunActive()
                    withContext(Dispatchers.Main) {
                        updateRunProgress(
                            "读取文件",
                            3,
                            6,
                            if (filesToRead.size == 1) {
                                "正在读取最新快照：${file.filename}"
                            } else {
                                "正在读取 ${index + 1}/${filesToRead.size}：${file.filename}"
                            },
                            totalBytes = totalDownloadBytes,
                            transferredBytes = downloadedBytes
                        )
                    }
                    var fileDownloadedBytes = 0L
                    val dlStart = System.currentTimeMillis()
                    val fileContent = try {
                        WebDAVClient.restoreBackupOrThrow(
                            config.url,
                            config.user,
                            config.pass,
                            file.filename,
                            onProgress = { bytesRead ->
                                val delta = bytesRead - fileDownloadedBytes
                                fileDownloadedBytes = bytesRead
                                if (delta != 0L) {
                                    reportDownloadDelta(delta)
                                }
                            },
                            isCancelled = ::isRunCancelled,
                            partialCacheDir = File(appContext.cacheDir, "sync-download"),
                            expectedSize = file.size,
                            expectedLastModified = file.lastModified
                        )
                    } catch (_: WebDAVClient.TransferCancelledException) {
                        throw CancellationException("同步已被手动终止")
                    } catch (e: IOException) {
                        if (isRunCancelled()) throw CancellationException("同步已被手动终止")
                        e.printStackTrace()
                        val msg = e.message?.trim().orEmpty()
                        return if (msg.startsWith("同步文件下载失败")) msg else "同步文件下载失败：${msg.ifEmpty { "网络超时或连接中断" }}"
                    }
                    ensureRunActive()
                    if (fileContent.isEmpty()) {
                        return "同步文件下载失败：响应为空"
                    }
                    val remainingBytes = file.size - fileDownloadedBytes
                    if (remainingBytes > 0L) {
                        reportDownloadDelta(remainingBytes, force = true)
                    }
                    val decStart = System.currentTimeMillis()
                    val decryptedJson = try {
                        CryptoManager.decryptSyncEnvelopeV4(fileContent, config.syncPassword)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        return "同步文件无法解密，请检查同步密钥：${file.filename}"
                    }
                    val snapshot = try {
                        AppJson.json.decodeFromString<SyncSnapshot>(decryptedJson)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        return "同步文件已解密但快照格式无法解析：${file.filename}"
                    }
                    if (snapshot.schemaVersion != "4.0.0") {
                        return "同步文件版本不支持：${file.filename}"
                    }
                    runCatching {
                        android.util.Log.i(
                            "CardWalletSync",
                            "snapshot[${index + 1}/${filesToRead.size}]: dlMs=${decStart - dlStart} decParseMs=${System.currentTimeMillis() - decStart} chars=${fileContent.length} records=${snapshot.records.size}"
                        )
                    }
                    if (file.filename == newestFilename) {
                        newestSnapshotRecords = SyncMergeEngine.merge(snapshot.records)
                    }
                    remoteRecords = SyncMergeEngine.merge(remoteRecords, snapshot.records)
                    return null
                }
                if (filesToRead.isNotEmpty()) {
                    filesToRead.forEachIndexed { index, file ->
                        val failureMessage = readAndMergeSnapshot(index, file)
                        if (failureMessage != null) {
                            throw IllegalArgumentException(failureMessage)
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    updateRunProgress("合并数据", 4, 6, "正在合并本机和云端修改")
                }

                lateinit var mergedRecords: List<CardSyncRecord>
                lateinit var activeCards: List<SharedCard>
                var changedByRemote = false
                var snapshotRevision = 0L

                // 4/5. 落库前读取一次最新本地账本，仅在云端产生差异时增量写入数据库，避免无改动全量覆写。
                synchronized(dbWriteLock) {
                    ensureRunActive()
                    val latestLocalRecords = loadMergedLocalRecords(db)
                    val localById = latestLocalRecords.associateBy { it.cardId }
                    mergedRecords = if (remoteRecords.isEmpty()) {
                        latestLocalRecords
                    } else {
                        SyncMergeEngine.merge(latestLocalRecords, remoteRecords)
                    }
                    changedByRemote = latestLocalRecords != mergedRecords

                    activeCards = SyncMergeEngine.extractActiveCards(mergedRecords)
                        .sortedWith(compareBy<SharedCard> { it.bank }.thenBy { it.alias }.thenBy { it.id })
                    ensureRunActive()
                    if (changedByRemote) {
                        val beforeActiveCards = SyncMergeEngine.extractActiveCards(latestLocalRecords)
                        val changedRecords = mergedRecords.filter { rec -> localById[rec.cardId] != rec }
                        val upsertedCards = changedRecords.mapNotNull { rec -> if (rec.state == "active") rec.card else null }
                        val deletedIds = changedRecords.filter { it.state != "active" }.map { it.cardId }.toSet()
                        db.applySyncedDelta(changedRecords, upsertedCards, deletedIds)
                        remoteChangeDetails = diffCards(beforeActiveCards, activeCards)
                    }
                    snapshotRevision = mutationRevision(appContext)
                    localChangesForHistory = safeLoadPendingMutations(appContext)
                }
                ensureRunActive()

                withContext(Dispatchers.Main) {
                    updateRunProgress("保存云端", 5, 6, "检查是否需要把最新内容保存到云端")
                }

                // 6. 是否需要把最新合流数据发布回云端？
                // 当无本地待上传变更且云端最新快照已经完全等于合流结果时，无需重复加密并整份回传。
                val hasPending = isPending(appContext)
                val cloudAlreadyMatchesMerged = newestFilename.isNotBlank() &&
                    ((newestSnapshotRecords != null && mergedRecords == newestSnapshotRecords) ||
                        (filesToRead.isEmpty() && newestAlreadySynced && !hasPending))
                val shouldUploadMergedSnapshot =
                    hasPending ||
                        (automaticFiles.isEmpty() && mergedRecords.isNotEmpty()) ||
                        (changedByRemote && !cloudAlreadyMatchesMerged) ||
                        (publishLocalChanges && !cloudAlreadyMatchesMerged && mergedRecords.isNotEmpty())
                if (shouldUploadMergedSnapshot) {
                    val isoNow = SyncTime.nowIso()
                    val snapshot = SyncSnapshot(
                        generatedAt = isoNow,
                        records = mergedRecords
                    )
                    val timeFilename = isoNow.replace(":", "-").replace(".", "-")
                    val activeCount = activeCards.size
                    val filename = "${timeFilename}---($activeCount)[SyncV4][Android][自].json"
                    val uploadSuccess = SyncUpload.prepare(
                        File(appContext.cacheDir, "sync-upload"), snapshot, config.syncPassword,
                        checkpoint = ::ensureRunActive
                    ).use { upload ->
                        val uploadBytes = upload.size
                        updateRunProgress("保存云端", 5, 6, "正在写入 WebDAV 加密快照",
                            totalBytes = uploadBytes, transferredBytes = 0L)
                        var lastUploadProgressReportAt = 0L
                        WebDAVClient.uploadSyncSnapshot(
                            config.url, config.user, config.pass, filename, upload,
                            onProgress = { bytesSent ->
                                ensureRunActive()
                                val currentBytes = bytesSent.coerceIn(0L, uploadBytes)
                                val now = SyncTime.nowMillis()
                                if (currentBytes == uploadBytes || now - lastUploadProgressReportAt >= PROGRESS_UI_INTERVAL_MS) {
                                    lastUploadProgressReportAt = now
                                    updateRunProgress("保存云端", 5, 6, "正在写入 WebDAV 加密快照",
                                        totalBytes = uploadBytes, transferredBytes = currentBytes)
                                }
                            },
                            isCancelled = ::isRunCancelled
                        )
                    }
                    ensureRunActive()
                    if (uploadSuccess) {
                        uploadedFilename = filename
                        synchronized(dbWriteLock) {
                            saveLastWebDAVSnapshotFilename(appContext, filename)
                            rememberProcessedSnapshotFilenames(appContext, recentAutomaticFiles.map { it.filename } + filename)
                            if (mutationRevision(appContext) == snapshotRevision) {
                                markPending(appContext, false)
                                clearPendingMutations(appContext)
                            } else {
                                needsFollowUpSync = true
                                markPending(appContext, true)
                            }
                        }

                        // 7. 冗余文件清理：新快照已成功上传，清理阶段出错不推翻本次同步成功结果
                        try {
                            val knownAtStart = automaticFiles.mapTo(HashSet()) { it.filename }
                            val updatedFiles = WebDAVClient.getBackupList(config.url, config.user, config.pass, isCancelled = ::isRunCancelled)
                            ensureRunActive()
                            val oldAutoFiles = updatedFiles.filter { file ->
                                file.filename.contains("[SyncV4]") && file.filename.contains("[自]")
                            }.sortedWith(
                                compareByDescending<BackupFile> { snapshotUtcTimestamp(it) }
                                    .thenByDescending { it.lastModified }
                                    .thenByDescending { it.filename }
                            )
                            val keepFilenames = buildSet {
                                add(filename)
                                oldAutoFiles.forEach { file ->
                                    if (size < MAX_SNAPSHOTS_TO_MERGE) {
                                        add(file.filename)
                                    }
                                }
                            }
                            val filesToDelete = oldAutoFiles.filter { file ->
                                file.filename != filename &&
                                    file.filename !in keepFilenames &&
                                    file.filename in knownAtStart
                            }
                            if (filesToDelete.isNotEmpty()) {
                                coroutineScope {
                                    filesToDelete.map { fileDel ->
                                        async(Dispatchers.IO) {
                                            ensureRunActive()
                                            WebDAVClient.deleteBackup(config.url, config.user, config.pass, fileDel.filename, isCancelled = ::isRunCancelled)
                                        }
                                    }.awaitAll()
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: WebDAVClient.TransferCancelledException) {
                            throw e
                        } catch (_: Exception) {
                            // 清理旧快照失败不影响本次已上传成功的最新快照
                        }
                    } else {
                        throw IOException("云端上传同步文件失败")
                    }
                } else {
                    synchronized(dbWriteLock) {
                        rememberProcessedSnapshotFilenames(appContext, recentAutomaticFiles.map { it.filename })
                        if (mutationRevision(appContext) != snapshotRevision) {
                            needsFollowUpSync = true
                        } else if (newestFilename.isNotBlank()) {
                            saveLastWebDAVSnapshotFilename(appContext, newestFilename)
                        }
                    }
                }

                appendSyncHistory(
                    appContext,
                    SyncHistoryEntry(
                        id = UUID.randomUUID().toString(),
                        startedAt = startedAt,
                        finishedAt = SyncTime.nowIso(),
                        status = "success",
                        message = when {
                            needsFollowUpSync -> "同步成功：同步期间有新修改，正在继续同步"
                            uploadedFilename.isEmpty() && changedByRemote -> "同步成功：云端数据已恢复到本机"
                            else -> "同步成功：本机与云端已更新"
                        },
                        durationMs = syncDurationSince(startedAtMillis),
                        uploadedFile = uploadedFilename,
                        downloadedFiles = downloadedFilenames,
                        localChanges = localChangesForHistory,
                        remoteChanges = remoteChangeDetails
                    )
                )

                // 8. 刷新主页卡片列表流（无新编辑时直接复用合并结果，避免二次全表解密读取）
                val currentCards = if (changedByRemote || mutationRevision(appContext) != snapshotRevision) {
                    synchronized(dbWriteLock) {
                        if (mutationRevision(appContext) == snapshotRevision) activeCards else db.getAllCards()
                    }
                } else {
                    null
                }
                withContext(Dispatchers.Main) {
                    val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                    if (currentCards != null) {
                        localLoader.withUnlocked { _cardsFlow.value = currentCards }
                    }
                    if (needsFollowUpSync) {
                        updateStatus("本次同步完成，检测到期间又有新修改，正在继续同步", "info", true, lastDurationMs = durationMs)
                        updateProgress("继续同步", 6, 6, "本轮耗时 ${formatDurationText(durationMs)}，新修改已保留，将继续发布到云端")
                    } else {
                        updateStatus("云端同步成功，本机已是最新状态", "success", isPending(appContext), lastDurationMs = durationMs)
                        val detail = if (uploadedFilename.isEmpty() && changedByRemote) {
                            "耗时 ${formatDurationText(durationMs)}；已下载云端最新快照"
                        } else {
                            "耗时 ${formatDurationText(durationMs)}；新增 ${remoteChangeDetails.count { it.kind == "added" }}，修改 ${remoteChangeDetails.count { it.kind == "modified" }}，删除 ${remoteChangeDetails.count { it.kind == "deleted" }}"
                        }
                        updateProgress("同步完成", 6, 6, detail)
                    }
                }
                if (needsFollowUpSync) {
                    requestBackgroundSync(appContext, publishLocalChanges = true)
                }

            } catch (e: WebDAVClient.TransferCancelledException) {
                withContext(NonCancellable) {
                    appendSyncHistory(
                        appContext,
                        SyncHistoryEntry(
                            id = UUID.randomUUID().toString(),
                            startedAt = startedAt,
                            finishedAt = SyncTime.nowIso(),
                            status = "warning",
                            message = "同步已终止：本机未同步修改已保留",
                            durationMs = syncDurationSince(startedAtMillis),
                            uploadedFile = uploadedFilename,
                            downloadedFiles = downloadedFilenames,
                            localChanges = safeLoadPendingMutations(appContext),
                            remoteChanges = remoteChangeDetails
                        )
                    )
                    withContext(Dispatchers.Main) {
                        val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                        updateStatus("同步已终止，本机未同步修改已保留", "warning", isPending(appContext), lastDurationMs = durationMs)
                        updateProgress("已终止", 0, 0, "本次已运行 ${formatDurationText(durationMs)}，可重新点击立即同步")
                    }
                }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    appendSyncHistory(
                        appContext,
                        SyncHistoryEntry(
                            id = UUID.randomUUID().toString(),
                            startedAt = startedAt,
                            finishedAt = SyncTime.nowIso(),
                            status = "warning",
                            message = "同步已终止：本机未同步修改已保留",
                            durationMs = syncDurationSince(startedAtMillis),
                            uploadedFile = uploadedFilename,
                            downloadedFiles = downloadedFilenames,
                            localChanges = safeLoadPendingMutations(appContext),
                            remoteChanges = remoteChangeDetails
                        )
                    )
                    withContext(Dispatchers.Main) {
                        val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                        updateStatus("同步已终止，本机未同步修改已保留", "warning", isPending(appContext), lastDurationMs = durationMs)
                        updateProgress("已终止", 0, 0, "本次已运行 ${formatDurationText(durationMs)}，可重新点击立即同步")
                    }
                }
                throw e
            } catch (e: Exception) {
                if (cancelRequested) {
                    withContext(NonCancellable) {
                        appendSyncHistory(
                            appContext,
                            SyncHistoryEntry(
                                id = UUID.randomUUID().toString(),
                                startedAt = startedAt,
                                finishedAt = SyncTime.nowIso(),
                                status = "warning",
                                message = "同步已终止：本机未同步修改已保留",
                                durationMs = syncDurationSince(startedAtMillis),
                                uploadedFile = uploadedFilename,
                                downloadedFiles = downloadedFilenames,
                                localChanges = safeLoadPendingMutations(appContext),
                                remoteChanges = remoteChangeDetails
                            )
                        )
                        withContext(Dispatchers.Main) {
                            val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                            updateStatus("同步已终止，本机未同步修改已保留", "warning", isPending(appContext), lastDurationMs = durationMs)
                            updateProgress("已终止", 0, 0, "本次已运行 ${formatDurationText(durationMs)}，可重新点击立即同步")
                        }
                    }
                    return@withLock
                }
                e.printStackTrace()
                appendSyncHistory(
                    appContext,
                    SyncHistoryEntry(
                        id = UUID.randomUUID().toString(),
                        startedAt = startedAt,
                        finishedAt = SyncTime.nowIso(),
                        status = "error",
                        message = "同步失败：${e.message ?: "未知错误"}",
                        durationMs = syncDurationSince(startedAtMillis),
                        uploadedFile = uploadedFilename,
                        downloadedFiles = downloadedFilenames,
                        localChanges = safeLoadPendingMutations(appContext).ifEmpty { pendingLocalChangesAtStart },
                        remoteChanges = remoteChangeDetails
                    )
                )
                // 同步失败，保留本地挂起标志，提示用户
                withContext(Dispatchers.Main) {
                    val durationMs = stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                    updateStatus("同步失败，本机改动已妥善保留，稍后可重试: ${e.message}", "warning", isPending(appContext), lastDurationMs = durationMs)
                    updateProgress("同步失败", 0, 0, "耗时 ${formatDurationText(durationMs)}；${e.message ?: "未知错误"}")
                }
            } finally {
                if (syncElapsedJob != null || _syncStatus.value.isSyncing) {
                    stopSyncElapsedTicker(syncDurationSince(startedAtMillis))
                }
                db.close()
            }
        }
    }

    private fun launchTrackedSync(block: suspend () -> Unit): Job {
        val job = syncScope.launch { block() }
        synchronized(backgroundSyncLock) {
            activeSyncJobs.add(job)
        }
        job.invokeOnCompletion {
            synchronized(backgroundSyncLock) {
                activeSyncJobs.remove(job)
            }
        }
        return job
    }

    fun requestManualSync(context: Context) {
        if (isSuspended || SecurityLockManager.state.value.locked) return
        if (!localDataReady) { initLocalData(context); return }
        val appContext = context.applicationContext
        val config = configForSync(appContext) ?: return
        val syncUnavailableMessage = config.syncUnavailableMessage()
        if (syncUnavailableMessage != null) {
            stopSyncElapsedTicker(0L)
            updateStatus(syncUnavailableMessage, if (config.isEnabled) "warning" else "info", isPending(appContext))
            updateProgress("等待配置", 0, 0, syncUnavailableMessage)
            return
        }
        if (isUsingCellular(appContext)) {
            _needsCellularSyncConfirmation.value = true
            return
        }
        launchTrackedSync {
            synchronize(appContext, publishLocalChanges = true, manualRequest = true)
        }
    }

    fun confirmCellularSync(context: Context) {
        _needsCellularSyncConfirmation.value = false
        val appContext = context.applicationContext
        launchTrackedSync {
            synchronize(
                appContext,
                publishLocalChanges = true,
                manualRequest = true,
                cellularConfirmed = true
            )
        }
    }

    fun cancelCellularSyncConfirmation() {
        _needsCellularSyncConfirmation.value = false
    }

    private fun isUsingCellular(context: Context): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    private fun registerNetworkCallback(context: Context) {
        synchronized(backgroundSyncLock) {
            if (networkCallbackRegistered) return
            networkCallbackRegistered = true
        }
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                if (isSuspended || SecurityLockManager.state.value.locked || !_syncConfigured.value) return
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val isWifi = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val isNotMetered = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                val nextState = Triple(hasInternet, isWifi, isNotMetered)
                val changed = synchronized(backgroundSyncLock) {
                    val previous = lastNetworkCapabilitiesState
                    if (previous == nextState) {
                        false
                    } else {
                        lastNetworkCapabilitiesState = nextState
                        true
                    }
                }
                if (!changed || !hasInternet) return
                val config = configForSync(context) ?: return
                if (!config.isReadyForSync) return
                val canAutoSync = isWifi || config.networkPreference == SyncNetworkPreference.WIFI_AND_CELLULAR
                if (canAutoSync) {
                    requestBackgroundSync(context, publishLocalChanges = false)
                }
            }

            override fun onLost(network: Network) {
                synchronized(backgroundSyncLock) {
                    lastNetworkCapabilitiesState = null
                }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            connectivityManager.registerDefaultNetworkCallback(callback)
        } else {
            connectivityManager.registerNetworkCallback(
                android.net.NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback
            )
        }
    }

    private fun configForSync(context: Context): WebDAVConfig? = try {
        loadConfig(context)
    } catch (_: Exception) {
        updateStatus("本地同步配置无法读取，原数据已保留。", "error", true)
        null
    }

    private fun requestBackgroundSync(
        context: Context,
        publishLocalChanges: Boolean,
        debounceMs: Long = 0L
    ) {
        if (isSuspended || !localDataReady || SecurityLockManager.state.value.locked) return
        val appContext = context.applicationContext
        val config = configForSync(appContext) ?: return
        if (!config.isReadyForSync) return
        val shouldLaunch = synchronized(backgroundSyncLock) {
            backgroundSyncPublishLocalChanges = backgroundSyncPublishLocalChanges || publishLocalChanges
            if (backgroundSyncScheduled) {
                false
            } else {
                backgroundSyncScheduled = true
                true
            }
        }
        if (!shouldLaunch) return
        launchTrackedSync {
            try {
                if (debounceMs > 0L) {
                    delay(debounceMs)
                }
                while (true) {
                    val shouldPublishLocalChanges = synchronized(backgroundSyncLock) {
                        val current = backgroundSyncPublishLocalChanges
                        backgroundSyncPublishLocalChanges = false
                        current
                    }
                    synchronize(appContext, publishLocalChanges = shouldPublishLocalChanges)
                    val shouldContinue = synchronized(backgroundSyncLock) {
                        if (backgroundSyncPublishLocalChanges) {
                            true
                        } else {
                            backgroundSyncScheduled = false
                            false
                        }
                    }
                    if (!shouldContinue) break
                }
            } finally {
                synchronized(backgroundSyncLock) {
                    backgroundSyncScheduled = false
                }
            }
        }
    }

    fun cancelCurrentSync(context: Context, onlyIfRunning: Boolean = false) {
        val appContext = context.applicationContext
        val jobsToCancel: List<Job>
        val hadScheduled: Boolean
        synchronized(backgroundSyncLock) {
            hadScheduled = backgroundSyncScheduled || activeSyncJobs.any { it.isActive }
            backgroundSyncPublishLocalChanges = false
            backgroundSyncScheduled = false
            jobsToCancel = activeSyncJobs.toList()
        }
        val wasRunning = _syncStatus.value.isSyncing ||
            syncElapsedJob?.isActive == true ||
            hadScheduled ||
            syncMutex.isLocked
        syncRunEpoch.incrementAndGet()
        cancelRequested = true
        WebDAVClient.cancelAll()
        jobsToCancel.forEach { it.cancel(CancellationException("用户手动终止同步")) }
        if (!onlyIfRunning || wasRunning) {
            val durationMs = stopSyncElapsedTicker()
            updateStatus("同步已终止，本机未同步修改已保留", "warning", isPending(appContext), lastDurationMs = durationMs)
            updateProgress("已终止", 0, 0, "本次已运行 ${formatDurationText(durationMs)}，可重新点击立即同步")
        }
    }

    internal fun resetAllStateUnderLock(context: Context, wipeAction: () -> Unit) {
        val appContext = context.applicationContext
        cancelCurrentSync(appContext, onlyIfRunning = true)
        synchronized(dbWriteLock) {
            wipeAction()
            clearLastWebDAVSnapshotFilename(appContext)
        }
        WebDAVClient.clearCachedDirState()
        WebDAVClient.clearPartialDownloadCache(File(appContext.cacheDir, "sync-download"))
        synchronized(backgroundSyncLock) {
            lastNetworkCapabilitiesState = null
        }
        _needsCellularSyncConfirmation.value = false
        _cardsFlow.value = emptyList()
        _syncHistory.value = emptyList()
        _syncConfigured.value = false
        _syncElapsedMs.value = 0L
        _syncStatus.value = SyncStatus()
        _syncProgress.value = SyncProgress()
    }
}
