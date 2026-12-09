package com.example.creditcard.ui.main

import com.example.creditcard.utils.DataQualityIssueCode
import com.example.creditcard.utils.DataQualitySeverity
import com.example.creditcard.utils.WalletCardRules
import com.example.creditcard.utils.normalizeBankNameForMatch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.example.creditcard.R
import com.example.creditcard.ui.wallet.*
import com.example.creditcard.ui.components.WalletSection
import com.example.creditcard.ui.update.UpdateSettingsPanel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import com.example.creditcard.CardDetail
import com.example.creditcard.CardForm
import com.example.creditcard.CardReminders
import com.example.creditcard.data.CardChangeDetail
import com.example.creditcard.data.SharedCard
import com.example.creditcard.data.SyncHistoryEntry
import com.example.creditcard.theme.*
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.utils.AppIconManager
import com.example.creditcard.utils.AppLanguageManager
import com.example.creditcard.utils.AppStorageManager
import com.example.creditcard.utils.AppStorageSnapshot
import com.example.creditcard.utils.AnnualFeeDetectionKind
import com.example.creditcard.utils.AnnualFeeDetectionResult
import com.example.creditcard.utils.BillingCycleReminderKind
import com.example.creditcard.utils.BillingCycleReminderResult
import com.example.creditcard.utils.CardExpiryStatus
import com.example.creditcard.utils.CardReminderRules
import com.example.creditcard.utils.CardSystemNotifier
import com.example.creditcard.utils.SecurityLockManager
import com.example.creditcard.utils.SyncCoordinator
import com.example.creditcard.utils.SyncTime
import com.example.creditcard.utils.NfcScannerManager
import com.example.creditcard.utils.ThemeManager
import com.example.creditcard.utils.WebDAVClient
import com.example.creditcard.utils.VibrationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ToolsMode {
    HOME,
    STATS,
    VERIFY_PREFETCH,
    VERIFY,
    SYNC_LOG,
    BEST_USAGE,
    DATA_DIAGNOSTICS
}

private const val TOOL_MENU_PREFS = "tool_menu_preferences"
private const val TOOL_MENU_ORDER_KEY = "tool_menu_order"
private const val TOOL_MENU_HIDDEN_KEY = "tool_menu_hidden"
private const val CARD_LIST_PREFS = "card_list_preferences"
private const val CARD_LIST_GROUP_KEY = "card_list_group"
private const val CARD_LIST_SORT_KEY = "card_list_sort"

private enum class CardListGroupOption(val storedValue: String, val labelRes: Int) {
    NONE("none", R.string.group_none),
    BANK("bank", R.string.group_bank),
    BRAND("brand", R.string.group_brand),
    LEVEL("level", R.string.group_level),
    COUNTRY("country", R.string.group_country);

    companion object {
        fun from(value: String?): CardListGroupOption = entries.firstOrNull { it.storedValue == value } ?: NONE
    }
}

private enum class CardListSortOption(val storedValue: String, val labelRes: Int) {
    LIMIT_DESC("limit_desc", R.string.sort_limit_desc),
    LIMIT_ASC("limit_asc", R.string.sort_limit_asc),
    INTEREST_DESC("interest_desc", R.string.sort_interest_desc),
    INTEREST_ASC("interest_asc", R.string.sort_interest_asc),
    MODIFIED_DESC("modified_desc", R.string.sort_modified),
    BANK_ASC("bank_asc", R.string.sort_bank);

    companion object {
        fun from(value: String?): CardListSortOption = entries.firstOrNull { it.storedValue == value } ?: MODIFIED_DESC
    }
}

private data class AndroidBatchUpdate(
    val category: String? = null,
    val status: String? = null,
    val annualFee: Double? = null,
    val nextAnnualFeeTime: Long? = null,
    val valid: String? = null
)

private val defaultToolMenuIds = listOf("stats", "verify", "best_usage", "data_diagnostics", "sync_log")

private data class ToolMenuItem(
    val id: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val accent: Color,
    val badge: String = "",
    val onClick: () -> Unit
)

private data class VerifiedCardRecord(
    val cardNumber: String,
    val valid: String,
    val existedAtScan: Boolean
)

/**
 * Android 原生卡包客户端 ── 体验精塑与共享额度算法修正重塑主屏幕
 * 高内聚集成：零顶栏极简视觉、动态四态云同步微标、财富分析面板、内聚大融合设置
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var calendarDay by remember { mutableStateOf(LocalDate.now()) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { calendarDay = LocalDate.now() }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    
    // 监听全局核心状态
    val cards by SyncCoordinator.cardsFlow.collectAsState()
    val syncStatus by SyncCoordinator.syncStatus.collectAsState()
    val hostView = LocalView.current
    DisposableEffect(hostView, syncStatus.isSyncing) {
        if (syncStatus.isSyncing) {
            hostView.keepScreenOn = true
        }
        onDispose {
            hostView.keepScreenOn = false
        }
    }
    val syncConfigured by SyncCoordinator.syncConfigured.collectAsState()
    val needsCellularSyncConfirmation by SyncCoordinator.needsCellularSyncConfirmation.collectAsState()
    val securityState by SecurityLockManager.state.collectAsState()
    val isDark by ThemeManager.isDarkTheme.collectAsState()

    // 底部 Tab 切换状态 (0: 卡包, 1: 工具, 2: 设置) - 纯图标化极简渲染
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var toolsMode by rememberSaveable { mutableStateOf(ToolsMode.HOME) }
    var settingsMode by rememberSaveable { mutableStateOf(SettingsMode.MAIN) }
    var verifySessionSeed by remember { mutableIntStateOf(0) }

    // 系统返回先处理工具、设置子页面和非首页 Tab，再交给 Activity 默认退出。
    BackHandler(
        enabled = selectedTab != 0 ||
            toolsMode != ToolsMode.HOME ||
            settingsMode != SettingsMode.MAIN
    ) {
        when {
            selectedTab == 1 && toolsMode != ToolsMode.HOME -> toolsMode = ToolsMode.HOME
            selectedTab == 2 && settingsMode != SettingsMode.MAIN -> settingsMode = SettingsMode.MAIN
            selectedTab != 0 -> {
                selectedTab = 0
                toolsMode = ToolsMode.HOME
                settingsMode = SettingsMode.MAIN
            }
            else -> {
                toolsMode = ToolsMode.HOME
                settingsMode = SettingsMode.MAIN
            }
        }
    }
    
    // 卡包搜索与抽屉状态
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showCardManagement by remember { mutableStateOf(false) }
    var showAddCardSheet by remember { mutableStateOf(false) }
    var cardCategoryFilter by rememberSaveable { mutableStateOf("all") }
    val cardListPrefs = remember(context) {
        context.getSharedPreferences(CARD_LIST_PREFS, Context.MODE_PRIVATE)
    }
    var groupOption by remember {
        mutableStateOf(CardListGroupOption.from(cardListPrefs.getString(CARD_LIST_GROUP_KEY, null)))
    }
    var sortOption by remember {
        mutableStateOf(CardListSortOption.from(cardListPrefs.getString(CARD_LIST_SORT_KEY, null)))
    }
    val walletPreferences = rememberWalletPreferences()
    val isCompactView = walletPreferences.state.isList
    val favoriteCardIDs = remember(cards) { cards.filter { it.isFavorite }.map { it.id }.toSet() }
    val favoritesOnly = walletPreferences.state.favoritesOnly
    val showCardChip = walletPreferences.state.showCardChip
    val reminderPrefs = walletPreferences.state.reminders
    var hasCheckedStartupReminder by rememberSaveable { mutableStateOf(false) }
    var showStartupReminderDialog by remember { mutableStateOf(false) }
    var dontShowStartupReminderAgain by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedCardIDs by remember { mutableStateOf(setOf<String>()) }
    var showBatchEditor by remember { mutableStateOf(false) }
    var showBatchDeleteConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(groupOption) {
        cardListPrefs.edit().putString(CARD_LIST_GROUP_KEY, groupOption.storedValue).apply()
    }
    LaunchedEffect(sortOption) {
        cardListPrefs.edit().putString(CARD_LIST_SORT_KEY, sortOption.storedValue).apply()
    }
    LaunchedEffect(cards) {
        selectedCardIDs = selectedCardIDs.intersect(cards.map { it.id }.toSet())
    }

    val searchIndex = remember(cards) { cards.associate { it.id to WalletCardRules.searchText(it) } }
    val searchFilteredCards = remember(cards, searchQuery, searchIndex) {
        cards.filter { WalletCardRules.matches(it, searchQuery, searchIndex.getValue(it.id)) }
    }

    val creditCardCount = remember(searchFilteredCards) { searchFilteredCards.count { it.cardCategory != "debit" } }
    val debitCardCount = remember(searchFilteredCards) { searchFilteredCards.count { it.cardCategory == "debit" } }
    val startupBillingItems = remember(cards, calendarDay, reminderPrefs.bill) {
        if (reminderPrefs.bill) {
            cards.flatMap { card ->
                CardReminderRules.billingCycleReminders(card, today = calendarDay).map { reminder -> card to reminder }
            }.sortedWith(compareBy<Pair<SharedCard, BillingCycleReminderResult>> {
                when (it.second.kind) {
                    BillingCycleReminderKind.REPAYMENT -> 0
                    BillingCycleReminderKind.BILL -> 1
                }
            }.thenBy { it.second.days }.thenBy { it.first.bank })
        } else {
            emptyList()
        }
    }
    val startupAnnualItems = remember(cards, calendarDay, reminderPrefs.annual) {
        if (reminderPrefs.annual) CardReminderRules.annualFeeAlerts(cards) else emptyList()
    }
    val startupExpiryItems = remember(cards, calendarDay, reminderPrefs.expiry) {
        if (reminderPrefs.expiry) {
            cards.mapNotNull { card ->
                val status = CardReminderRules.cardExpiryStatus(card.valid, today = calendarDay) ?: return@mapNotNull null
                if (status == CardExpiryStatus.NORMAL) null else card to status
            }.sortedWith(compareBy<Pair<SharedCard, CardExpiryStatus>> {
                when (it.second) {
                    CardExpiryStatus.EXPIRED -> 0
                    CardExpiryStatus.SOON_EXPIRING -> 1
                    CardExpiryStatus.NORMAL -> 2
                }
            }.thenBy { it.first.bank })
        } else {
            emptyList()
        }
    }
    val annualReminderCount = startupAnnualItems.size
    val billingReminderCount = startupBillingItems.size
    val expiryReminderCount = startupExpiryItems.size

    LaunchedEffect(cards, securityState.locked, calendarDay, reminderPrefs) {
        if (!securityState.locked) {
            CardSystemNotifier.notifyDailySummary(context, cards, preferences = reminderPrefs)
        }
    }
    val reminderTotalCount = billingReminderCount + annualReminderCount + expiryReminderCount
    LaunchedEffect(cards, securityState.locked, reminderTotalCount, reminderPrefs) {
        if (!securityState.locked && cards.isNotEmpty() && !hasCheckedStartupReminder) {
            hasCheckedStartupReminder = true
            if (reminderPrefs.anyEnabled && reminderTotalCount > 0) {
                dontShowStartupReminderAgain = false
                showStartupReminderDialog = true
            }
        }
    }

    // 过滤后的卡片列表
    val categoryCards = remember(searchFilteredCards, cardCategoryFilter) {
        when (cardCategoryFilter) {
            "credit" -> searchFilteredCards.filter { it.cardCategory != "debit" }
            "debit" -> searchFilteredCards.filter { it.cardCategory == "debit" }
            else -> searchFilteredCards
        }
    }
    val favoriteCount = remember(categoryCards, favoriteCardIDs) { categoryCards.count { it.id in favoriteCardIDs } }
    val filteredCards = remember(categoryCards, favoriteCardIDs, favoritesOnly) {
        if (favoritesOnly) categoryCards.filter { it.id in favoriteCardIDs } else categoryCards
    }
    val allVisibleCardsSelected = filteredCards.isNotEmpty() && filteredCards.all { it.id in selectedCardIDs }

    val unsetBankText = stringResource(R.string.bank_unset)
    val unsetLevelText = stringResource(R.string.wallet_group_unset_level)
    val unsetCountryText = stringResource(R.string.wallet_group_unset_country)

    val groupedCards = remember(filteredCards, groupOption, sortOption, calendarDay, unsetBankText, unsetLevelText, unsetCountryText) {
        val key = if (sortOption == CardListSortOption.MODIFIED_DESC) "modifyTime" else sortOption.storedValue.replace('_', '-')
        val sortedCards = WalletCardRules.sorted(filteredCards, key, calendarDay)
        if (groupOption == CardListGroupOption.NONE) {
            listOf("" to sortedCards)
        } else {
            val grouped = sortedCards.groupBy { card ->
                when (groupOption) {
                    CardListGroupOption.BANK -> normalizeBankNameForMatch(card.bank).ifBlank { unsetBankText }
                    CardListGroupOption.BRAND -> getCardBrand(card.cardNumber, card.level)
                    CardListGroupOption.LEVEL -> card.level.ifBlank { unsetLevelText }
                    CardListGroupOption.COUNTRY -> card.country.ifBlank { unsetCountryText }
                    CardListGroupOption.NONE -> ""
                }
            }
            grouped.entries
                .sortedWith(compareByDescending<Map.Entry<String, List<SharedCard>>> { it.value.size }.thenBy { it.key })
                .map { it.key to it.value }
        }
    }

    val walletListState = rememberLazyListState()
    val tabStateHolder = rememberSaveableStateHolder()

    val isSubPage = (selectedTab == 1 && toolsMode != ToolsMode.HOME) ||
                    (selectedTab == 2 && settingsMode != SettingsMode.MAIN)

    if (needsCellularSyncConfirmation) {
        AlertDialog(
            onDismissRequest = SyncCoordinator::cancelCellularSyncConfirmation,
            title = { Text(stringResource(R.string.wallet_cellular_sync_title)) },
            text = { Text(stringResource(R.string.wallet_cellular_sync_body)) },
            confirmButton = {
                TextButton(onClick = { SyncCoordinator.confirmCellularSync(context) }) {
                    Text(stringResource(R.string.wallet_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = SyncCoordinator::cancelCellularSyncConfirmation) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }

    if (showBatchEditor) {
        AndroidBatchEditDialog(
            selectedCount = selectedCardIDs.size,
            onDismiss = { showBatchEditor = false },
            onApply = { update ->
                val changedCards = cards.filter { it.id in selectedCardIDs }.map { card ->
                    val nextCategory = update.category ?: card.cardCategory
                    val isDebit = nextCategory == "debit"
                    card.copy(
                        cardCategory = nextCategory,
                        limit = if (isDebit) 0.0 else card.limit,
                        isSharedLimit = if (isDebit) false else card.isSharedLimit,
                        accountBillDate = if (isDebit) "" else card.accountBillDate,
                        dueDate = if (isDebit) "" else card.dueDate,
                        billingDaySpendingToNextBill = if (isDebit) false else card.billingDaySpendingToNextBill,
                        isQualified = if (isDebit) "" else update.status ?: card.isQualified,
                        annualFee = if (isDebit) 0.0 else update.annualFee ?: card.annualFee,
                        nextAnnualFeeCollectionTime = if (isDebit) null else {
                            when {
                                update.status == "3" -> null
                                update.nextAnnualFeeTime != null -> update.nextAnnualFeeTime
                                update.status == "1" -> CardReminderRules.confirmAnnualFeeQualified(card.copy(cardCategory = nextCategory)).nextAnnualFeeCollectionTime
                                else -> card.nextAnnualFeeCollectionTime
                            }
                        },
                        lastTime = if (isDebit) null else card.lastTime,
                        valid = update.valid ?: card.valid,
                        lastModifyTime = System.currentTimeMillis()
                    )
                }
                SyncCoordinator.commitCardChangesAsync(context, changedCards)
                selectedCardIDs = emptySet()
                selectionMode = false
                showBatchEditor = false
            }
        )
    }

    if (showBatchDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirmation = false },
            title = { Text(stringResource(R.string.wallet_batch_delete_title)) },
            text = { Text(stringResource(R.string.wallet_batch_delete_body, selectedCardIDs.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        SyncCoordinator.commitCardChangesAsync(context, emptyList(), selectedCardIDs)
                        selectedCardIDs = emptySet()
                        selectionMode = false
                        showBatchDeleteConfirmation = false
                    }
                ) { Text(stringResource(R.string.wallet_batch_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirmation = false }) { Text(stringResource(R.string.wallet_cancel)) }
            }
        )
    }

    if (showAddCardSheet) {
        WalletAddCardSheet(
            onDismiss = { showAddCardSheet = false },
            onAddCredit = { onItemClick(CardForm(cardId = null, cardCategory = "credit")) },
            onAddDebit = { onItemClick(CardForm(cardId = null, cardCategory = "debit")) }
        )
    }

    if (showCardManagement) {
        CardManagementSheet(
            groupOption = groupOption,
            sortOption = sortOption,
            selectionMode = selectionMode,
            onGroupOptionChange = { groupOption = it },
            onSortOptionChange = { sortOption = it },
            onToggleSelectionMode = {
                selectionMode = !selectionMode
                if (!selectionMode) selectedCardIDs = emptySet()
                showCardManagement = false
            },
            onDismiss = { showCardManagement = false }
        )
    }

    if (showStartupReminderDialog && !securityState.locked) {
        fun applyDontShowAgainIfChecked() {
            if (dontShowStartupReminderAgain) {
                walletPreferences.setReminderPreferences(
                    reminderPrefs.copy(
                        bill = if (billingReminderCount > 0) false else reminderPrefs.bill,
                        annual = if (annualReminderCount > 0) false else reminderPrefs.annual,
                        expiry = if (expiryReminderCount > 0) false else reminderPrefs.expiry
                    )
                )
            }
        }
        StartupReminderDialog(
            billingItems = startupBillingItems,
            annualItems = startupAnnualItems,
            expiryItems = startupExpiryItems,
            isDark = isDark,
            dontShowAgain = dontShowStartupReminderAgain,
            onDontShowAgainChange = { dontShowStartupReminderAgain = it },
            onCardClick = { cardId ->
                applyDontShowAgainIfChecked()
                showStartupReminderDialog = false
                onItemClick(CardDetail(cardId))
            },
            onDismiss = {
                applyDontShowAgainIfChecked()
                showStartupReminderDialog = false
            },
            onViewReminders = {
                applyDontShowAgainIfChecked()
                showStartupReminderDialog = false
                onItemClick(CardReminders)
            }
        )
    }

    Scaffold(
        bottomBar = {
            if (!isSubPage) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = Color.Transparent
                        )
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                toolsMode = ToolsMode.HOME
                                settingsMode = SettingsMode.MAIN
                            },
                            icon = { Icon(Icons.Outlined.CreditCard, contentDescription = stringResource(R.string.nav_wallet)) },
                            label = { Text(stringResource(R.string.nav_wallet), fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                toolsMode = ToolsMode.HOME
                                settingsMode = SettingsMode.MAIN
                            },
                            icon = { Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.nav_tools)) },
                            label = { Text(stringResource(R.string.nav_tools), fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                toolsMode = ToolsMode.HOME
                                settingsMode = SettingsMode.MAIN
                            },
                            icon = { Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings)) },
                            label = { Text(stringResource(R.string.nav_settings), fontWeight = if (selectedTab == 2) FontWeight.SemiBold else FontWeight.Normal) },
                            colors = navColors
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 0 && !selectionMode && cards.isNotEmpty()) {
                WalletAddFab(onClick = { showAddCardSheet = true })
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding).consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            // 只保留当前页面的组合，切换时仅做短暂透明度过渡；列表位置独立保存。
            val tabAlpha = remember { Animatable(1f) }
            LaunchedEffect(selectedTab) { tabAlpha.snapTo(0f); tabAlpha.animateTo(1f, tween(180)) }
            Box(Modifier.widthIn(max = 760.dp).fillMaxSize().graphicsLayer { alpha = tabAlpha.value }) {
            tabStateHolder.SaveableStateProvider(selectedTab) {
            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        state = walletListState,
                        modifier = Modifier
                            .fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        item(key = "clean_header", contentType = "header") {
                            WalletHomeHeader(
                                total = cards.size,
                                search = searchQuery,
                                onSearchChange = { searchQuery = it },
                                category = cardCategoryFilter,
                                onCategoryChange = { cardCategoryFilter = it },
                                allCount = searchFilteredCards.size,
                                creditCount = creditCardCount,
                                debitCount = debitCardCount,
                                isList = isCompactView,
                                onListModeChange = walletPreferences::setListMode,
                                favoritesOnly = favoritesOnly,
                                favoriteCount = favoriteCount,
                                onFavoritesChange = walletPreferences::setFavoritesOnly,
                                isSyncing = syncStatus.isSyncing,
                                syncType = syncStatus.type,
                                syncReady = syncConfigured,
                                onSync = {
                                    if (syncStatus.isSyncing) { selectedTab = 1; toolsMode = ToolsMode.SYNC_LOG }
                                    else if (!syncConfigured) { selectedTab = 2; settingsMode = SettingsMode.WEBDAV }
                                    else SyncCoordinator.requestManualSync(context)
                                },
                                reminderCount = reminderTotalCount,
                                onOpenReminders = { onItemClick(CardReminders) },
                                onManage = { showCardManagement = true },
                                isDark = isDark
                            )
                        }
                        // 多选批量操作条（仅进入多选模式时展示）
                        item(key = "batch_selection_bar") {
                            AnimatedVisibility(visible = selectionMode) {
                                BatchSelectionBar(
                                    selectedCount = selectedCardIDs.size,
                                    allVisibleSelected = allVisibleCardsSelected,
                                    onToggleSelectAll = {
                                        val visibleIDs = filteredCards.map { it.id }.toSet()
                                        selectedCardIDs = if (allVisibleCardsSelected) selectedCardIDs - visibleIDs else selectedCardIDs + visibleIDs
                                    },
                                    onBatchEdit = { showBatchEditor = true },
                                    onBatchDelete = { showBatchDeleteConfirmation = true },
                                    onExit = {
                                        selectionMode = false
                                        selectedCardIDs = emptySet()
                                    }
                                )
                            }
                        }

                        // 空状态与展示
                        if (filteredCards.isEmpty()) {
                            item(key = "empty_state", contentType = "empty") {
                                WalletEmptyState(
                                    hasCards = cards.isNotEmpty(),
                                    favoritesOnly = favoritesOnly,
                                    onAddClick = { showAddCardSheet = true },
                                    onSetupSync = { selectedTab = 2; settingsMode = SettingsMode.WEBDAV },
                                    onReset = { searchQuery = ""; cardCategoryFilter = "all"; walletPreferences.setFavoritesOnly(false) },
                                    modifier = if (cards.isEmpty()) Modifier.fillParentMaxHeight(0.76f) else Modifier.padding(top = 36.dp)
                                )
                            }
                        } else {
                            groupedCards.forEach { (groupName, groupCards) ->
                                if (groupOption != CardListGroupOption.NONE) {
                                    item(key = "group-$groupName") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = groupName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(
                                                text = stringResource(R.string.cards_count, groupCards.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                itemsIndexed(groupCards, key = { _, card -> card.id }, contentType = { _, _ -> if (isCompactView) "list" else "card" }) { index, card ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(
                                                top = 0.dp,
                                                bottom = if (index == groupCards.lastIndex) 16.dp else if (selectionMode && !isCompactView) 8.dp else 0.dp
                                            )
                                            .zIndex(index.toFloat())
                                    ) {
                                        if (isCompactView) {
                                            WalletListRow(
                                                card = card,
                                                favorite = card.isFavorite,
                                                onFavoriteClick = {
                                                    SyncCoordinator.commitCardChangesAsync(
                                                        context,
                                                        listOf(card.copy(isFavorite = !card.isFavorite, lastModifyTime = System.currentTimeMillis()))
                                                    )
                                                },
                                                first = index == 0,
                                                last = index == groupCards.lastIndex,
                                                selectionMode = selectionMode,
                                                selected = card.id in selectedCardIDs,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedCardIDs = if (card.id in selectedCardIDs) {
                                                            selectedCardIDs - card.id
                                                        } else {
                                                            selectedCardIDs + card.id
                                                        }
                                                    } else {
                                                        onItemClick(CardDetail(card.id))
                                                    }
                                                }
                                            )
                                        } else {
                                            WalletCardFace(
                                                card = card,
                                                favorite = card.isFavorite,
                                                onFavoriteClick = {
                                                    SyncCoordinator.commitCardChangesAsync(
                                                        context,
                                                        listOf(card.copy(isFavorite = !card.isFavorite, lastModifyTime = System.currentTimeMillis()))
                                                    )
                                                },
                                                collapsed = index != groupCards.lastIndex && !selectionMode,
                                                showChip = showCardChip,
                                                selectionMode = selectionMode,
                                                selected = card.id in selectedCardIDs,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedCardIDs = if (card.id in selectedCardIDs) {
                                                            selectedCardIDs - card.id
                                                        } else {
                                                            selectedCardIDs + card.id
                                                        }
                                                    } else {
                                                        onItemClick(CardDetail(card.id))
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =====================================================================
                // 🧰 Tab 1: 工具入口，统计分析与快速验卡
                // =====================================================================
                1 -> {
                    when (toolsMode) {
                        ToolsMode.HOME -> ToolsPanel(
                            cards = cards,
                            isDark = isDark,
                            onOpenStats = { toolsMode = ToolsMode.STATS },
                            onStartVerify = {
                                if (android.nfc.NfcAdapter.getDefaultAdapter(context) == null) {
                                    Toast.makeText(context, resources.getString(R.string.verify_nfc_unsupported_toast), Toast.LENGTH_LONG).show()
                                } else {
                                    verifySessionSeed += 1
                                    toolsMode = ToolsMode.VERIFY_PREFETCH
                                }
                            },
                            onOpenSyncHistory = { toolsMode = ToolsMode.SYNC_LOG },
                            onOpenBestUsage = { toolsMode = ToolsMode.BEST_USAGE },
                            onOpenDataDiagnostics = { toolsMode = ToolsMode.DATA_DIAGNOSTICS }
                        )
                        ToolsMode.STATS -> ToolsStatsPanel(
                            cards = cards,
                            isDark = isDark,
                            onBack = { toolsMode = ToolsMode.HOME }
                        )
                        ToolsMode.VERIFY_PREFETCH -> VerifyCloudPrefetchPanel(
                            seed = verifySessionSeed,
                            isDark = isDark,
                            onReady = { toolsMode = ToolsMode.VERIFY },
                            onCancel = { toolsMode = ToolsMode.HOME }
                        )
                        ToolsMode.VERIFY -> QuickVerifyPanel(
                            cards = cards,
                            isDark = isDark,
                            onAddCard = { number, valid ->
                                com.example.creditcard.CardFormPrefillStore.stage(number, valid)
                                onItemClick(CardForm(cardId = null, hasPrefill = true))
                            },
                            onFinish = { toolsMode = ToolsMode.HOME }
                        )
                        ToolsMode.SYNC_LOG -> ToolsSyncHistoryPanel(
                            isDark = isDark,
                            onBack = { toolsMode = ToolsMode.HOME }
                        )
                        ToolsMode.BEST_USAGE -> BestUsagePanel(
                            cards = cards,
                            isDark = isDark,
                            onConfigureCard = { cardId ->
                                onItemClick(CardForm(cardId = cardId))
                            },
                            onBack = { toolsMode = ToolsMode.HOME }
                        )
                        ToolsMode.DATA_DIAGNOSTICS -> DataDiagnosticsPanel(
                            cards = cards,
                            isDark = isDark,
                            onBack = { toolsMode = ToolsMode.HOME }
                        )
                    }
                }

                // =====================================================================
                // ⚙️ Tab 2: 云配置盾牌卡片、配置折叠、样式高级大融合控制台
                // =====================================================================
                2 -> {
                    SettingsPanel(
                        isDark = isDark,
                        settingsMode = settingsMode,
                        onSettingsModeChange = { settingsMode = it }
                    )
                }
            }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardManagementSheet(
    groupOption: CardListGroupOption,
    sortOption: CardListSortOption,
    selectionMode: Boolean,
    onGroupOptionChange: (CardListGroupOption) -> Unit,
    onSortOptionChange: (CardListSortOption) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.wallet_manage_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.wallet_manage_group_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardListGroupOption.entries.forEach { option ->
                        val active = groupOption == option
                        Surface(
                            onClick = { onGroupOptionChange(option) },
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.wallet_manage_sort_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardListSortOption.entries.forEach { option ->
                        val active = sortOption == option
                        Surface(
                            onClick = { onSortOptionChange(option) },
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onToggleSelectionMode,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Icon(
                    imageVector = if (selectionMode) Icons.Filled.Close else Icons.Filled.Checklist,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (selectionMode) R.string.wallet_manage_batch_exit else R.string.wallet_manage_batch_enter
                    ),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BatchSelectionBar(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onBatchEdit: () -> Unit,
    onBatchDelete: () -> Unit,
    onExit: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.wallet_batch_selected, selectedCount), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onToggleSelectAll) {
                Text(stringResource(if (allVisibleSelected) R.string.wallet_batch_unselect_all else R.string.wallet_batch_select_all))
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onBatchEdit, enabled = selectedCount > 0) { Text(stringResource(R.string.wallet_batch_edit)) }
            TextButton(onClick = onBatchDelete, enabled = selectedCount > 0) {
                Text(stringResource(R.string.wallet_batch_delete), color = MaterialTheme.colorScheme.error)
            }
            IconButton(onClick = onExit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.wallet_manage_batch_exit), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun ReminderDetailsPanel(
    cards: List<SharedCard>,
    isDark: Boolean,
    onBack: () -> Unit,
    onCardClick: (String) -> Unit,
    onConfirmAnnualFeeQualified: (SharedCard) -> Unit
) {
    val billingItems = remember(cards) { CardReminderRules.billingCycleAlerts(cards) }
    val annualItems = remember(cards) { CardReminderRules.annualFeeAlerts(cards) }
    val expiryItems = remember(cards) { CardReminderRules.cardExpiryAlerts(cards) }
    val totalCount = billingItems.size + annualItems.size + expiryItems.size
    var activeFilter by remember { mutableStateOf("all") }
    val highColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    val highBg = if (isDark) Color(0xFF3B191E) else Color(0xFFFEF2F2)
    val warnColor = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
    val warnBg = if (isDark) Color(0xFF3B2A12) else Color(0xFFFFF7ED)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // 顶部返回按钮 + 居中标题
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppBackButton(onClick = onBack, contentDescription = stringResource(R.string.back))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.wallet_reminders_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.wallet_reminders_total, totalCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(48.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 三分类居中统计卡片（点击可筛选）
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderCountCard(
                        title = stringResource(R.string.wallet_reminders_billing_short),
                        count = billingItems.size,
                        color = highColor,
                        selected = activeFilter == "billing",
                        modifier = Modifier.weight(1f),
                        onClick = { activeFilter = if (activeFilter == "billing") "all" else "billing" }
                    )
                    ReminderCountCard(
                        title = stringResource(R.string.wallet_reminders_annual_short),
                        count = annualItems.size,
                        color = warnColor,
                        selected = activeFilter == "annual",
                        modifier = Modifier.weight(1f),
                        onClick = { activeFilter = if (activeFilter == "annual") "all" else "annual" }
                    )
                    ReminderCountCard(
                        title = stringResource(R.string.wallet_reminders_expiry_short),
                        count = expiryItems.size,
                        color = MaterialTheme.colorScheme.onSurface,
                        selected = activeFilter == "expiry",
                        modifier = Modifier.weight(1f),
                        onClick = { activeFilter = if (activeFilter == "expiry") "all" else "expiry" }
                    )
                }
            }

            if ((activeFilter == "all" || activeFilter == "billing") && billingItems.isNotEmpty()) {
                item {
                    ReminderGroupCard(title = stringResource(R.string.wallet_reminders_billing_group), count = billingItems.size) {
                        billingItems.forEachIndexed { idx, (card, reminder) ->
                            val isRepay = reminder.kind == BillingCycleReminderKind.REPAYMENT
                            val localizedTitle = when {
                                isRepay && reminder.days == 0 -> stringResource(R.string.wallet_reminders_repay_today)
                                isRepay && reminder.days == 1 -> stringResource(R.string.wallet_reminders_repay_tomorrow)
                                isRepay -> stringResource(R.string.wallet_reminders_repay_in_days, reminder.days)
                                reminder.days == 0 -> stringResource(R.string.wallet_reminders_bill_today)
                                reminder.days == 1 -> stringResource(R.string.wallet_reminders_bill_tomorrow)
                                else -> stringResource(R.string.wallet_reminders_bill_in_days, reminder.days)
                            }
                            ReminderCardItemRow(
                                card = card,
                                subtitle = "${card.alias.ifBlank { stringResource(R.string.credit_cards) }} · ${reminder.date}",
                                badgeText = localizedTitle,
                                badgeColor = if (isRepay) highColor else warnColor,
                                badgeBg = if (isRepay) highBg else warnBg,
                                showDivider = idx < billingItems.lastIndex,
                                onClick = { onCardClick(card.id) }
                            )
                        }
                    }
                }
            }

            if ((activeFilter == "all" || activeFilter == "annual") && annualItems.isNotEmpty()) {
                item {
                    ReminderGroupCard(title = stringResource(R.string.wallet_reminders_annual_group), count = annualItems.size) {
                        annualItems.forEachIndexed { idx, (card, result) ->
                            val (fg, bg) = when (result.kind) {
                                AnnualFeeDetectionKind.OVERDUE -> highColor to highBg
                                AnnualFeeDetectionKind.UNQUALIFIED -> warnColor to warnBg
                                AnnualFeeDetectionKind.WARNING -> MaterialTheme.colorScheme.onSurface to MaterialTheme.colorScheme.surfaceVariant
                            }
                            val badge = when (result.kind) {
                                AnnualFeeDetectionKind.OVERDUE -> stringResource(R.string.wallet_reminders_fee_overdue, result.days)
                                AnnualFeeDetectionKind.UNQUALIFIED -> stringResource(R.string.wallet_reminders_fee_left, result.days)
                                AnnualFeeDetectionKind.WARNING -> stringResource(R.string.wallet_reminders_fee_confirm, result.days)
                            }
                            Column {
                                ReminderCardItemRow(
                                    card = card,
                                    subtitle = "${card.alias.ifBlank { stringResource(R.string.credit_cards) }} · ${card.type} ${card.annualFee}",
                                    badgeText = badge,
                                    badgeColor = fg,
                                    badgeBg = bg,
                                    showDivider = false,
                                    onClick = { onCardClick(card.id) }
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onCardClick(card.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp),
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(stringResource(R.string.wallet_reminders_view_card), style = MaterialTheme.typography.labelMedium)
                                    }
                                    Button(
                                        onClick = { onConfirmAnnualFeeQualified(card) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp),
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.wallet_reminders_confirm_fee), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (idx < annualItems.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if ((activeFilter == "all" || activeFilter == "expiry") && expiryItems.isNotEmpty()) {
                item {
                    ReminderGroupCard(title = stringResource(R.string.wallet_reminders_expiry_group), count = expiryItems.size) {
                        expiryItems.forEachIndexed { idx, (card, status) ->
                            val expired = status == CardExpiryStatus.EXPIRED
                            val fallbackLabel = stringResource(if (card.cardCategory == "debit") R.string.debit_cards else R.string.credit_cards)
                            ReminderCardItemRow(
                                card = card,
                                subtitle = "${card.alias.ifBlank { fallbackLabel }} · ${card.valid.ifBlank { "--/--" }}",
                                badgeText = stringResource(if (expired) R.string.wallet_reminders_expired else R.string.wallet_reminders_expiring_soon),
                                badgeColor = if (expired) highColor else warnColor,
                                badgeBg = if (expired) highBg else warnBg,
                                showDivider = idx < expiryItems.lastIndex,
                                onClick = { onCardClick(card.id) }
                            )
                        }
                    }
                }
            }

            if (totalCount == 0) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (isDark) NeonGreen else ForestGreen,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(stringResource(R.string.wallet_reminders_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = stringResource(R.string.wallet_reminders_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderCountCard(
    title: String,
    count: Int,
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = count.toString(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else color,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StartupReminderDialog(
    billingItems: List<Pair<SharedCard, BillingCycleReminderResult>>,
    annualItems: List<Pair<SharedCard, AnnualFeeDetectionResult>>,
    expiryItems: List<Pair<SharedCard, CardExpiryStatus>>,
    isDark: Boolean,
    dontShowAgain: Boolean,
    onDontShowAgainChange: (Boolean) -> Unit,
    onCardClick: (String) -> Unit,
    onDismiss: () -> Unit,
    onViewReminders: () -> Unit
) {
    val totalCount = billingItems.size + annualItems.size + expiryItems.size
    val highColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    val highBg = if (isDark) Color(0xFF3B191E) else Color(0xFFFEF2F2)
    val warnColor = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
    val warnBg = if (isDark) Color(0xFF3B2A12) else Color(0xFFFFF7ED)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_startup_reminder_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.wallet_startup_reminder_dialog_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_reminders_items_count, totalCount),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (billingItems.isNotEmpty()) {
                        StartupReminderSection(
                            title = stringResource(R.string.wallet_reminders_billing_short),
                            count = billingItems.size
                        ) {
                            billingItems.forEachIndexed { idx, (card, reminder) ->
                                val isRepay = reminder.kind == BillingCycleReminderKind.REPAYMENT
                                val badge = when {
                                    isRepay && reminder.days == 0 -> stringResource(R.string.wallet_reminders_repay_today)
                                    isRepay && reminder.days == 1 -> stringResource(R.string.wallet_reminders_repay_tomorrow)
                                    isRepay -> stringResource(R.string.wallet_reminders_repay_in_days, reminder.days)
                                    reminder.days == 0 -> stringResource(R.string.wallet_reminders_bill_today)
                                    reminder.days == 1 -> stringResource(R.string.wallet_reminders_bill_tomorrow)
                                    else -> stringResource(R.string.wallet_reminders_bill_in_days, reminder.days)
                                }
                                ReminderCardItemRow(
                                    card = card,
                                    subtitle = "${card.alias.ifBlank { stringResource(R.string.credit_cards) }} · ${reminder.date}",
                                    badgeText = badge,
                                    badgeColor = if (isRepay) highColor else warnColor,
                                    badgeBg = if (isRepay) highBg else warnBg,
                                    showDivider = idx < billingItems.lastIndex,
                                    onClick = { onCardClick(card.id) }
                                )
                            }
                        }
                    }

                    if (annualItems.isNotEmpty()) {
                        StartupReminderSection(
                            title = stringResource(R.string.wallet_reminders_annual_short),
                            count = annualItems.size
                        ) {
                            annualItems.forEachIndexed { idx, (card, result) ->
                                val (fg, bg) = when (result.kind) {
                                    AnnualFeeDetectionKind.OVERDUE -> highColor to highBg
                                    AnnualFeeDetectionKind.UNQUALIFIED -> warnColor to warnBg
                                    AnnualFeeDetectionKind.WARNING -> MaterialTheme.colorScheme.onSurface to MaterialTheme.colorScheme.surfaceVariant
                                }
                                val badge = when (result.kind) {
                                    AnnualFeeDetectionKind.OVERDUE -> stringResource(R.string.wallet_reminders_fee_overdue, result.days)
                                    AnnualFeeDetectionKind.UNQUALIFIED -> stringResource(R.string.wallet_reminders_fee_left, result.days)
                                    AnnualFeeDetectionKind.WARNING -> stringResource(R.string.wallet_reminders_fee_confirm, result.days)
                                }
                                ReminderCardItemRow(
                                    card = card,
                                    subtitle = "${card.alias.ifBlank { stringResource(R.string.credit_cards) }} · ${card.type} ${card.annualFee}",
                                    badgeText = badge,
                                    badgeColor = fg,
                                    badgeBg = bg,
                                    showDivider = idx < annualItems.lastIndex,
                                    onClick = { onCardClick(card.id) }
                                )
                            }
                        }
                    }

                    if (expiryItems.isNotEmpty()) {
                        StartupReminderSection(
                            title = stringResource(R.string.wallet_reminders_expiry_short),
                            count = expiryItems.size
                        ) {
                            expiryItems.forEachIndexed { idx, (card, status) ->
                                val expired = status == CardExpiryStatus.EXPIRED
                                val fallbackLabel = stringResource(if (card.cardCategory == "debit") R.string.debit_cards else R.string.credit_cards)
                                ReminderCardItemRow(
                                    card = card,
                                    subtitle = "${card.alias.ifBlank { fallbackLabel }} · ${card.valid.ifBlank { "--/--" }}",
                                    badgeText = stringResource(if (expired) R.string.wallet_reminders_expired else R.string.wallet_reminders_expiring_soon),
                                    badgeColor = if (expired) highColor else warnColor,
                                    badgeBg = if (expired) highBg else warnBg,
                                    showDivider = idx < expiryItems.lastIndex,
                                    onClick = { onCardClick(card.id) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDontShowAgainChange(!dontShowAgain) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (dontShowAgain) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (dontShowAgain) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.wallet_startup_reminder_dont_show_again),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_startup_reminder_later),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = onViewReminders,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_startup_reminder_view),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupReminderSection(
    title: String,
    count: Int,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.wallet_reminders_items_count, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun ReminderGroupCard(
    title: String,
    count: Int,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.wallet_reminders_items_count, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun ReminderCardItemRow(
    card: SharedCard,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    badgeBg: Color,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val issuer = remember(card.bank, card.country) { WalletLogoCatalog.match(card.bank, card.country) }
    val bankName = card.bank.ifBlank { stringResource(R.string.bank_unset) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                WalletBankLogo(issuer, bankName, onCard = false, width = 30.dp, height = 24.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = bankName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(shape = CircleShape, color = badgeBg) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = stringResource(R.string.wallet_reminders_view_card),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp, end = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun AndroidBatchEditDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onApply: (AndroidBatchUpdate) -> Unit
) {
    val resources = LocalResources.current
    var updateCategory by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("credit") }
    var updateStatus by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("1") }
    var updateAnnualFee by remember { mutableStateOf(false) }
    var annualFeeText by remember { mutableStateOf("") }
    var updateAnnualDate by remember { mutableStateOf(false) }
    var annualDateText by remember { mutableStateOf("") }
    var updateValid by remember { mutableStateOf(false) }
    var validText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.batch_edit_title, selectedCount)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(updateCategory, onCheckedChange = { updateCategory = it })
                    Text(stringResource(R.string.batch_edit_update_category))
                }
                if (updateCategory) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            "credit" to stringResource(R.string.common_credit_card),
                            "debit" to stringResource(R.string.common_debit_card)
                        ).forEachIndexed { index, item ->
                            SegmentedButton(
                                selected = category == item.first,
                                onClick = { category = item.first },
                                shape = SegmentedButtonDefaults.itemShape(index, 2)
                            ) { Text(item.second) }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(updateStatus, onCheckedChange = { updateStatus = it })
                    Text(stringResource(R.string.batch_edit_update_fee_status))
                }
                if (updateStatus) {
                    listOf(
                        "1" to stringResource(R.string.wallet_detail_fee_qualified),
                        "2" to stringResource(R.string.wallet_detail_fee_unqualified),
                        "3" to stringResource(R.string.wallet_detail_fee_waived)
                    ).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { status = item.first },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = status == item.first, onClick = { status = item.first })
                            Text(item.second)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(updateAnnualFee, onCheckedChange = { updateAnnualFee = it })
                    Text(stringResource(R.string.batch_edit_update_fee_amount))
                }
                if (updateAnnualFee) {
                    OutlinedTextField(
                        value = annualFeeText,
                        onValueChange = { annualFeeText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(stringResource(R.string.batch_edit_fee_amount_label)) },
                        singleLine = true
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = updateAnnualDate,
                        onCheckedChange = { updateAnnualDate = it },
                        enabled = !(updateStatus && status == "3")
                    )
                    Text(stringResource(R.string.batch_edit_update_fee_date))
                }
                if (updateAnnualDate && !(updateStatus && status == "3")) {
                    OutlinedTextField(
                        value = annualDateText,
                        onValueChange = { annualDateText = it },
                        label = { Text("YYYY-MM-DD") },
                        singleLine = true
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(updateValid, onCheckedChange = { updateValid = it })
                    Text(stringResource(R.string.batch_edit_update_valid))
                }
                if (updateValid) {
                    OutlinedTextField(
                        value = validText,
                        onValueChange = { validText = it },
                        label = { Text("MM/YY") },
                        singleLine = true
                    )
                }

                if (errorText.isNotBlank()) {
                    Text(errorText, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = updateCategory || updateStatus || updateAnnualFee || updateAnnualDate || updateValid,
                onClick = {
                    val annualFee = if (updateAnnualFee) annualFeeText.toDoubleOrNull() else null
                    if (updateAnnualFee && annualFee == null) {
                        errorText = resources.getString(R.string.batch_edit_err_fee)
                        return@TextButton
                    }
                    val annualTime = if (updateAnnualDate && !(updateStatus && status == "3")) {
                        runCatching {
                            LocalDate.parse(annualDateText).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        }.getOrNull()
                    } else null
                    if (updateAnnualDate && !(updateStatus && status == "3") && annualTime == null) {
                        errorText = resources.getString(R.string.batch_edit_err_fee_date)
                        return@TextButton
                    }
                    val normalizedValid = validText.trim()
                    if (updateValid && !Regex("^(0[1-9]|1[0-2])/\\d{2}$").matches(normalizedValid)) {
                        errorText = resources.getString(R.string.batch_edit_err_valid)
                        return@TextButton
                    }
                    onApply(
                        AndroidBatchUpdate(
                            category = if (updateCategory) category else null,
                            status = if (updateStatus) status else null,
                            annualFee = annualFee,
                            nextAnnualFeeTime = annualTime,
                            valid = if (updateValid) normalizedValid else null
                        )
                    )
                }
            ) { Text(stringResource(R.string.batch_edit_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.wallet_cancel)) }
        }
    )
}

// =============================================================================
// 🧰 Tab 1 子组件: 工具主页、统计入口与快速验卡
// =============================================================================

@Composable
fun ToolsPanel(
    cards: List<SharedCard>,
    isDark: Boolean,
    onOpenStats: () -> Unit,
    onStartVerify: () -> Unit,
    onOpenSyncHistory: () -> Unit,
    onOpenBestUsage: () -> Unit,
    onOpenDataDiagnostics: () -> Unit
) {
    val context = LocalContext.current
    var toolOrder by remember { mutableStateOf(loadToolMenuOrder(context)) }
    var hiddenToolIds by remember { mutableStateOf(loadHiddenToolIds(context)) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var draggingToolId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val reorderThresholdPx = with(density) { 82.dp.toPx() }
    val syncStatus by SyncCoordinator.syncStatus.collectAsState()
    val bestFreeDays = remember(cards) {
        cards.filter { it.cardCategory != "debit" }
            .maxOfOrNull { calculateInterestFreeDays(it) }
            ?.takeIf { it > 0 }
    }
    val diagIssueCount = remember(cards) {
        CardReminderRules.analyzeDataQuality(cards).size
    }
    val statsBadge = if (cards.isNotEmpty()) stringResource(R.string.cards_count, cards.size) else stringResource(R.string.wallet_tools_badge_overview)
    val usageBadge = bestFreeDays?.let { stringResource(R.string.wallet_tools_badge_days, it) } ?: ""
    val diagBadge = if (diagIssueCount == 0) stringResource(R.string.wallet_tools_badge_ok) else stringResource(R.string.wallet_tools_badge_issues, diagIssueCount)
    val syncBadge = when {
        syncStatus.isSyncing -> stringResource(R.string.wallet_settings_sync_badge_busy)
        syncStatus.type == "error" -> stringResource(R.string.wallet_settings_sync_badge_error)
        else -> stringResource(R.string.wallet_tools_badge_latest)
    }

    val allTools = listOf(
        ToolMenuItem(
            id = "stats",
            icon = Icons.Outlined.BarChart,
            title = stringResource(R.string.tool_stats),
            subtitle = stringResource(R.string.tool_stats_desc),
            accent = if (isDark) NeonCyan else GoldPrimary,
            badge = statsBadge,
            onClick = onOpenStats
        ),
        ToolMenuItem(
            id = "verify",
            icon = Icons.Outlined.Nfc,
            title = stringResource(R.string.tool_verify),
            subtitle = stringResource(R.string.tool_verify_desc),
            accent = if (isDark) NeonGreen else ForestGreen,
            badge = "NFC",
            onClick = onStartVerify
        ),
        ToolMenuItem(
            id = "best_usage",
            icon = Icons.Outlined.AutoAwesome,
            title = stringResource(R.string.tool_usage),
            subtitle = stringResource(R.string.tool_usage_desc),
            accent = if (isDark) NeonPurple else NavySecondary,
            badge = usageBadge,
            onClick = onOpenBestUsage
        ),
        ToolMenuItem(
            id = "sync_log",
            icon = Icons.Outlined.History,
            title = stringResource(R.string.tool_sync),
            subtitle = stringResource(R.string.tool_sync_desc),
            accent = if (isDark) NeonCyan else GoldPrimary,
            badge = syncBadge,
            onClick = onOpenSyncHistory
        ),
        ToolMenuItem(
            id = "data_diagnostics",
            icon = Icons.Outlined.VerifiedUser,
            title = stringResource(R.string.tool_diagnostics),
            subtitle = stringResource(R.string.tool_diagnostics_desc),
            accent = if (isDark) Color(0xFFFF9100) else WarmOrange,
            badge = diagBadge,
            onClick = onOpenDataDiagnostics
        )
    )
    val toolMap = allTools.associateBy { it.id }
    val orderedTools = toolOrder.mapNotNull { toolMap[it] }
    val visibleTools = orderedTools.filterNot { it.id in hiddenToolIds }

    fun updateToolMenu(nextOrder: List<String> = toolOrder, nextHidden: Set<String> = hiddenToolIds) {
        toolOrder = nextOrder
        hiddenToolIds = nextHidden
        saveToolMenuConfig(context, nextOrder, nextHidden)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nav_tools),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )

            Surface(
                onClick = { showCustomizeDialog = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = stringResource(R.string.customize),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        if (visibleTools.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = stringResource(R.string.wallet_tools_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(20.dp)
                )
            }
        } else {
            val latestToolOrder by rememberUpdatedState(toolOrder)
            val latestHiddenToolIds by rememberUpdatedState(hiddenToolIds)
            // 严格对齐设计图：统一大圆角白卡片容器 + 内部细腻分隔线（保留长按拖拽排序）
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    visibleTools.forEachIndexed { index, tool ->
                        key(tool.id) {
                            val isDragging = draggingToolId == tool.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) draggingOffsetPx else 0f
                                        shadowElevation = if (isDragging) 10.dp.toPx() else 0f
                                    }
                                    .background(MaterialTheme.colorScheme.surface)
                                    .pointerInput(tool.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggingToolId = tool.id
                                                draggingOffsetPx = 0f
                                            },
                                            onDragCancel = {
                                                draggingToolId = null
                                                draggingOffsetPx = 0f
                                            },
                                            onDragEnd = {
                                                draggingToolId = null
                                                draggingOffsetPx = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                if (draggingToolId != tool.id) return@detectDragGesturesAfterLongPress

                                                draggingOffsetPx += dragAmount.y
                                                val currentOrder = latestToolOrder
                                                val currentHidden = latestHiddenToolIds
                                                val currentVisibleIds = normalizeToolMenuOrder(currentOrder).filterNot { it in currentHidden }
                                                val currentIndex = currentVisibleIds.indexOf(tool.id)
                                                if (currentIndex == -1) return@detectDragGesturesAfterLongPress

                                                if (draggingOffsetPx > reorderThresholdPx && currentIndex < currentVisibleIds.lastIndex) {
                                                    val nextVisibleOrder = moveListItem(currentVisibleIds, currentIndex, currentIndex + 1)
                                                    val nextOrder = mergeVisibleToolOrder(currentOrder, currentHidden, nextVisibleOrder)
                                                    updateToolMenu(nextOrder = nextOrder)
                                                    draggingOffsetPx -= reorderThresholdPx
                                                } else if (draggingOffsetPx < -reorderThresholdPx && currentIndex > 0) {
                                                    val nextVisibleOrder = moveListItem(currentVisibleIds, currentIndex, currentIndex - 1)
                                                    val nextOrder = mergeVisibleToolOrder(currentOrder, currentHidden, nextVisibleOrder)
                                                    updateToolMenu(nextOrder = nextOrder)
                                                    draggingOffsetPx += reorderThresholdPx
                                                }
                                            }
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = tool.onClick)
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = tool.title,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = tool.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = tool.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (tool.badge.isNotBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = tool.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (index < visibleTools.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showCustomizeDialog) {
        ToolMenuCustomizeDialog(
            items = orderedTools,
            order = toolOrder,
            hiddenIds = hiddenToolIds,
            onMove = { fromIndex, toIndex ->
                updateToolMenu(nextOrder = moveToolMenuItem(toolOrder, fromIndex, toIndex))
            },
            onVisibilityChange = { id, visible ->
                val nextHidden = if (visible) hiddenToolIds - id else hiddenToolIds + id
                updateToolMenu(nextHidden = nextHidden)
            },
            onReset = {
                updateToolMenu(defaultToolMenuIds, emptySet())
            },
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolMenuCustomizeDialog(
    items: List<ToolMenuItem>,
    order: List<String>,
    hiddenIds: Set<String>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onVisibilityChange: (id: String, visible: Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tools_customize_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onReset) {
                    Text(
                        text = stringResource(R.string.tools_customize_reset),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.wallet_done),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    items.forEachIndexed { index, item ->
                        val visible = item.id !in hiddenIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = { onMove(index, index - 1) },
                                enabled = index > 0,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.tools_customize_move_up),
                                        tint = if (index > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = { onMove(index, index + 1) },
                                enabled = index < order.lastIndex,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.tools_customize_move_down),
                                        tint = if (index < order.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Switch(
                                checked = visible,
                                onCheckedChange = { checked -> onVisibilityChange(item.id, checked) }
                            )
                        }
                        if (index < items.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp, end = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun loadToolMenuOrder(context: Context): List<String> {
    val saved = context.getSharedPreferences(TOOL_MENU_PREFS, Context.MODE_PRIVATE)
        .getString(TOOL_MENU_ORDER_KEY, null)
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    return normalizeToolMenuOrder(saved)
}

private fun loadHiddenToolIds(context: Context): Set<String> {
    val saved = context.getSharedPreferences(TOOL_MENU_PREFS, Context.MODE_PRIVATE)
        .getString(TOOL_MENU_HIDDEN_KEY, null)
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it in defaultToolMenuIds }
        .orEmpty()
    return saved.toSet()
}

private fun saveToolMenuConfig(context: Context, order: List<String>, hiddenIds: Set<String>) {
    context.getSharedPreferences(TOOL_MENU_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(TOOL_MENU_ORDER_KEY, normalizeToolMenuOrder(order).joinToString(","))
        .putString(TOOL_MENU_HIDDEN_KEY, hiddenIds.filter { it in defaultToolMenuIds }.joinToString(","))
        .apply()
}

private fun normalizeToolMenuOrder(order: List<String>): List<String> {
    val validSaved = order.filter { it in defaultToolMenuIds }.distinct()
    val missing = defaultToolMenuIds.filterNot { it in validSaved }
    return validSaved + missing
}

private fun mergeVisibleToolOrder(order: List<String>, hiddenIds: Set<String>, visibleOrder: List<String>): List<String> {
    val visibleQueue = visibleOrder.toMutableList()
    return normalizeToolMenuOrder(order).map { id ->
        if (id in hiddenIds) {
            id
        } else {
            if (visibleQueue.isNotEmpty()) visibleQueue.removeAt(0) else id
        }
    }
}

private fun moveToolMenuItem(order: List<String>, fromIndex: Int, toIndex: Int): List<String> {
    return moveListItem(normalizeToolMenuOrder(order), fromIndex, toIndex)
}

private fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in items.indices || toIndex !in items.indices) return items
    val next = items.toMutableList()
    val item = next.removeAt(fromIndex)
    next.add(toIndex, item)
    return next
}

@Composable
fun SmallMetric(label: String, value: String, unit: String, isDark: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDark) DarkBg else LightBg)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (isDark) NeonCyan else GoldPrimary)
        Text("$label$unit", fontSize = 11.sp, color = if (isDark) TextGray else TextMuted)
    }
}

@Composable
fun ToolsStatsPanel(cards: List<SharedCard>, isDark: Boolean, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = if (isDark) NeonCyan else GoldPrimary
            AppBackButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.common_back_to_tools),
                tint = accent,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = accent.copy(alpha = 0.34f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(stringResource(R.string.tool_stats), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        AnalyticsPanel(cards = cards, isDark = isDark)
    }
}

@Composable
fun DataDiagnosticsPanel(
    cards: List<SharedCard>,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val issues = remember(cards) { CardReminderRules.analyzeDataQuality(cards) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = if (isDark) Color(0xFFFF9100) else WarmOrange
            AppBackButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.common_back_to_tools),
                tint = accent,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = accent.copy(alpha = 0.34f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.diag_title), fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(
                    text = if (issues.isEmpty()) stringResource(R.string.diag_subtitle_ok) else stringResource(R.string.diag_subtitle_count, issues.size),
                    fontSize = 12.sp,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (issues.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, (if (isDark) NeonGreen else ForestGreen).copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.diag_empty_body),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = if (isDark) TextGray else TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            issues.forEach { issue ->
                val color = when (issue.severityLevel) {
                    DataQualitySeverity.CRITICAL -> NeonRed
                    DataQualitySeverity.WARNING -> Color(0xFFFF9100)
                    DataQualitySeverity.INFO -> if (isDark) NeonCyan else GoldPrimary
                }
                val severityLabel = when (issue.severityLevel) {
                    DataQualitySeverity.CRITICAL -> stringResource(R.string.diag_sev_critical)
                    DataQualitySeverity.WARNING -> stringResource(R.string.diag_sev_warning)
                    DataQualitySeverity.INFO -> stringResource(R.string.diag_sev_info)
                }
                val issueTitle = when (issue.code) {
                    DataQualityIssueCode.MISSING_NUMBER -> stringResource(R.string.diag_issue_missing_number_title)
                    DataQualityIssueCode.MISSING_BANK -> stringResource(R.string.diag_issue_missing_bank_title)
                    DataQualityIssueCode.INVALID_EXPIRY -> stringResource(R.string.diag_issue_invalid_expiry_title)
                    DataQualityIssueCode.MISSING_BILLING -> stringResource(R.string.diag_issue_missing_billing_title)
                    DataQualityIssueCode.INVALID_BILL_DAY -> stringResource(R.string.diag_issue_invalid_bill_day_title)
                    DataQualityIssueCode.INVALID_DUE_DAY -> stringResource(R.string.diag_issue_invalid_due_day_title)
                    DataQualityIssueCode.MISSING_FEE_DATE -> stringResource(R.string.diag_issue_missing_fee_date_title)
                    DataQualityIssueCode.DEBIT_HAS_CREDIT_FIELDS -> stringResource(R.string.diag_issue_debit_credit_fields_title)
                    DataQualityIssueCode.DUPLICATE_NUMBER -> stringResource(R.string.diag_issue_duplicate_number_title)
                    DataQualityIssueCode.SHARED_LIMIT_MISMATCH -> stringResource(R.string.diag_issue_shared_limit_mismatch_title)
                    null -> issue.title
                }
                val issueDetail = when (issue.code) {
                    DataQualityIssueCode.MISSING_NUMBER -> stringResource(R.string.diag_issue_missing_number_detail)
                    DataQualityIssueCode.MISSING_BANK -> stringResource(R.string.diag_issue_missing_bank_detail)
                    DataQualityIssueCode.INVALID_EXPIRY -> stringResource(R.string.diag_issue_invalid_expiry_detail, issue.arg)
                    DataQualityIssueCode.MISSING_BILLING -> stringResource(R.string.diag_issue_missing_billing_detail)
                    DataQualityIssueCode.INVALID_BILL_DAY -> stringResource(R.string.diag_issue_invalid_bill_day_detail)
                    DataQualityIssueCode.INVALID_DUE_DAY -> stringResource(R.string.diag_issue_invalid_due_day_detail)
                    DataQualityIssueCode.MISSING_FEE_DATE -> stringResource(R.string.diag_issue_missing_fee_date_detail)
                    DataQualityIssueCode.DEBIT_HAS_CREDIT_FIELDS -> stringResource(R.string.diag_issue_debit_credit_fields_detail)
                    DataQualityIssueCode.DUPLICATE_NUMBER,
                    DataQualityIssueCode.SHARED_LIMIT_MISMATCH -> issue.arg.ifBlank { issue.detail }
                    null -> issue.detail
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(color.copy(alpha = if (isDark) 0.15f else 0.09f))
                        .border(1.dp, color.copy(alpha = 0.24f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = when (issue.severityLevel) {
                            DataQualitySeverity.CRITICAL -> Icons.Filled.Error
                            DataQualitySeverity.WARNING -> Icons.Filled.ReportProblem
                            DataQualitySeverity.INFO -> Icons.Filled.Info
                        },
                        contentDescription = severityLabel,
                        tint = color,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$severityLabel · $issueTitle",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                        if (issue.cardName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(issue.cardName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = issueDetail,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun ToolsSyncHistoryPanel(
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val syncStatus by SyncCoordinator.syncStatus.collectAsState()
    val syncElapsedMs by SyncCoordinator.syncElapsedMs.collectAsState()
    val syncProgress by SyncCoordinator.syncProgress.collectAsState()
    val syncHistory by SyncCoordinator.syncHistory.collectAsState()
    var expandedHistoryIds by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = if (isDark) NeonCyan else GoldPrimary
            AppBackButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.common_back_to_tools),
                tint = accent,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = accent.copy(alpha = 0.34f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.sync_history_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f)
            )
        }

        DetailSection(title = stringResource(R.string.sync_history_status_section)) {
            SyncProgressBlock(
                statusMessage = syncStatus.message,
                isSyncing = syncStatus.isSyncing,
                pending = syncStatus.pending,
                elapsedMs = syncElapsedMs,
                lastDurationMs = syncStatus.lastDurationMs,
                phase = syncProgress.phase,
                step = syncProgress.step,
                total = syncProgress.total,
                detail = syncProgress.detail,
                totalBytes = syncProgress.totalBytes,
                transferredBytes = syncProgress.transferredBytes,
                isDark = isDark,
                onCancel = {
                    SyncCoordinator.cancelCurrentSync(context)
                    Toast.makeText(context, resources.getString(R.string.sync_history_cancel_toast), Toast.LENGTH_SHORT).show()
                },
                onRetry = {
                    SyncCoordinator.requestManualSync(context)
                }
            )
        }

        DetailSection(title = stringResource(R.string.sync_history_log_section)) {
            if (syncHistory.isEmpty()) {
                Text(
                    text = stringResource(R.string.sync_history_empty),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (isDark) TextGray else TextMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    syncHistory.forEach { entry ->
                        val expanded = expandedHistoryIds.contains(entry.id)
                        SyncHistoryCard(
                            entry = entry,
                            expanded = expanded,
                            isDark = isDark,
                            onToggle = {
                                expandedHistoryIds = if (expanded) {
                                    expandedHistoryIds - entry.id
                                } else {
                                    expandedHistoryIds + entry.id
                                }
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun VerifyCloudPrefetchPanel(
    seed: Int,
    isDark: Boolean,
    onReady: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var attempt by remember(seed) { mutableIntStateOf(0) }
    var failedMessage by remember(seed) { mutableStateOf<String?>(null) }
    val syncProgress by SyncCoordinator.syncProgress.collectAsState()

    LaunchedEffect(seed, attempt) {
        failedMessage = null
        val configResult = withContext(Dispatchers.IO) {
            runCatching { SyncCoordinator.loadConfig(context) }
        }
        val config = configResult.getOrElse {
            failedMessage = resources.getString(R.string.verify_prefetch_config_error)
            return@LaunchedEffect
        }
        if (!config.isReadyForSync) {
            kotlinx.coroutines.delay(700)
            onReady()
            return@LaunchedEffect
        }
        SyncCoordinator.synchronize(context, publishLocalChanges = false)
        val status = SyncCoordinator.syncStatus.value
        val failed = status.type == "error" ||
            status.type == "warning" ||
            status.message.contains("失败") ||
            status.message.contains("暂停") ||
            status.message.contains("终止")
        if (failed) {
            failedMessage = localizeSyncMessage(context, status.message)
        } else {
            onReady()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = if (isDark) NeonCyan else GoldPrimary
            AppBackButton(
                onClick = onCancel,
                contentDescription = stringResource(R.string.common_back_to_tools),
                tint = accent,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = accent.copy(alpha = 0.34f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(stringResource(R.string.tool_verify), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val pulse = if (failedMessage == null) {
                rememberInfiniteTransition(label = "prefetch").animateFloat(0.72f, 1.08f,
                    infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
            } else rememberUpdatedState(1f)
            Box(modifier = Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.18f),
                        radius = size.minDimension * 0.42f * pulse.value
                    )
                    drawCircle(
                        color = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.48f),
                        radius = size.minDimension * 0.24f,
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
                Icon(Icons.Filled.CloudSync, contentDescription = stringResource(R.string.verify_prefetch_sync_cd), modifier = Modifier.size(48.dp), tint = if (isDark) NeonCyan else GoldPrimary)
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(stringResource(R.string.verify_prefetch_title), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = failedMessage ?: syncProgress.detail.ifBlank { stringResource(R.string.verify_prefetch_subtitle) },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                color = if (failedMessage == null) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f) else MaterialTheme.colorScheme.error
            )

            if (failedMessage != null) {
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { attempt += 1 }) {
                        Text(stringResource(R.string.verify_prefetch_retry))
                    }
                    Button(onClick = onReady, colors = ButtonDefaults.buttonColors(containerColor = if (isDark) NeonCyan else GoldPrimary)) {
                        Text(stringResource(R.string.verify_prefetch_skip))
                    }
                }
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        }
    }
}

enum class VerifyUiState {
    WAITING,
    READING,
    PARSING,
    SUCCESS_EXIST,
    SUCCESS_MISSING,
    ERROR
}

@Composable
fun QuickVerifyPanel(
    cards: List<SharedCard>,
    isDark: Boolean,
    onAddCard: (String, String) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val nfcSupported = remember { android.nfc.NfcAdapter.getDefaultAdapter(context) != null }
    val existingNumbers = remember(cards) { cards.map { cleanCardNumber(it.cardNumber) }.filter { it.isNotBlank() }.toSet() }

    DisposableEffect(nfcSupported) {
        if (nfcSupported) {
            NfcScannerManager.beginReaderSession("quick-verify")
        }
        onDispose {
            if (nfcSupported) {
                NfcScannerManager.endReaderSession("quick-verify")
            }
        }
    }

    var verifiedRecords by remember { mutableStateOf<List<VerifiedCardRecord>>(emptyList()) }
    var addedDuringVerification by remember { mutableStateOf(setOf<String>()) }
    var currentMessage by remember { mutableStateOf(resources.getString(R.string.verify_msg_waiting)) }
    var verifyUiState by remember { mutableStateOf(VerifyUiState.WAITING) }
    var currentScannedNumber by remember { mutableStateOf("") }
    var currentScannedValid by remember { mutableStateOf("") }
    var showMissingDialog by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var isNumberVisible by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            NfcScannerManager.nfcCardData.collect { (number, valid) ->
                val cleaned = cleanCardNumber(number)
                if (cleaned.isBlank()) {
                    currentMessage = resources.getString(R.string.verify_msg_invalid_number)
                    verifyUiState = VerifyUiState.WAITING
                    return@collect
                }
                currentScannedNumber = cleaned
                currentScannedValid = valid
                
                verifyUiState = VerifyUiState.PARSING
                currentMessage = resources.getString(R.string.verify_msg_parsing)
                
                kotlinx.coroutines.delay(1200)
                
                if (verifiedRecords.any { it.cardNumber == cleaned }) {
                    currentMessage = resources.getString(R.string.verify_msg_already_checked)
                    verifyUiState = VerifyUiState.SUCCESS_EXIST
                    return@collect
                }
                
                val exists = cleaned in existingNumbers
                verifiedRecords = verifiedRecords + VerifiedCardRecord(cleaned, valid, exists)
                
                if (exists) {
                    currentMessage = resources.getString(R.string.verify_msg_exists)
                    verifyUiState = VerifyUiState.SUCCESS_EXIST
                } else {
                    currentMessage = resources.getString(R.string.verify_msg_missing)
                    verifyUiState = VerifyUiState.SUCCESS_MISSING
                    showMissingDialog = true
                }
                
                VibrationUtils.vibrate(context, 120)
            }
        }
        launch {
            NfcScannerManager.nfcReadingState.collect { state ->
                if (state == "READING") {
                    verifyUiState = VerifyUiState.READING
                    currentMessage = resources.getString(R.string.verify_msg_reading)
                }
            }
        }
        launch {
            NfcScannerManager.nfcUnsupportedCard.collect {
                verifyUiState = VerifyUiState.ERROR
                currentMessage = resources.getString(R.string.verify_msg_unsupported)
                
                VibrationUtils.vibratePattern(context, longArrayOf(0, 80, 80, 80))
            }
        }
    }

    LaunchedEffect(existingNumbers, verifiedRecords) {
        val newlyAdded = verifiedRecords
            .filter { !it.existedAtScan && it.cardNumber in existingNumbers }
            .map { it.cardNumber }
            .toSet() - addedDuringVerification
        if (newlyAdded.isNotEmpty()) {
            addedDuringVerification = addedDuringVerification + newlyAdded
            currentMessage = resources.getString(R.string.verify_msg_newly_added, newlyAdded.size)
        }
    }

    val missingNumbers = verifiedRecords.filter { !it.existedAtScan }.map { it.cardNumber }.toSet()
    val openMissingNumbers = missingNumbers - addedDuringVerification
    val existedCount = verifiedRecords.count { it.existedAtScan }

    if (!nfcSupported) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Nfc, contentDescription = stringResource(R.string.verify_unsupported_title), modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(14.dp))
                Text(stringResource(R.string.verify_unsupported_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(stringResource(R.string.verify_unsupported_body), color = if (isDark) TextGray else TextMuted)
                Spacer(modifier = Modifier.height(18.dp))
                Button(onClick = onFinish) {
                    Text(stringResource(R.string.common_back_to_tools))
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val accent = if (isDark) NeonCyan else GoldPrimary
                AppBackButton(
                    onClick = onFinish,
                    contentDescription = stringResource(R.string.common_back_to_tools),
                    tint = accent,
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = accent.copy(alpha = 0.34f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.tool_verify),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { showSummaryDialog = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.common_finish))
                }
            }

            NfcVerifyHero(
                message = currentMessage,
                isDark = isDark,
                hasReadCard = currentScannedNumber.isNotBlank(),
                uiState = verifyUiState
            )

            DetailSection(title = stringResource(R.string.verify_result_section)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (verifyUiState) {
                            VerifyUiState.SUCCESS_MISSING -> Icons.Filled.ReportProblem
                            VerifyUiState.SUCCESS_EXIST -> Icons.Filled.CheckCircle
                            VerifyUiState.ERROR -> Icons.Filled.Cancel
                            else -> Icons.Filled.Nfc
                        },
                        contentDescription = stringResource(R.string.verify_status_cd),
                        tint = when (verifyUiState) {
                            VerifyUiState.SUCCESS_MISSING -> if (isDark) NeonRed else WarmOrange
                            VerifyUiState.SUCCESS_EXIST -> if (isDark) NeonGreen else ForestGreen
                            VerifyUiState.ERROR -> if (isDark) NeonRed else Color.Red
                            else -> if (isDark) NeonCyan else GoldPrimary
                        },
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = currentMessage,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (currentScannedNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) DarkBg else LightBg)
                            .padding(12.dp)
                    ) {
                        Text(stringResource(R.string.verify_last_number), fontSize = 11.sp, color = if (isDark) TextGray else TextMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isNumberVisible) formatSpacingCardNumber(currentScannedNumber) else formatMaskedCardNumber(currentScannedNumber),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) NeonCyan else GoldPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { isNumberVisible = !isNumberVisible },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = if (isNumberVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                    contentDescription = stringResource(R.string.verify_toggle_visibility),
                                    tint = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (currentScannedValid.isNotBlank()) {
                            Text(stringResource(R.string.verify_valid_label, currentScannedValid), fontSize = 12.sp, color = if (isDark) TextGray else TextMuted)
                        }
                    }
                }
            }

            DetailSection(title = stringResource(R.string.verify_stats_section)) {
                val cardUnit = stringResource(R.string.stats_unit_count)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallMetric(stringResource(R.string.verify_stat_checked), "${verifiedRecords.size}", cardUnit, isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.verify_stat_exists), "$existedCount", cardUnit, isDark, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallMetric(stringResource(R.string.verify_stat_missing), "${openMissingNumbers.size}", cardUnit, isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.verify_stat_added), "${addedDuringVerification.size}", cardUnit, isDark, Modifier.weight(1f))
                }
                if (addedDuringVerification.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(stringResource(R.string.verify_added_note, addedDuringVerification.size), color = if (isDark) NeonGreen else ForestGreen, fontSize = 12.sp)
                }
            }

            if (openMissingNumbers.isNotEmpty()) {
                DetailSection(title = stringResource(R.string.verify_missing_section)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        openMissingNumbers.forEach { number ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isDark) DarkBg else LightBg)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.CreditCardOff, contentDescription = stringResource(R.string.verify_stat_missing), tint = if (isDark) NeonRed else WarmOrange, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isNumberVisible) formatSpacingCardNumber(number) else formatMaskedCardNumber(number), fontFamily = FontFamily.Monospace, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showMissingDialog) {
        AlertDialog(
            onDismissRequest = { showMissingDialog = false },
            title = { Text(stringResource(R.string.verify_missing_dialog_title)) },
            text = {
                val formatted = if (isNumberVisible) formatSpacingCardNumber(currentScannedNumber) else formatMaskedCardNumber(currentScannedNumber)
                Text(stringResource(R.string.verify_missing_dialog_body, formatted))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMissingDialog = false
                        onAddCard(currentScannedNumber, currentScannedValid)
                    }
                ) {
                    Text(stringResource(R.string.verify_missing_add_now))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMissingDialog = false }) {
                    Text(stringResource(R.string.verify_continue))
                }
            }
        )
    }

    if (showSummaryDialog) {
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            title = { Text(stringResource(R.string.verify_summary_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.verify_summary_body,
                        verifiedRecords.size,
                        existedCount,
                        missingNumbers.size,
                        addedDuringVerification.size
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onFinish) {
                    Text(stringResource(R.string.wallet_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSummaryDialog = false }) {
                    Text(stringResource(R.string.verify_continue))
                }
            }
        )
    }
}

@Composable
fun NfcVerifyHero(
    message: String,
    isDark: Boolean,
    hasReadCard: Boolean,
    uiState: VerifyUiState
) {
    val isAnimating = uiState == VerifyUiState.WAITING || uiState == VerifyUiState.READING || uiState == VerifyUiState.PARSING
    val pulse = if (isAnimating) {
        rememberInfiniteTransition(label = "nfcVerifyHero").animateFloat(0f, 1f,
            infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "nfcPulse")
    } else rememberUpdatedState(0f)
    val accent = when (uiState) {
        VerifyUiState.PARSING -> if (isDark) NeonGreen else ForestGreen
        VerifyUiState.SUCCESS_EXIST -> if (isDark) NeonGreen else ForestGreen
        VerifyUiState.SUCCESS_MISSING -> if (isDark) NeonRed else WarmOrange
        VerifyUiState.ERROR -> if (isDark) NeonRed else Color.Red
        else -> if (isDark) NeonCyan else GoldPrimary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 230.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 包裹同心圆水波纹与真实圆形 Icon 的绝对对中大 Box
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                // A. 动态水波纹外环
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val finalAlpha = if (isAnimating) 1f - pulse.value else 0f
                    val finalPulse = if (isAnimating) 0.65f + 0.4f * pulse.value else 1f
                    if (finalAlpha > 0f) {
                        drawCircle(
                            color = accent.copy(alpha = 0.16f * finalAlpha),
                            radius = 95.dp.toPx() * finalPulse,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.22f * finalAlpha),
                            radius = 68.dp.toPx() * finalPulse,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    drawCircle(
                        color = accent.copy(alpha = 0.12f),
                        radius = 46.dp.toPx(),
                        center = center
                    )
                }

                // B. 核心真实中央圆形卡片图标
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (uiState != VerifyUiState.WAITING) 0.28f else 0.18f))
                        .border(2.dp, accent.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    when (uiState) {
                        VerifyUiState.READING -> {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                color = accent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        VerifyUiState.PARSING -> {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                color = accent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        VerifyUiState.SUCCESS_EXIST, VerifyUiState.SUCCESS_MISSING -> {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.verify_hero_success_cd),
                                tint = accent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        VerifyUiState.ERROR -> {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.verify_hero_failed_cd),
                                tint = accent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = if (hasReadCard) Icons.Filled.CreditCard else Icons.Filled.Nfc,
                                contentDescription = stringResource(R.string.verify_hero_nfc_cd),
                                tint = accent,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

private fun cleanCardNumber(value: String): String = value.filter { it.isDigit() }

// =============================================================================
// 📊 Tab 1 子组件: 共享额度去重新算法、手绘Donut环形图、年费扣缴雷达与折叠看板
// =============================================================================

/**
 * 资产分析面板，手绘 Canvas 环形图和预警雷达
 */
@Composable
fun AnalyticsPanel(cards: List<SharedCard>, isDark: Boolean) {
    if (cards.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.stats_empty), color = if (isDark) TextGray else TextMuted, fontSize = 14.sp)
        }
        return
    }

    val currencyUnset = stringResource(R.string.common_currency_unset)
    val creditCards = remember(cards) { cards.filter { it.cardCategory != "debit" } }
    val debitCards = remember(cards) { cards.filter { it.cardCategory == "debit" } }
    val debitCountryCount = remember(debitCards) { debitCards.map { it.country.trim() }.filter { it.isNotBlank() }.distinct().size }
    val debitBankCount = remember(debitCards) { debitCards.map { normalizeBankNameForMatch(it.bank) }.filter { it.isNotBlank() }.distinct().size }
    val debitCurrencyCount = remember(debitCards) { debitCards.map { it.type.trim().uppercase() }.filter { it.isNotBlank() }.distinct().size }

    val currencySummary = remember(creditCards) {
        val totals = WalletCardRules.creditLimits(creditCards)
        creditCards.groupBy { WalletCardRules.currency(it) }.mapValues { (currency, group) ->
            Triple(totals[currency] ?: 0.0, group.sumOf { it.annualFee }, group.size)
        }.toSortedMap()
    }

    val billingAlerts = remember(creditCards) {
        CardReminderRules.billingCycleAlerts(creditCards)
    }
    val feeAlerts = remember(creditCards) {
        CardReminderRules.annualFeeAlerts(creditCards)
    }
    val expiryAlerts = remember(cards) {
        CardReminderRules.cardExpiryAlerts(cards)
    }
    val expiryStats = remember(cards) {
        CardReminderRules.cardExpiryStats(cards)
    }

    val sharedLimitGroups = remember(creditCards, currencyUnset) {
        creditCards.filter { it.isSharedLimit && it.bank.isNotEmpty() }
            .groupBy { "${WalletCardRules.pool(it).country} · ${WalletCardRules.pool(it).bank} · ${WalletCardRules.currency(it).ifEmpty { currencyUnset }}" }
            .filter { it.value.size > 1 }
    }

    var expandedGroups by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        DetailSection(title = stringResource(R.string.stats_overview), isCollapsible = true) {
            val countUnit = stringResource(R.string.stats_unit_count)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SmallMetric(stringResource(R.string.stats_metric_all), "${cards.size}", countUnit, isDark, Modifier.weight(1f))
                SmallMetric(stringResource(R.string.stats_metric_credit), "${creditCards.size}", countUnit, isDark, Modifier.weight(1f))
                SmallMetric(stringResource(R.string.stats_metric_debit), "${debitCards.size}", countUnit, isDark, Modifier.weight(1f))
            }
            if (debitCards.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallMetric(stringResource(R.string.stats_metric_debit_countries), "$debitCountryCount", stringResource(R.string.stats_unit_count), isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.stats_metric_debit_banks), "$debitBankCount", stringResource(R.string.stats_unit_banks), isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.stats_metric_debit_currencies), "$debitCurrencyCount", stringResource(R.string.stats_unit_currencies), isDark, Modifier.weight(1f))
                }
            }
            if (billingAlerts.isNotEmpty() || feeAlerts.isNotEmpty() || expiryAlerts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                val itemUnit = stringResource(R.string.stats_unit_items)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallMetric(stringResource(R.string.stats_metric_billing_alerts), "${billingAlerts.size}", itemUnit, isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.stats_metric_fee_alerts), "${feeAlerts.size}", itemUnit, isDark, Modifier.weight(1f))
                    SmallMetric(stringResource(R.string.stats_metric_expiry_alerts), "${expiryAlerts.size}", itemUnit, isDark, Modifier.weight(1f))
                }
            }
        }

        if (creditCards.isEmpty()) {
            DetailSection(title = stringResource(R.string.stats_credit_section), isCollapsible = true) {
                Text(
                    text = stringResource(R.string.stats_debit_only_hint),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (isDark) TextGray else TextMuted
                )
            }
            Spacer(modifier = Modifier.height(30.dp))
        } else {

        DetailSection(title = stringResource(R.string.stats_currency_dist), isCollapsible = true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(110.dp)) {
                        val stroke = Stroke(width = 14.dp.toPx())
                        var startAngle = -90f
                        val totalLimit = currencySummary.values.sumOf { it.third }.toDouble()

                        if (totalLimit <= 0) {
                            drawArc(
                                color = Color.Gray.copy(alpha = 0.2f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke
                            )
                        } else {
                            val colors = listOf(NeonCyan, NeonPurple, NeonGreen, Color(0xFFFF9100), NeonRed, GoldPrimary, NavySecondary)
                            var colorIndex = 0
                            currencySummary.forEach { (_, triple) ->
                                val sweepAngle = ((triple.third / totalLimit) * 360f).toFloat()
                                drawArc(
                                    color = colors[colorIndex % colors.size],
                                    startAngle = startAngle,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    style = stroke
                                )
                                startAngle += sweepAngle
                                colorIndex++
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = stringResource(R.string.stats_currency_group), fontSize = 10.sp, color = if (isDark) TextGray else TextMuted)
                        Text(text = stringResource(R.string.stats_currency_count, currencySummary.size), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val colors = listOf(NeonCyan, NeonPurple, NeonGreen, Color(0xFFFF9100), NeonRed, GoldPrimary, NavySecondary)
                    var colorIndex = 0
                    currencySummary.forEach { (currency, _) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors[colorIndex % colors.size])
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.stats_currency_limit_legend, currency.ifEmpty { currencyUnset }),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        colorIndex++
                    }
                }
            }
        }

        if (billingAlerts.isNotEmpty()) {
            DetailSection(title = stringResource(R.string.stats_billing_radar), isCollapsible = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    billingAlerts.forEach { (card, reminder) ->
                        val alertColor = when (reminder.kind) {
                            BillingCycleReminderKind.REPAYMENT -> NeonRed
                            BillingCycleReminderKind.BILL -> Color(0xFFFF9100)
                        }
                        val label = when (reminder.kind) {
                            BillingCycleReminderKind.REPAYMENT -> stringResource(R.string.stats_repayment_day)
                            BillingCycleReminderKind.BILL -> stringResource(R.string.stats_bill_day)
                        }
                        val reminderBadge = when (reminder.kind) {
                            BillingCycleReminderKind.REPAYMENT -> when (reminder.days) {
                                0 -> stringResource(R.string.wallet_reminders_repay_today)
                                1 -> stringResource(R.string.wallet_reminders_repay_tomorrow)
                                else -> stringResource(R.string.wallet_reminders_repay_in_days, reminder.days)
                            }
                            BillingCycleReminderKind.BILL -> when (reminder.days) {
                                0 -> stringResource(R.string.wallet_reminders_bill_today)
                                1 -> stringResource(R.string.wallet_reminders_bill_tomorrow)
                                else -> stringResource(R.string.wallet_reminders_bill_in_days, reminder.days)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(alertColor.copy(alpha = 0.13f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${card.bank} (${card.alias.ifBlank { stringResource(R.string.common_credit_card) }})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = alertColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.stats_label_date, label, reminder.date.toString()),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = reminderBadge,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                color = alertColor
                            )
                        }
                    }
                }
            }
        }

        if (feeAlerts.isNotEmpty()) {
            DetailSection(title = stringResource(R.string.stats_fee_radar), isCollapsible = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    feeAlerts.forEach { (card, result) ->
                        val alertColor = when (result.kind) {
                            AnnualFeeDetectionKind.UNQUALIFIED -> Color(0xFFFF9100)
                            AnnualFeeDetectionKind.WARNING -> if (isDark) NeonCyan else GoldPrimary
                            AnnualFeeDetectionKind.OVERDUE -> NeonRed
                        }
                        val statusText = when (result.kind) {
                            AnnualFeeDetectionKind.UNQUALIFIED -> stringResource(R.string.stats_fee_status_unqualified)
                            AnnualFeeDetectionKind.WARNING -> stringResource(R.string.stats_fee_status_warning)
                            AnnualFeeDetectionKind.OVERDUE -> stringResource(R.string.stats_fee_status_overdue)
                        }
                        val daysText = when (result.kind) {
                            AnnualFeeDetectionKind.OVERDUE -> stringResource(R.string.stats_fee_overdue_days, result.days)
                            else -> stringResource(R.string.stats_fee_left_days, result.days)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(alertColor.copy(alpha = 0.15f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${card.bank} (${card.alias})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = alertColor
                                )
                                Text(
                                    text = stringResource(R.string.stats_fee_line, formatWalletCurrencyAmount(card.type, card.annualFee), statusText),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = daysText,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = alertColor
                            )
                        }
                    }
                }
            }
        }

        if (expiryAlerts.isNotEmpty()) {
            DetailSection(title = stringResource(R.string.stats_expiry_radar), isCollapsible = true) {
                Text(
                    text = stringResource(R.string.stats_expiry_summary, expiryStats.expiredCards, expiryStats.soonExpiring, expiryStats.normalCards),
                    fontSize = 11.sp,
                    color = if (isDark) TextGray else TextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    expiryAlerts.take(10).forEach { (card, status) ->
                        val isExpired = status == CardExpiryStatus.EXPIRED
                        val alertColor = if (isExpired) NeonRed else Color(0xFFFF9100)
                        val fallbackCategory = stringResource(if (card.cardCategory == "debit") R.string.common_debit_card else R.string.common_credit_card)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(alertColor.copy(alpha = 0.13f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${card.bank} (${card.alias.ifBlank { fallbackCategory }})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = alertColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.stats_expiry_valid, card.valid.ifBlank { "--" }),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = stringResource(if (isExpired) R.string.stats_expiry_expired else R.string.stats_expiry_soon),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = alertColor
                            )
                        }
                    }
                    if (expiryAlerts.size > 10) {
                        Text(
                            text = stringResource(R.string.stats_expiry_more, expiryAlerts.size - 10),
                            fontSize = 11.sp,
                            color = if (isDark) TextGray else TextMuted
                        )
                    }
                }
            }
        }

        if (sharedLimitGroups.isNotEmpty()) {
            DetailSection(title = stringResource(R.string.stats_shared_groups), isCollapsible = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sharedLimitGroups.forEach { (bank, groupCards) ->
                        val representative = groupCards.first()
                        val isExpanded = expandedGroups.contains(bank)
                        
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isDark) DarkBg else LightBg)
                                .clickable {
                                    expandedGroups = if (isExpanded) expandedGroups - bank else expandedGroups + bank
                                }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = bank,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background((if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.2f))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.stats_shared_count, groupCards.size),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDark) NeonCyan else GoldPrimary
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Text(
                                        text = formatWalletCurrencyAmount(representative.type, representative.limit),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (isDark) NeonCyan else GoldPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = stringResource(R.string.common_expand_collapse),
                                        tint = if (isDark) TextGray else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            
                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    HorizontalDivider(
                                        color = (if (isDark) TextGray else TextMuted).copy(alpha = 0.15f),
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                    val cardFallback = stringResource(R.string.common_card_fallback)
                                    groupCards.forEach { card ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "• ${card.alias.ifEmpty { cardFallback }} (${formatMaskedCardNumber(card.cardNumber).takeLast(4)})",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.stats_shared_locked),
                                                color = if (isDark) NeonGreen else ForestGreen,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        DetailSection(title = stringResource(R.string.stats_multi_currency), isCollapsible = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                currencySummary.forEach { (currency, triple) ->
                    val (totalLimit, totalFee, cardCount) = triple
                    val displayCurrency = currency.ifEmpty { currencyUnset }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDark) DarkBg else LightBg)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = stringResource(R.string.stats_currency_title, displayCurrency), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                text = stringResource(R.string.stats_currency_dedup_note, cardCount),
                                fontSize = 11.sp,
                                color = if (isDark) TextGray else TextMuted,
                                lineHeight = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Text(
                                text = "$displayCurrency ${String.format("%,.2f", totalLimit)}",
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = if (isDark) NeonCyan else GoldPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = stringResource(R.string.stats_total_annual_fee, currency, String.format("%,.0f", totalFee)),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

// =============================================================================
// ⚙️ Tab 2 子组件: WebDAV 配置大盾牌已连接折叠卡片与系统高级运维
// =============================================================================

private enum class SettingsMode {
    MAIN,
    WEBDAV,
    SECURITY,
    HELP,
    ABOUT,
    PRIVACY,
    STORAGE,
    UPDATES
}

@Composable
private fun SettingsPanel(
    isDark: Boolean,
    settingsMode: SettingsMode,
    onSettingsModeChange: (SettingsMode) -> Unit
) {
    when (settingsMode) {
        SettingsMode.MAIN -> {
            SettingsMainPanel(
                isDark = isDark,
                onOpenWebDAV = { onSettingsModeChange(SettingsMode.WEBDAV) },
                onOpenSecurity = { onSettingsModeChange(SettingsMode.SECURITY) },
                onOpenHelp = { onSettingsModeChange(SettingsMode.HELP) },
                onOpenAbout = { onSettingsModeChange(SettingsMode.ABOUT) },
                onOpenPrivacy = { onSettingsModeChange(SettingsMode.PRIVACY) },
                onOpenStorage = { onSettingsModeChange(SettingsMode.STORAGE) },
                onOpenUpdates = { onSettingsModeChange(SettingsMode.UPDATES) }
            )
        }
        SettingsMode.UPDATES -> UpdateSettingsPanel(onBack = { onSettingsModeChange(SettingsMode.MAIN) })
        SettingsMode.WEBDAV -> WalletSyncSettings(onBack = { onSettingsModeChange(SettingsMode.MAIN) })
        SettingsMode.SECURITY -> {
            SettingsSecurityPanel(
                isDark = isDark,
                onBack = { onSettingsModeChange(SettingsMode.MAIN) }
            )
        }
        SettingsMode.HELP -> {
            SettingsHelpPanel(
                onBack = { onSettingsModeChange(SettingsMode.MAIN) }
            )
        }
        SettingsMode.ABOUT -> {
            SettingsAboutPanel(
                onBack = { onSettingsModeChange(SettingsMode.MAIN) }
            )
        }
        SettingsMode.PRIVACY -> {
            SettingsPrivacyPanel(
                isDark = isDark,
                onBack = { onSettingsModeChange(SettingsMode.MAIN) }
            )
        }
        SettingsMode.STORAGE -> {
            SettingsStoragePanel(
                isDark = isDark,
                onBack = { onSettingsModeChange(SettingsMode.MAIN) }
            )
        }
    }
}

@Composable
fun SettingsMainPanel(
    isDark: Boolean,
    onOpenWebDAV: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenUpdates: () -> Unit
) {
    val context = LocalContext.current
    val cards by SyncCoordinator.cardsFlow.collectAsState()
    val syncConfigured by SyncCoordinator.syncConfigured.collectAsState()
    var syncReady by remember(syncConfigured) { mutableStateOf(syncConfigured) }
    LaunchedEffect(syncConfigured) {
        if (!syncConfigured) {
            syncReady = withContext(Dispatchers.IO) {
                runCatching { SyncCoordinator.loadConfig(context).isReadyForSync }.getOrDefault(false)
            }
        }
    }
    val sync by SyncCoordinator.syncStatus.collectAsState()
    val security by SecurityLockManager.state.collectAsState()
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
    }

    val successBg = if (isDark) Color(0xFF112A1D) else Color(0xFFECFDF3)
    val successFg = if (isDark) NeonGreen else ForestGreen
    val syncingBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val syncingFg = MaterialTheme.colorScheme.primary
    val errorBg = MaterialTheme.colorScheme.errorContainer
    val errorFg = MaterialTheme.colorScheme.error

    val isSyncBusy = syncReady && sync.isSyncing
    val isSyncError = syncReady && !isSyncBusy && sync.type == "error"
    val isSyncDone = syncReady && !isSyncBusy && sync.type == "success" && !sync.pending

    val (syncBadgeText, syncBadgeBg, syncBadgeFg) = when {
        !syncReady -> Triple(
            stringResource(R.string.wallet_settings_sync_badge_off),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        isSyncBusy -> Triple(
            stringResource(R.string.wallet_settings_sync_badge_busy),
            syncingBg,
            syncingFg
        )
        isSyncError -> Triple(
            stringResource(R.string.wallet_settings_sync_badge_error),
            errorBg,
            errorFg
        )
        else -> Triple(
            stringResource(R.string.wallet_settings_sync_badge_ready),
            successBg,
            successFg
        )
    }
    val syncCardSubtitle = if (syncReady) {
        stringResource(R.string.wallet_settings_sync_cards_summary, cards.size)
    } else {
        stringResource(R.string.wallet_settings_sync_setup_short)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (versionName.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "v$versionName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 顶部双状态磁贴（严格对齐设计图布局 2：云同步 + 安全锁）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsQuickStatusTile(
                    icon = when {
                        !syncReady -> Icons.Outlined.CloudQueue
                        isSyncBusy -> Icons.Rounded.Sync
                        isSyncError -> Icons.Outlined.CloudOff
                        isSyncDone -> Icons.Outlined.CloudDone
                        else -> Icons.Outlined.CloudQueue
                    },
                    iconBg = when {
                        !syncReady -> MaterialTheme.colorScheme.surfaceVariant
                        isSyncBusy -> syncingBg
                        isSyncError -> errorBg
                        isSyncDone -> successBg
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    iconTint = when {
                        !syncReady -> MaterialTheme.colorScheme.onSurfaceVariant
                        isSyncBusy -> syncingFg
                        isSyncError -> errorFg
                        isSyncDone -> successFg
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    rotateIcon = isSyncBusy,
                    badgeText = syncBadgeText,
                    badgeBg = syncBadgeBg,
                    badgeFg = syncBadgeFg,
                    title = stringResource(R.string.settings_sync),
                    subtitle = syncCardSubtitle,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenWebDAV
                )
                SettingsQuickStatusTile(
                    icon = Icons.Outlined.Lock,
                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                    iconTint = MaterialTheme.colorScheme.onSurface,
                    badgeText = stringResource(if (security.enabled) R.string.wallet_settings_lock_badge_on else R.string.wallet_settings_lock_badge_off),
                    badgeBg = MaterialTheme.colorScheme.surfaceVariant,
                    badgeFg = if (security.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.settings_security),
                    subtitle = stringResource(if (security.enabled) R.string.wallet_settings_lock_on_short else R.string.wallet_settings_lock_off_short),
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSecurity
                )
            }
        }

        // 分组 1：外观与自定义显示（语言、应用图标与卡片提醒默认收起，点击弹出底部抽屉）
        item {
            SettingsGroupCard(title = stringResource(R.string.appearance)) {
                WalletThemePicker()
                SettingsRowDivider()
                WalletLanguagePicker()
                SettingsRowDivider()
                WalletAppIconPicker()
                SettingsRowDivider()
                WalletCardChipToggleRow()
                SettingsRowDivider()
                WalletReminderSettingsPicker()
            }
        }

        // 分组 2：存储与隐私
        item {
            SettingsGroupCard(title = stringResource(R.string.wallet_settings_storage_privacy)) {
                SettingsRowItem(
                    icon = Icons.Outlined.Storage,
                    title = stringResource(R.string.settings_storage),
                    onClick = onOpenStorage
                )
                SettingsRowDivider()
                SettingsRowItem(
                    icon = Icons.Outlined.Shield,
                    title = stringResource(R.string.settings_privacy),
                    onClick = onOpenPrivacy
                )
            }
        }

        // 分组 3：应用
        item {
            SettingsGroupCard(title = stringResource(R.string.settings_app)) {
                SettingsRowItem(
                    icon = Icons.Outlined.SystemUpdate,
                    title = stringResource(R.string.update_title),
                    trailingText = if (versionName.isNotBlank()) "v$versionName" else "",
                    onClick = onOpenUpdates
                )
                SettingsRowDivider()
                SettingsRowItem(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = stringResource(R.string.settings_help),
                    onClick = onOpenHelp
                )
                SettingsRowDivider()
                SettingsRowItem(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.settings_about),
                    onClick = onOpenAbout
                )
            }
        }
    }
}

@Composable
private fun SettingsQuickStatusTile(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    rotateIcon: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (rotateIcon) {
                        val spin by rememberInfiniteTransition(label = "settingsSyncSpin").animateFloat(
                            initialValue = 0f,
                            targetValue = -360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "settingsSyncRotation"
                        )
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = spin },
                            tint = iconTint
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = iconTint
                        )
                    }
                }
                Surface(shape = CircleShape, color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    )
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    trailingText: String = "",
    statusDot: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (statusDot != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusDot)
            )
        }
        if (trailingText.isNotBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsStoragePanel(
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    var refreshSeed by remember { mutableIntStateOf(0) }
    var snapshot by remember { mutableStateOf<AppStorageSnapshot?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var isResetting by remember { mutableStateOf(false) }
    var isCleaning by remember { mutableStateOf(false) }

    var isFetchingCloud by remember { mutableStateOf(false) }
    var cloudUnconfigured by remember { mutableStateOf(false) }
    var cloudError by remember { mutableStateOf<String?>(null) }
    var cloudSizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    LaunchedEffect(refreshSeed) {
        snapshot = withContext(Dispatchers.IO) {
            AppStorageManager.inspect(context)
        }

        val configResult = withContext(Dispatchers.IO) {
            runCatching { SyncCoordinator.loadConfig(context) }
        }
        val config = configResult.getOrElse {
            cloudUnconfigured = false
            cloudError = resources.getString(R.string.storage_cloud_config_error)
            cloudSizes = emptyMap()
            return@LaunchedEffect
        }
        if (config.url.isEmpty() || config.user.isEmpty() || config.pass.isEmpty()) {
            cloudUnconfigured = true
            cloudError = null
            cloudSizes = emptyMap()
        } else {
            cloudUnconfigured = false
            isFetchingCloud = true
            cloudError = null
            try {
                val files = withContext(Dispatchers.IO) {
                    WebDAVClient.getBackupList(config.url, config.user, config.pass)
                }
                val sizes = mutableMapOf("iOS" to 0L, "Mac" to 0L, "Web" to 0L, "Android" to 0L, "Other" to 0L)
                for (file in files) {
                    val name = file.filename.lowercase(java.util.Locale.ROOT)
                    when {
                        name.contains("[ios]") -> sizes["iOS"] = (sizes["iOS"] ?: 0L) + file.size
                        name.contains("[mac]") -> sizes["Mac"] = (sizes["Mac"] ?: 0L) + file.size
                        name.contains("[web]") -> sizes["Web"] = (sizes["Web"] ?: 0L) + file.size
                        name.contains("[android]") -> sizes["Android"] = (sizes["Android"] ?: 0L) + file.size
                        else -> sizes["Other"] = (sizes["Other"] ?: 0L) + file.size
                    }
                }
                cloudSizes = sizes
            } catch (e: Exception) {
                cloudError = e.message ?: resources.getString(R.string.storage_cloud_unknown_error)
                cloudSizes = emptyMap()
            } finally {
                isFetchingCloud = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.storage_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                AppBackButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.common_back_to_settings)
                )
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                val current = snapshot
                if (current == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                } else {
                    StorageTotalCard(snapshot = current, isDark = isDark)
                }
            }

            snapshot?.let { current ->
                item {
                    val rows = buildList {
                        add(Triple(Icons.Filled.Dataset, R.string.storage_row_db_title, current.databaseBytes))
                        add(Triple(Icons.Filled.Image, R.string.storage_row_images_title, current.inlineImageBytes))
                        add(Triple(Icons.Filled.SettingsApplications, R.string.storage_row_prefs_title, current.preferenceBytes))
                        add(Triple(Icons.Filled.Cached, R.string.storage_row_cache_title, current.cacheBytes))
                        if (current.legacyImageBytes > 0L) {
                            add(Triple(Icons.Filled.PhotoLibrary, R.string.storage_row_legacy_title, current.legacyImageBytes))
                        }
                        val otherTotal = current.privateFileBytes + current.otherBytes
                        if (otherTotal > 0L) {
                            add(Triple(Icons.Filled.Folder, R.string.storage_row_other_title, otherTotal))
                        }
                    }

                    SettingsGroupCard(title = stringResource(R.string.storage_breakdown_section)) {
                        rows.forEachIndexed { index, (icon, titleRes, bytes) ->
                            StorageUsageRow(
                                icon = icon,
                                title = stringResource(titleRes),
                                bytes = bytes
                            )
                            if (index < rows.lastIndex) {
                                SettingsRowDivider()
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.storage_cloud_section)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isFetchingCloud) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.storage_cloud_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (cloudUnconfigured) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = stringResource(R.string.storage_cloud_unconfigured),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.storage_cloud_unconfigured),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else if (cloudError != null) {
                            val error = cloudError!!
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SyncProblem,
                                            contentDescription = stringResource(R.string.storage_cloud_failed),
                                            tint = if (isDark) Color(0xFFFF9100) else WarmOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.storage_cloud_failed),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    TextButton(
                                        onClick = { refreshSeed++ },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(stringResource(R.string.common_retry))
                                    }
                                }
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            val totalCloudBytes = cloudSizes.values.sum()
                            if (totalCloudBytes == 0L) {
                                Text(
                                    text = stringResource(R.string.storage_cloud_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                )
                            } else {
                                val iosSize = cloudSizes["iOS"] ?: 0L
                                val macSize = cloudSizes["Mac"] ?: 0L
                                val webSize = cloudSizes["Web"] ?: 0L
                                val androidSize = cloudSizes["Android"] ?: 0L
                                val otherSize = cloudSizes["Other"] ?: 0L

                                if (iosSize > 0L) CloudUsageRow(Icons.Filled.PhoneIphone, stringResource(R.string.storage_cloud_ios), iosSize)
                                if (macSize > 0L) CloudUsageRow(Icons.Filled.Laptop, stringResource(R.string.storage_cloud_mac), macSize)
                                if (webSize > 0L) CloudUsageRow(Icons.Filled.Language, stringResource(R.string.storage_cloud_web), webSize)
                                if (androidSize > 0L) CloudUsageRow(Icons.Filled.PhoneAndroid, stringResource(R.string.storage_cloud_android), androidSize)
                                if (otherSize > 0L) CloudUsageRow(Icons.Filled.MoreHoriz, stringResource(R.string.storage_cloud_other), otherSize)

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.storage_cloud_total),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = formatStorageBytes(totalCloudBytes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.storage_actions_section)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        snapshot?.let { current ->
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        isCleaning = true
                                        try {
                                            val result = AppStorageManager.cleanupNonEssentialData(context)
                                            refreshSeed += 1
                                            val message = if (result.cleanedBytes > 0L || result.deletedFiles > 0) {
                                                resources.getString(R.string.storage_clean_done, formatStorageBytes(result.cleanedBytes))
                                            } else {
                                                resources.getString(R.string.storage_clean_none)
                                            }
                                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                resources.getString(R.string.storage_clean_failed, e.message ?: resources.getString(R.string.common_unknown)),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            isCleaning = false
                                        }
                                    }
                                },
                                enabled = !isCleaning && !isResetting,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = CircleShape
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = stringResource(R.string.storage_clean_section),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCleaning) {
                                        stringResource(R.string.storage_cleaning_btn)
                                    } else {
                                        "${stringResource(R.string.storage_clean_btn)} (${formatStorageBytes(current.cleanableBytes)})"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            enabled = !isResetting,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = stringResource(R.string.storage_reset_section),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (isResetting) R.string.storage_resetting_btn else R.string.storage_reset_btn),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { if (!isResetting) showResetDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.storage_reset_dialog_title),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.storage_reset_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isResetting,
                    onClick = {
                        showResetDialog = false
                        coroutineScope.launch {
                            isResetting = true
                            try {
                                AppStorageManager.resetApplicationData(context)
                                ThemeManager.resetToDefault(context)
                                AppLanguageManager.resetToSystem(context)
                                SyncCoordinator.initLocalData(context)
                                refreshSeed += 1
                                Toast.makeText(context, resources.getString(R.string.storage_reset_done), Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.storage_reset_failed, e.message ?: resources.getString(R.string.common_unknown)),
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                isResetting = false
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.storage_reset_confirm), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isResetting,
                    onClick = { showResetDialog = false }
                ) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }
}

@Composable
fun StorageTotalCard(
    snapshot: AppStorageSnapshot,
    isDark: Boolean
) {
    val total = snapshot.totalBytes.coerceAtLeast(1L).toFloat()
    val cardsShare = (snapshot.databaseBytes + snapshot.legacyImageBytes).toFloat() / total
    val prefsShare = snapshot.preferenceBytes.toFloat() / total
    val cacheShare = snapshot.cacheBytes.toFloat() / total
    val otherShare = (snapshot.privateFileBytes + snapshot.otherBytes).toFloat() / total

    val colorCards = if (isDark) Color(0xFFF3F4F6) else Color(0xFF111827)
    val colorPrefs = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val colorCache = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val colorOther = if (isDark) Color(0xFF6B7280) else Color(0xFF9CA3AF)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.storage_total_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatStorageBytes(snapshot.totalBytes),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StorageMetricChip(stringResource(R.string.storage_chip_cards, snapshot.cardCount))
                    StorageMetricChip(stringResource(R.string.storage_chip_images, snapshot.imageCount))
                }
            }

            // 现代多段式存储占比条（无 Material3 末尾圆点）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(
                    cardsShare to colorCards,
                    prefsShare to colorPrefs,
                    cacheShare to colorCache,
                    otherShare to colorOther
                ).filter { it.first > 0.005f }.forEach { (fraction, segColor) ->
                    Box(
                        modifier = Modifier
                            .weight(fraction.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .background(segColor)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StorageLegendDot(stringResource(R.string.storage_legend_cards), colorCards)
                StorageLegendDot(stringResource(R.string.storage_legend_prefs), colorPrefs)
                StorageLegendDot(stringResource(R.string.storage_legend_cache), colorCache)
                StorageLegendDot(stringResource(R.string.storage_legend_other), colorOther)
            }
        }
    }
}

@Composable
private fun StorageLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun StorageMetricChip(
    text: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun StorageUsageRow(
    icon: ImageVector,
    title: String,
    bytes: Long
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatStorageBytes(bytes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun CloudUsageRow(
    icon: ImageVector,
    title: String,
    bytes: Long
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            text = formatStorageBytes(bytes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "${bytes} ${units[unitIndex]}"
    } else {
        String.format(java.util.Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

@Composable
fun SyncProgressBlock(
    statusMessage: String,
    isSyncing: Boolean,
    pending: Boolean,
    elapsedMs: Long,
    lastDurationMs: Long,
    phase: String,
    step: Int,
    total: Int,
    detail: String,
    totalBytes: Long,
    transferredBytes: Long,
    isDark: Boolean,
    onCancel: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val accent = if (isDark) NeonCyan else GoldPrimary
    val timingText = when {
        isSyncing -> stringResource(R.string.sync_progress_elapsed, formatSyncDuration(context, elapsedMs))
        lastDurationMs > 0L -> stringResource(R.string.sync_progress_last_duration, formatSyncDuration(context, lastDurationMs))
        else -> ""
    }
    val hasByteProgress = isSyncing && totalBytes > 0L
    val byteProgress = if (hasByteProgress) {
        (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val byteProgressPrefix = if (phase.contains("保存") || phase.contains("上传") || phase.contains("Upload", ignoreCase = true)) {
        stringResource(R.string.sync_progress_uploaded)
    } else {
        stringResource(R.string.sync_progress_downloaded)
    }
    val displayPhase = localizeSyncPhase(context, phase)
    val displayDetail = localizeSyncMessage(context, detail.ifBlank { statusMessage })
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isDark) DarkBg else LightBg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isSyncing) {
                val spin by rememberInfiniteTransition(label = "syncProgressSpin").animateFloat(
                    initialValue = 0f,
                    targetValue = -360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "syncProgressRotation"
                )
                Icon(
                    imageVector = Icons.Filled.Sync,
                    contentDescription = stringResource(R.string.sync_progress_status_cd),
                    tint = accent,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = spin }
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.CloudQueue,
                    contentDescription = stringResource(R.string.sync_progress_status_cd),
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSyncing) displayPhase else if (pending) stringResource(R.string.sync_progress_pending) else stringResource(R.string.sync_progress_idle),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (total > 0) {
                Text(
                    text = "$step/$total",
                    fontSize = 11.sp,
                    color = if (isDark) TextGray else TextMuted
                )
            }
        }
        if (total > 0) {
            LinearProgressIndicator(
                progress = { (step.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.18f)
            )
        }
        if (hasByteProgress) {
            LinearProgressIndicator(
                progress = { byteProgress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                color = accent.copy(alpha = 0.82f),
                trackColor = accent.copy(alpha = 0.14f)
            )
            Text(
                text = "$byteProgressPrefix ${formatStorageBytes(transferredBytes)} / ${formatStorageBytes(totalBytes)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) TextGray else TextMuted
            )
        }
        Text(
            text = displayDetail,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = if (isDark) TextGray else TextMuted
        )
        if (timingText.isNotBlank()) {
            Text(
                text = timingText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
        if (isSyncing && onCancel != null) {
            Button(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = (if (isDark) NeonRed else Color(0xFFD32F2F)).copy(alpha = 0.92f),
                    contentColor = Color.White
                )
            ) {
                Icon(imageVector = Icons.Filled.Cancel, contentDescription = stringResource(R.string.sync_progress_cancel_btn), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.sync_progress_cancel_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        } else if (!isSyncing && onRetry != null) {
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = if (isDark) DarkBg else Color.White
                )
            ) {
                Icon(imageVector = Icons.Filled.CloudSync, contentDescription = stringResource(R.string.sync_progress_retry_btn), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(if (pending) R.string.sync_progress_sync_pending_btn else R.string.sync_progress_retry_btn),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun SyncHistoryCard(
    entry: SyncHistoryEntry,
    expanded: Boolean,
    isDark: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val statusColor = when (entry.status) {
        "success" -> if (isDark) NeonGreen else ForestGreen
        "warning" -> if (isDark) Color(0xFFFFB74D) else WarmOrange
        "error" -> if (isDark) NeonRed else Color.Red
        else -> if (isDark) NeonCyan else GoldPrimary
    }
    val localCount = entry.localChanges.size
    val remoteCount = entry.remoteChanges.size
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isDark) DarkBg else LightBg)
            .clickable { onToggle() }
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatSyncTime(context, entry.finishedAt),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizeSyncMessage(context, entry.message),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = if (isDark) TextGray else TextMuted,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.sync_history_counts, localCount, remoteCount),
                    fontSize = 10.sp,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold
                )
                if (entry.durationMs > 0L) {
                    Text(
                        text = stringResource(R.string.sync_history_duration, formatSyncDuration(context, entry.durationMs)),
                        fontSize = 10.sp,
                        color = if (isDark) TextGray else TextMuted
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = stringResource(R.string.sync_history_expand_cd),
                    tint = if (isDark) TextGray else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (entry.downloadedFiles.isNotEmpty()) {
                    SyncFileLine(stringResource(R.string.sync_history_read_files), entry.downloadedFiles.joinToString(", "), isDark)
                }
                if (entry.uploadedFile.isNotBlank()) {
                    SyncFileLine(stringResource(R.string.sync_history_saved_file), entry.uploadedFile, isDark)
                }
                ChangeGroup(title = stringResource(R.string.sync_history_local_changes), changes = entry.localChanges, isDark = isDark)
                ChangeGroup(title = stringResource(R.string.sync_history_remote_changes), changes = entry.remoteChanges, isDark = isDark)
            }
        }
    }
}

@Composable
fun SyncFileLine(label: String, value: String, isDark: Boolean) {
    Column {
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (isDark) NeonCyan else GoldPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = if (isDark) TextGray else TextMuted
        )
    }
}

@Composable
fun ChangeGroup(title: String, changes: List<CardChangeDetail>, isDark: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$title (${changes.size})",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (changes.isEmpty()) {
            Text(
                text = stringResource(R.string.common_none),
                fontSize = 10.sp,
                color = if (isDark) TextGray else TextMuted
            )
        } else {
            changes.forEach { change ->
                ChangeItem(change = change, isDark = isDark)
            }
        }
    }
}

@Composable
fun ChangeItem(change: CardChangeDetail, isDark: Boolean) {
    val context = LocalContext.current
    val emptyLabel = stringResource(R.string.common_empty)
    val color = when (change.kind) {
        "added" -> if (isDark) NeonGreen else ForestGreen
        "deleted" -> if (isDark) NeonRed else Color.Red
        else -> if (isDark) NeonCyan else GoldPrimary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.08f))
            .padding(8.dp)
    ) {
        Text(
            text = "${changeKindText(context, change.kind)}: ${change.cardName}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            lineHeight = 15.sp
        )
        change.fields.forEach { field ->
            Text(
                text = "${field.label}: ${field.oldValue.ifBlank { emptyLabel }} -> ${field.newValue.ifBlank { emptyLabel }}",
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
            )
        }
    }
}

private fun localizeSyncPhase(context: Context, phase: String): String = when {
    phase == "空闲" -> context.getString(R.string.sync_phase_idle)
    phase.contains("检查") || phase.contains("连接") -> context.getString(R.string.sync_phase_checking)
    phase.contains("下载") || phase.contains("读取") -> context.getString(R.string.sync_phase_downloading)
    phase.contains("合并") -> context.getString(R.string.sync_phase_merging)
    phase.contains("上传") || phase.contains("保存") -> context.getString(R.string.sync_phase_uploading)
    phase.contains("完成") -> context.getString(R.string.sync_phase_done)
    phase.contains("暂停") -> context.getString(R.string.sync_phase_paused)
    phase.contains("终止") -> context.getString(R.string.sync_phase_cancelled)
    phase.contains("失败") -> context.getString(R.string.sync_phase_failed)
    else -> phase
}

private fun localizeSyncMessage(context: Context, message: String): String = when {
    message.startsWith("未配置云同步") -> context.getString(R.string.sync_msg_unconfigured)
    message.startsWith("WebDAV 配置不完整") -> context.getString(R.string.sync_msg_incomplete)
    message == "云同步配置已保存" -> context.getString(R.string.sync_msg_config_saved)
    message.startsWith("同步记录暂时无法读取") -> context.getString(R.string.sync_msg_history_load_error)
    message.startsWith("本机卡片已载入，同步配置暂时无法读取") -> context.getString(R.string.sync_msg_config_load_error)
    message.startsWith("未能读取本机数据") -> context.getString(R.string.sync_msg_local_load_error)
    message.startsWith("应用已锁定") -> context.getString(R.string.sync_msg_locked)
    message.contains("手动终止") -> context.getString(R.string.sync_msg_cancelled)
    message.contains("仅 Wi") && message.contains("暂停") -> context.getString(R.string.sync_msg_wifi_only_paused)
    message.contains("无网络") -> context.getString(R.string.sync_msg_no_network)
    message == "云端同步完成" || message == "同步完成" -> context.getString(R.string.sync_msg_success)
    else -> message
}

fun changeKindText(context: Context, kind: String): String = when (kind) {
    "added" -> context.getString(R.string.sync_change_added)
    "deleted" -> context.getString(R.string.sync_change_deleted)
    "modified" -> context.getString(R.string.sync_change_modified)
    else -> context.getString(R.string.sync_change_other)
}

fun formatSyncTime(context: Context, value: String): String {
    return SyncTime.formatLocalDateTime(value, fallback = context.getString(R.string.sync_time_unknown))
}

fun formatSyncDuration(context: Context, durationMs: Long): String {
    val totalSeconds = ((durationMs.coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> context.getString(R.string.sync_duration_hms, hours, minutes, seconds)
        minutes > 0L -> context.getString(R.string.sync_duration_ms, minutes, seconds)
        else -> context.getString(R.string.sync_duration_s, seconds)
    }
}

// 公用分区通过标题、间距和分隔线建立层级，避免嵌套卡片。

@Composable
fun DetailSection(
    title: String,
    isCollapsible: Boolean = false,
    initialExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    WalletSection(title, !isCollapsible || expanded,
        if (isCollapsible) ({ expanded = it }) else null, content)
}

// =============================================================================
// 🛡️ 智能高保真卡组织徽标绘制系统
// =============================================================================

/**
 * 智能判定卡组织
 */
fun getCardBrand(cardNumber: String, level: String = ""): String {
    val network = com.example.creditcard.ui.wallet.WalletNetwork.fromCard(cardNumber, level)
    return when (network) {
        com.example.creditcard.ui.wallet.WalletNetwork.AMEX -> "Amex"
        com.example.creditcard.ui.wallet.WalletNetwork.UNKNOWN -> "Unknown"
        else -> network.label
    }
}

/**
 * 实时卡号遮罩格式化（显示末四位，其余星号遮罩，用于主列表防窥）
 */
fun formatMaskedCardNumber(rawNum: String): String {
    val clean = rawNum.replace(" ", "")
    if (clean.length < 4) return "••••  ••••  ••••  ••••"
    val lastFour = clean.takeLast(4)
    return "••••  ••••  ••••  $lastFour"
}

/**
 * 完整卡号分段格式化（每4位加两个空格，用于表单或详情显示）
 */
fun formatSpacingCardNumber(rawNum: String): String {
    val clean = rawNum.replace(" ", "")
    return clean.chunked(4).joinToString("  ")
}

private fun formatWalletCurrencyAmount(currency: String, value: Double): String {
    val currencyCode = currency.trim().uppercase(java.util.Locale.ROOT)
    val symbol = when (currencyCode) {
        "CNY", "JPY" -> "¥"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "HKD" -> "HK$"
        "MOP" -> "MOP$"
        "TWD" -> "NT$"
        "SGD" -> "S$"
        "AUD" -> "A$"
        "CAD" -> "C$"
        else -> ""
    }
    val formattedNumber = if (value % 1.0 == 0.0) {
        String.format(java.util.Locale.US, "%,.0f", value)
    } else {
        String.format(java.util.Locale.US, "%,.2f", value)
    }
    val amountText = "$symbol$formattedNumber"
    return listOf(currencyCode, amountText).filter { it.isNotBlank() }.joinToString(" ")
}

/**
 * 卡组织标识使用统一的低对比文字徽标，避免伪造官方标识的视觉误差。
 */
@Composable
fun CardBrandBadge(brand: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = when (brand) {
                "UnionPay" -> "UNIONPAY"
                "Mastercard" -> "MASTERCARD"
                "Unknown" -> "CARD"
                else -> brand.uppercase()
            },
            color = Color.White,
            fontWeight = FontWeight.Medium,
            fontSize = 9.sp,
            letterSpacing = 0.4.sp
        )
    }
}

// =============================================================================
// 🥇 优惠用卡核心算法与面板渲染组件追加区
// =============================================================================

/**
 * 智能计算信用卡的免息期天数。
 *
 * @param card 信用卡数据
 * @param today 今天日期，方便进行单体测试或多边界检验（默认为 LocalDate.now()）
 * @return 免息天数；如果卡片账单日或还款日未设置/非法，则返回 -1
 */
fun calculateInterestFreeDays(card: SharedCard, today: LocalDate = LocalDate.now()): Int =
    WalletCardRules.interestFreeDays(card, today)

@Composable
fun BestUsagePanel(
    cards: List<SharedCard>,
    isDark: Boolean,
    onConfigureCard: (String) -> Unit,
    onBack: () -> Unit
) {
    val today = LocalDate.now()
    val creditCards = remember(cards) { cards.filter { it.cardCategory != "debit" } }
    
    // 过滤出能够计算免息期的信用卡并按天数降序排序
    val validCards = creditCards.map { card ->
        card to calculateInterestFreeDays(card, today)
    }.filter { it.second != -1 }
     .sortedByDescending { it.second }

    // 过滤出未配置账单信息的信用卡
    val invalidCards = creditCards.filter { card ->
        calculateInterestFreeDays(card, today) == -1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) DarkBg else LightBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = if (isDark) NeonCyan else GoldPrimary
            AppBackButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.common_back_to_tools),
                tint = accent,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = accent.copy(alpha = 0.34f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.usage_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = if (isDark) TextWhite else TextDark,
                modifier = Modifier.weight(1f)
            )
        }

        // 核心滚动区域
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (creditCards.isEmpty()) {
                item {
                    EmptyCardsState(isDark = isDark)
                }
            } else if (validCards.isEmpty() && invalidCards.isNotEmpty()) {
                item {
                    NoConfiguredCardsState(isDark = isDark)
                }
            } else {
                itemsIndexed(validCards, key = { _, pair -> pair.first.id }) { index, (card, days) ->
                    BestUsageCardTile(
                        card = card,
                        days = days,
                        rank = index + 1,
                        isDark = isDark,
                        onClick = { onConfigureCard(card.id) }
                    )
                }
            }

            // 待配置折叠区域
            if (invalidCards.isNotEmpty()) {
                item {
                    InvalidCardsCollapseSection(
                        invalidCards = invalidCards,
                        isDark = isDark,
                        onConfigureCard = onConfigureCard
                    )
                }
            }
        }
    }
}

@Composable
fun BestUsageCardTile(
    card: SharedCard,
    days: Int,
    rank: Int,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val brand = getCardBrand(card.cardNumber, card.level)
    val gradientBrush = when (brand) {
        "Visa" -> Brush.linearGradient(listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)))
        "Mastercard" -> Brush.linearGradient(listOf(Color(0xFF373B44), Color(0xFF4286f4)))
        "Amex" -> Brush.linearGradient(listOf(Color(0xFF11998e), Color(0xFF38ef7d)))
        "UnionPay" -> Brush.linearGradient(listOf(Color(0xFF8A2387), Color(0xFFE94057), Color(0xFFF27121)))
        "JCB" -> Brush.linearGradient(listOf(Color(0xFF1F1C2C), Color(0xFF928DAB)))
        "Discover" -> Brush.linearGradient(listOf(Color(0xFFF000FF), Color(0xFF7B00FF)))
        else -> Brush.linearGradient(listOf(Color(0xFF1F1C2C), Color(0xFF928DAB)))
    }

    val borderStroke = when (rank) {
        1 -> BorderStroke(
            2.5.dp, 
            Brush.linearGradient(
                listOf(
                    if (isDark) NeonCyan else GoldPrimary, 
                    if (isDark) NeonPurple else NavySecondary
                )
            )
        )
        2 -> BorderStroke(
            1.5.dp, 
            Brush.linearGradient(
                listOf(
                    if (isDark) NeonPurple else NavySecondary,
                    if (isDark) NeonCyan else Color(0xFFB6C2CF)
                )
            )
        )
        3 -> BorderStroke(
            1.5.dp, 
            Brush.linearGradient(
                listOf(
                    if (isDark) NeonGreen else ForestGreen,
                    if (isDark) NeonCyan else Color(0xFFE2E8F0)
                )
            )
        )
        else -> null
    }

    val containerShape = RoundedCornerShape(18.dp)
    
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .let {
                if (borderStroke != null) {
                    it.border(borderStroke, containerShape)
                } else {
                    it
                }
            }
            .clip(containerShape)
            .background(if (isDark) DarkCardBg.copy(alpha = 0.85f) else LightCardBg)
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 推荐顺位徽章与免息期天数 Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val badgeColor = when (rank) {
                        1 -> if (isDark) NeonCyan else GoldPrimary
                        2 -> if (isDark) NeonPurple else NavySecondary
                        3 -> if (isDark) NeonGreen else ForestGreen
                        else -> if (isDark) TextGray else TextMuted
                    }
                    val badgeText = when (rank) {
                        1 -> stringResource(R.string.usage_rank_1)
                        2 -> stringResource(R.string.usage_rank_2)
                        3 -> stringResource(R.string.usage_rank_3)
                        else -> stringResource(R.string.usage_rank_n, rank)
                    }
                    
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(30.dp))
                            .background(badgeColor.copy(alpha = 0.15f))
                            .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(30.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.usage_days_prefix),
                        fontSize = 11.sp,
                        color = if (isDark) TextGray else TextMuted,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    Text(
                        text = days.toString(),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = when (rank) {
                            1 -> if (isDark) NeonCyan else GoldPrimary
                            2 -> if (isDark) NeonPurple else NavySecondary
                            3 -> if (isDark) NeonGreen else ForestGreen
                            else -> if (isDark) TextWhite else TextDark
                        }
                    )
                    Text(
                        text = stringResource(R.string.usage_days_suffix),
                        fontSize = 11.sp,
                        color = if (isDark) TextGray else TextMuted,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 100.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(gradientBrush)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = card.bank.ifEmpty { stringResource(R.string.common_bank_fallback) },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (card.alias.isNotEmpty()) {
                        Text(
                            text = card.alias,
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = formatMaskedCardNumber(card.cardNumber),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    CardBrandBadge(brand = brand)
                    Spacer(modifier = Modifier.height(10.dp))
                    WalletMetalEmvChip(showContactless = false)
                }
            }

            val billDateInt = card.accountBillDate.toIntOrNull() ?: 0
            val dueDateInt = card.dueDate.toIntOrNull() ?: 0
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f))
                    .border(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        Text(
                            text = stringResource(R.string.usage_bill_day),
                            fontSize = 10.sp,
                            color = if (isDark) TextGray else TextMuted
                        )
                        Text(
                            text = if (billDateInt > 0) stringResource(R.string.common_monthly_day, billDateInt) else stringResource(R.string.common_not_set),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) TextWhite else TextDark
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.usage_due_day),
                            fontSize = 10.sp,
                            color = if (isDark) TextGray else TextMuted
                        )
                        Text(
                            text = if (dueDateInt > 0) stringResource(R.string.common_monthly_day, dueDateInt) else stringResource(R.string.common_not_set),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) TextWhite else TextDark
                        )
                    }
                }

                if (card.limit > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.usage_credit_limit),
                            fontSize = 10.sp,
                            color = if (isDark) TextGray else TextMuted
                        )
                        Text(
                            text = formatWalletCurrencyAmount(card.type, card.limit),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) NeonCyan else GoldPrimary
                        )
                    }
                }
            }

            if (rank == 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background((if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.08f))
                        .border(0.5.dp, (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = stringResource(R.string.usage_tip_cd),
                            tint = if (isDark) NeonCyan else GoldPrimary,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.usage_tip_title),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) NeonCyan else GoldPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.usage_tip_body, days),
                                fontSize = 10.sp,
                                color = if (isDark) TextWhite.copy(alpha = 0.85f) else TextDark.copy(alpha = 0.85f),
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyCardsState(isDark: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) DarkCardBg else LightCardBg)
            .border(1.dp, (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CreditCardOff,
                contentDescription = stringResource(R.string.usage_empty_cd),
                tint = if (isDark) NeonCyan else GoldPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.usage_empty_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) TextWhite else TextDark
            )
            Text(
                text = stringResource(R.string.usage_empty_body),
                fontSize = 12.sp,
                color = if (isDark) TextGray else TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun NoConfiguredCardsState(isDark: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) DarkCardBg else LightCardBg)
            .border(1.dp, (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = stringResource(R.string.usage_unconfigured_cd),
                tint = if (isDark) NeonCyan else GoldPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.usage_unconfigured_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) TextWhite else TextDark
            )
            Text(
                text = stringResource(R.string.usage_unconfigured_body),
                fontSize = 12.sp,
                color = if (isDark) TextGray else TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun InvalidCardsCollapseSection(
    invalidCards: List<SharedCard>,
    isDark: Boolean,
    onConfigureCard: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) DarkCardBg.copy(alpha = 0.5f) else LightCardBg.copy(alpha = 0.8f))
            .border(
                0.5.dp, 
                (if (isDark) TextGray else TextMuted).copy(alpha = 0.15f), 
                RoundedCornerShape(14.dp)
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = stringResource(R.string.usage_unconfigured_cd),
                    tint = if (isDark) NeonPurple else NavySecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.usage_unconfigured_section, invalidCards.size),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) TextWhite else TextDark
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = stringResource(R.string.common_expand_collapse),
                tint = if (isDark) TextGray else TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                invalidCards.forEach { card ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.01f))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.bank.ifEmpty { stringResource(R.string.common_bank_fallback) },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) TextWhite else TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = card.alias.ifEmpty { stringResource(R.string.common_unnamed_alias) },
                                fontSize = 10.sp,
                                color = if (isDark) TextGray else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        
                        Button(
                            onClick = { onConfigureCard(card.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = (if (isDark) NeonPurple else NavySecondary).copy(alpha = 0.15f),
                                contentColor = if (isDark) NeonPurple else NavySecondary
                            ),
                            border = BorderStroke(
                                0.5.dp, 
                                (if (isDark) NeonPurple else NavySecondary).copy(alpha = 0.5f)
                            )
                        ) {
                            Text(stringResource(R.string.usage_configure_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHelpPanel(
    onBack: () -> Unit
) {
    val faqs = listOf(
        R.string.help_q1 to R.string.help_a1,
        R.string.help_q2 to R.string.help_a2,
        R.string.help_q3 to R.string.help_a3,
        R.string.help_q4 to R.string.help_a4,
        R.string.help_q5 to R.string.help_a5
    )
    var expandedIndex by remember { mutableStateOf<Int?>(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.help_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                AppBackButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.common_back_to_settings)
                )
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        faqs.forEachIndexed { index, (qRes, aRes) ->
                            val isExpanded = expandedIndex == index
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedIndex = if (isExpanded) null else index
                                    }
                                    .padding(horizontal = 16.dp, vertical = 15.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isExpanded) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isExpanded) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = stringResource(qRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = stringResource(R.string.common_expand_collapse),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp, start = 38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = stringResource(aRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 19.sp
                                        )
                                    }
                                }
                            }
                            if (index < faqs.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 54.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAboutPanel(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val currentIcon by AppIconManager.currentIcon.collectAsState()
    val aboutItems = listOf(
        Triple(Icons.Outlined.Lock, R.string.about_local, R.string.about_local_desc),
        Triple(Icons.Outlined.PhotoCamera, R.string.about_scan, R.string.about_scan_desc),
        Triple(Icons.Outlined.CloudDone, R.string.about_cloud, R.string.about_cloud_desc),
        Triple(Icons.Outlined.SystemUpdate, R.string.update_title, R.string.about_update_desc)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.settings_about),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = { AppBackButton(onBack) },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(currentIcon.previewRes),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.update_current, version),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.about_privacy)) {
                    aboutItems.forEachIndexed { index, (icon, titleRes, bodyRes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(bodyRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        if (index < aboutItems.lastIndex) {
                            SettingsRowDivider()
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPrivacyPanel(
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var hasCamera by remember { mutableStateOf(isPermissionGranted(context, Manifest.permission.CAMERA)) }
    var hasNotification by remember { mutableStateOf(isNotificationPermissionGranted(context)) }

    fun refreshPermissionStates() {
        hasCamera = isPermissionGranted(context, Manifest.permission.CAMERA)
        hasNotification = isNotificationPermissionGranted(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                refreshPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCamera = isGranted
        if (!isGranted) {
            Toast.makeText(context, resources.getString(R.string.privacy_toast_camera_denied), Toast.LENGTH_LONG).show()
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotification = isNotificationPermissionGranted(context) || isGranted
        if (!isGranted) {
            Toast.makeText(context, resources.getString(R.string.privacy_toast_notif_denied), Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.privacy_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                AppBackButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.common_back_to_settings)
                )
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SettingsGroupCard(title = stringResource(R.string.privacy_group_manageable)) {
                    PermissionRowContent(
                        icon = Icons.Outlined.PhotoCamera,
                        name = stringResource(R.string.privacy_perm_camera_title),
                        description = stringResource(R.string.privacy_perm_camera_desc),
                        isGranted = hasCamera,
                        isDark = isDark,
                        onRequestPermission = {
                            cameraLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onRevokePermission = {
                            if (revokeSelfPermissionOrOpenSettings(context, Manifest.permission.CAMERA)) {
                                hasCamera = false
                            }
                        }
                    )
                    SettingsRowDivider()
                    PermissionRowContent(
                        icon = Icons.Outlined.Notifications,
                        name = stringResource(R.string.privacy_perm_notif_title),
                        description = stringResource(R.string.privacy_perm_notif_desc),
                        isGranted = hasNotification,
                        isDark = isDark,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openNotificationSettings(context)
                            }
                        },
                        onRevokePermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                if (revokeSelfPermissionOrOpenSettings(context, Manifest.permission.POST_NOTIFICATIONS)) {
                                    hasNotification = false
                                }
                            } else {
                                openNotificationSettings(context)
                            }
                        }
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.privacy_group_transparent)) {
                    PermissionRowContent(
                        icon = Icons.Outlined.Nfc,
                        name = stringResource(R.string.privacy_perm_nfc_title),
                        description = stringResource(R.string.privacy_perm_nfc_desc),
                        isGranted = true,
                        isDark = isDark
                    )
                    SettingsRowDivider()
                    PermissionRowContent(
                        icon = Icons.Outlined.Vibration,
                        name = stringResource(R.string.privacy_perm_vibration_title),
                        description = stringResource(R.string.privacy_perm_vibration_desc),
                        isGranted = true,
                        isDark = isDark
                    )
                    SettingsRowDivider()
                    PermissionRowContent(
                        icon = Icons.Outlined.Language,
                        name = stringResource(R.string.privacy_perm_network_title),
                        description = stringResource(R.string.privacy_perm_network_desc),
                        isGranted = true,
                        isDark = isDark
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PermissionRowContent(
    icon: ImageVector,
    name: String,
    description: String,
    isGranted: Boolean,
    isDark: Boolean,
    onRequestPermission: (() -> Unit)? = null,
    onRevokePermission: (() -> Unit)? = null
) {
    val okColor = if (isDark) NeonGreen else ForestGreen
    val warnColor = if (isDark) NeonRed else WarmOrange
    val statusColor = if (isGranted) okColor else warnColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(if (isGranted) R.string.privacy_status_granted else R.string.privacy_status_denied),
                    color = statusColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp,
            modifier = Modifier.padding(start = 46.dp)
        )

        if (isGranted && onRevokePermission != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 46.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onRevokePermission,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_action_revoke),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        } else if (!isGranted && onRequestPermission != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 46.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onRequestPermission,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_action_request),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

private fun isPermissionGranted(context: Context, permission: String): Boolean {
    return androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        permission
    ) == PackageManager.PERMISSION_GRANTED
}

private fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        isPermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}

private fun revokeSelfPermissionOrOpenSettings(
    context: Context,
    permission: String
): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return try {
            context.revokeSelfPermissionOnKill(permission)
            Toast.makeText(
                context,
                context.getString(R.string.privacy_toast_revoked),
                Toast.LENGTH_LONG
            ).show()
            true
        } catch (e: Exception) {
            Toast.makeText(context, context.getString(R.string.privacy_toast_open_settings), Toast.LENGTH_LONG).show()
            openAppDetailsSettings(context)
            false
        }
    }

    Toast.makeText(context, context.getString(R.string.privacy_toast_open_settings), Toast.LENGTH_LONG).show()
    openAppDetailsSettings(context)
    return false
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }
}
