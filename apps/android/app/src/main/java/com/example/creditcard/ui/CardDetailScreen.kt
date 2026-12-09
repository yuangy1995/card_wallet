package com.example.creditcard.ui

import com.example.creditcard.ui.wallet.*

import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.creditcard.R
import com.example.creditcard.ui.components.WalletSection
import com.example.creditcard.ui.main.calculateInterestFreeDays
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.example.creditcard.data.CardImageAsset
import androidx.activity.OnBackPressedCallback
import androidx.activity.ComponentActivity
import com.example.creditcard.data.DatabaseHelper
import com.example.creditcard.data.SharedCard
import com.example.creditcard.theme.*
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.utils.AnnualFeeDetectionKind
import com.example.creditcard.utils.CardImageCodec
import com.example.creditcard.utils.CardExpiryStatus
import com.example.creditcard.utils.CardReminderRules
import com.example.creditcard.utils.SyncCoordinator
import com.example.creditcard.utils.ThemeManager
import com.example.creditcard.utils.CardScanProgressManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    cardId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity

    // 直接将 OnBackPressedCallback 注册到主 Activity 的 OnBackPressedDispatcher 上，
    // 彻底解决局部 OnBackPressedDispatcher 链接失效导致的全面屏返回闪退问题
    DisposableEffect(activity) {
        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                onBack()
            }
        }
        activity?.onBackPressedDispatcher?.addCallback(backCallback)
        onDispose {
            backCallback.remove()
        }
    }
    val isDark by ThemeManager.isDarkTheme.collectAsState()
    
    // 优先订阅同步流中的实时卡片数据，编辑返回后可立即刷新；冷测试场景下安全兜底查库。
    val appContext = context.applicationContext
    val allCards by SyncCoordinator.cardsFlow.collectAsState()
    val flowCard = remember(allCards, cardId) { allCards.firstOrNull { it.id == cardId } }
    val fallbackCard = remember(cardId, flowCard == null) {
        if (flowCard != null) null
        else runCatching { DatabaseHelper(appContext).use { it.getCardById(cardId) } }.getOrNull()
    }
    val card = flowCard ?: fallbackCard
    
    if (card == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.wallet_detail_missing), color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }
    val walletPreferences = rememberWalletPreferences()
    val isDebitCard = card.cardCategory == "debit"
    val cardCategoryText = stringResource(if (isDebitCard) R.string.debit_cards else R.string.credit_cards)

    // 1. 本地安全沙盒图片路径引用及加载
    val cardImageFile = remember(cardId) {
        File(File(context.filesDir, "scanned_cards"), "${cardId}.jpg")
    }
    val legacyImageExists = remember(cardImageFile) { cardImageFile.exists() }
    val hasCardImage = card.cardImages.isNotEmpty() || legacyImageExists
    var showFullscreenImage by remember { mutableStateOf(false) }
    var fullscreenImageIndex by remember { mutableStateOf(0) }

    val previewList = remember(card.cardImages, legacyImageExists) {
        val list = mutableListOf<PreviewImage>()
        card.cardImages.forEach { list.add(PreviewImage.Asset(it)) }
        if (legacyImageExists) {
            list.add(PreviewImage.LocalFile(cardImageFile))
        }
        list
    }

    Box(modifier = Modifier.fillMaxSize()) {

    // 敏感信息防窥状态控制（1Hz 秒数更新 + 独立绘制层插值，减少 20 倍重组）
    var isNumberVisible by remember { mutableStateOf(false) }
    var isCvvVisible by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(5) }
    val issuerLogo = remember(card.bank, card.country) { WalletLogoCatalog.match(card.bank, card.country) }
    val cardNetwork = remember(card.cardNumber, card.level) { WalletNetwork.fromCard(card.cardNumber, card.level) }
    val hasCvv = card.cvv.isNotBlank()
    val cvvEmptyMessage = stringResource(R.string.wallet_detail_cvv_empty)

    // 5 秒自动重新遮罩定时器（仅每秒刷新数字一次）
    LaunchedEffect(isNumberVisible, isCvvVisible) {
        if (isNumberVisible || isCvvVisible) {
            for (sec in 5 downTo 1) {
                remainingSeconds = sec
                delay(1000L)
            }
            isNumberVisible = false
            isCvvVisible = false
            remainingSeconds = 5
        }
    }

    // 删除卡片弹窗控制
    var showDeleteDialog by remember { mutableStateOf(false) }
    var mediaSectionExpanded by remember { mutableStateOf(false) }
    var benefitSectionExpanded by remember { mutableStateOf(false) }
    val interestFreeDays = remember(card) { if (isDebitCard) -1 else calculateInterestFreeDays(card) }
    val countryCurrencyBadge = remember(card.country, card.type) {
        listOf(card.country.trim(), card.type.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    val digits = remember(card.cardNumber) { card.cardNumber.filter { it in '0'..'9' } }
    val formattedNumber = remember(digits, isNumberVisible) {
        when {
            digits.isEmpty() -> "--"
            isNumberVisible -> digits.chunked(4).joinToString(" ")
            else -> "•••• •••• •••• ${walletLastFour(digits)}"
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = card.alias.ifBlank { stringResource(R.string.wallet_detail_title_fallback, cardCategoryText) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    AppBackButton(onClick = onBack)
                },
                actions = {
                    Surface(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.padding(end = 12.dp).size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.wallet_detail_delete_cd),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // 1. 黄金比例实体卡面（响应自定义金属芯片偏好与防窥展开）
            WalletCardFace(
                card = card,
                favorite = card.isFavorite,
                onFavoriteClick = {
                    SyncCoordinator.commitCardChangesAsync(
                        context,
                        listOf(card.copy(isFavorite = !card.isFavorite, lastModifyTime = System.currentTimeMillis()))
                    )
                },
                showChip = walletPreferences.state.showCardChip,
                revealNumber = isNumberVisible,
                onClick = {}
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2. 四枚高频快捷操作胶囊（内嵌丝滑环形倒计时，零布局跳动）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailQuickActionTile(
                    active = isNumberVisible,
                    label = stringResource(if (isNumberVisible) R.string.wallet_detail_action_hide else R.string.wallet_detail_action_reveal),
                    modifier = Modifier.weight(1f),
                    icon = { tint ->
                        if (isNumberVisible) {
                            WalletAnimatedCountdownRing(remainingSeconds = remainingSeconds, color = tint)
                        } else {
                            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(19.dp), tint = tint)
                        }
                    },
                    onClick = { isNumberVisible = !isNumberVisible }
                )
                DetailQuickActionTile(
                    active = false,
                    label = stringResource(R.string.wallet_detail_action_copy),
                    modifier = Modifier.weight(1f),
                    icon = { tint ->
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(19.dp), tint = tint)
                    },
                    onClick = { copyCardNumberToClipboard(context, card.cardNumber) }
                )
                DetailQuickActionTile(
                    active = isCvvVisible,
                    dimmed = !hasCvv,
                    label = if (isCvvVisible) card.cvv else stringResource(R.string.wallet_detail_action_cvv),
                    modifier = Modifier.weight(1f),
                    icon = { tint ->
                        if (isCvvVisible) {
                            WalletAnimatedCountdownRing(remainingSeconds = remainingSeconds, color = tint)
                        } else {
                            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(19.dp), tint = tint)
                        }
                    },
                    onClick = {
                        if (!hasCvv) {
                            Toast.makeText(context, cvvEmptyMessage, Toast.LENGTH_SHORT).show()
                        } else {
                            isCvvVisible = !isCvvVisible
                        }
                    }
                )
                DetailQuickActionTile(
                    active = false,
                    label = stringResource(R.string.wallet_detail_action_edit),
                    modifier = Modifier.weight(1f),
                    icon = { tint ->
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(19.dp), tint = tint)
                    },
                    onClick = { onEdit(cardId) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. 核心信息卡片：严格对齐设计图（右上国家·币种徽标 + 单行左右对齐键值表，无重复按钮）
            DetailCardBox(
                title = stringResource(R.string.wallet_detail_basic_info),
                trailing = {
                    if (countryCurrencyBadge.isNotEmpty()) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                text = countryCurrencyBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.wallet_detail_bank), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WalletBankLogo(issuerLogo, displayOrDash(card.bank), onCard = false, width = 28.dp, height = 20.dp)
                        Text(
                            text = displayOrDash(card.bank),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                DetailDivider(isDark = isDark)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.wallet_detail_network), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WalletNetworkLogo(cardNetwork, onCard = false, width = 34.dp, height = 20.dp)
                        Text(
                            text = cardNetwork.label,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                DetailDivider(isDark = isDark)

                // 单行卡号（点击直接复制，开启看卡号原地展开，保留 wallet_detail_number 独立语义节点）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.wallet_card_number),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.width(12.dp))
                    BasicText(
                        text = formattedNumber,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = digits.isNotEmpty()) { copyCardNumberToClipboard(context, card.cardNumber) }
                            .testTag("wallet_detail_number"),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
                DetailDivider(isDark = isDark)

                // 有效期 / 安全码 合并单行（点击安全码一键复制并 60 秒后自动清除剪贴板）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.wallet_detail_expiry_cvv), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    val cvvText = if (!hasCvv) "--" else if (isCvvVisible) card.cvv else "•••"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${displayOrDash(card.valid)}  ·  ",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = cvvText,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable(enabled = hasCvv) {
                                copyCvvToClipboard(context, card.cvv)
                            }
                        )
                        if (hasCvv) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.wallet_detail_cvv_copy_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { copyCvvToClipboard(context, card.cvv) }
                            )
                        }
                    }
                }
                DetailDivider(isDark = isDark)

                InfoRow(label = stringResource(R.string.wallet_detail_level), value = displayOrDash(card.level))
                DetailDivider(isDark = isDark)
                InfoRow(label = stringResource(R.string.wallet_detail_category), value = cardCategoryText)
                if (card.alias.isNotBlank()) {
                    DetailDivider(isDark = isDark)
                    InfoRow(label = stringResource(R.string.wallet_detail_alias), value = card.alias)
                }
                DetailDivider(isDark = isDark)
                InfoRow(label = stringResource(R.string.wallet_detail_modified), value = formatDateTime(card.lastModifyTime))
            }

            Spacer(modifier = Modifier.height(14.dp))

            val expiryWarning = getExpiryWarningMessage(context, card)
            if (expiryWarning != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NeonRed.copy(alpha = if (isDark) 0.14f else 0.08f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = expiryWarning,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            val annualFeeWarning = getAnnualFeeWarningMessage(context, card)
            if (!isDebitCard && annualFeeWarning != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFFFF9100).copy(alpha = 0.15f) else WarmOrange.copy(alpha = 0.1f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = annualFeeWarning,
                        color = if (isDark) Color(0xFFFDBA74) else WarmOrange,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 4. 额度与账单卡片（右上展示今日免息天数）
            if (!isDebitCard) {
                DetailCardBox(
                    title = stringResource(R.string.wallet_detail_billing_section),
                    trailing = {
                        if (interestFreeDays > 0) {
                            Text(
                                text = stringResource(R.string.wallet_detail_interest_free_today, interestFreeDays),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                ) {
                    val limitText = if (card.limit > 0.0) {
                        formatCurrencyAmount(card.type, card.limit)
                    } else {
                        "--"
                    }
                    InfoRow(label = stringResource(R.string.wallet_detail_limit), value = limitText)
                    DetailDivider(isDark = isDark)
                    InfoRow(
                        label = stringResource(R.string.wallet_detail_bill_day),
                        value = if (card.accountBillDate.isNotEmpty()) stringResource(R.string.wallet_detail_monthly_day, card.accountBillDate) else "--"
                    )
                    DetailDivider(isDark = isDark)
                    InfoRow(
                        label = stringResource(R.string.wallet_detail_due_day),
                        value = if (card.dueDate.isNotEmpty()) stringResource(R.string.wallet_detail_monthly_day, card.dueDate) else "--"
                    )
                    DetailDivider(isDark = isDark)
                    InfoRow(
                        label = stringResource(R.string.wallet_detail_next_bill),
                        value = stringResource(
                            if (card.billingDaySpendingToNextBill) R.string.wallet_detail_next_bill_yes else R.string.wallet_detail_next_bill_no
                        )
                    )
                    DetailDivider(isDark = isDark)
                    InfoRow(
                        label = stringResource(R.string.wallet_detail_shared_limit),
                        value = stringResource(
                            if (card.isSharedLimit) R.string.wallet_detail_shared_limit_yes else R.string.wallet_detail_shared_limit_no
                        )
                    )
                    DetailDivider(isDark = isDark)

                    val statusText = when (card.isQualified) {
                        "1" -> stringResource(R.string.wallet_detail_fee_qualified)
                        "2" -> stringResource(R.string.wallet_detail_fee_unqualified)
                        "3" -> stringResource(R.string.wallet_detail_fee_waived)
                        else -> "--"
                    }
                    val statusColor = when (card.isQualified) {
                        "1" -> if (isDark) NeonGreen else ForestGreen
                        "2" -> if (isDark) NeonRed else WarmOrange
                        else -> MaterialTheme.colorScheme.onSurface
                    }

                    InfoRow(label = stringResource(R.string.wallet_detail_fee_status), value = statusText, valueColor = statusColor)
                    DetailDivider(isDark = isDark)
                    InfoRow(label = stringResource(R.string.wallet_detail_fee_amount), value = annualFeeAmountText(card))
                    DetailDivider(isDark = isDark)
                    InfoRow(
                        label = stringResource(R.string.wallet_detail_next_fee_date),
                        value = if (card.nextAnnualFeeCollectionTime != null && card.isQualified != "3") formatDate(card.nextAnnualFeeCollectionTime!!) else "--"
                    )
                    DetailDivider(isDark = isDark)
                    InfoRow(label = stringResource(R.string.wallet_detail_last_raise), value = card.lastTime?.let { formatDate(it) } ?: "--")
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            // 5. 图片与附件
            if (hasCardImage) {
                CollapsibleDetailSection(
                    title = stringResource(R.string.wallet_detail_media),
                    expanded = mediaSectionExpanded,
                    onExpandedChange = { mediaSectionExpanded = it }
                ) {
                    Text(
                        text = stringResource(
                            R.string.wallet_detail_media_summary,
                            previewList.size,
                            formatFileSize(previewList.sumOf { previewByteSize(it) })
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        previewList.forEachIndexed { index, preview ->
                            MediaThumbnail(
                                preview = preview,
                                index = index,
                                total = previewList.size,
                                isDark = isDark,
                                onClick = {
                                    fullscreenImageIndex = index
                                    showFullscreenImage = true
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            // 5. 附加权益与备注区块
            CollapsibleDetailSection(
                title = stringResource(R.string.wallet_detail_notes_section),
                expanded = benefitSectionExpanded,
                onExpandedChange = { benefitSectionExpanded = it }
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(
                        text = stringResource(if (isDebitCard) R.string.wallet_detail_equity else R.string.wallet_detail_fee_equity),
                        color = if (isDark) TextGray else TextMuted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = displayOrDash(card.equity),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 14.sp
                    )
                }

                HorizontalDivider(
                    color = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.05f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(stringResource(R.string.wallet_detail_remark), color = if (isDark) TextGray else TextMuted, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = displayOrDash(card.remark),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // 确认删除警告弹窗
    if (showDeleteDialog) {
        val deletedToast = stringResource(R.string.wallet_detail_deleted)
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.wallet_detail_delete_title)) },
            text = { Text(stringResource(R.string.wallet_detail_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        if (cardImageFile.exists()) {
                            cardImageFile.delete()
                        }
                        SyncCoordinator.commitCardDelete(context, cardId)
                        Toast.makeText(context, deletedToast, Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.wallet_detail_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }

    // 2. 全屏大图预览模态 Dialog (支持捏合缩放、双击还原与左右Pager滑动)
    if (showFullscreenImage && previewList.isNotEmpty()) {
        val pagerState = rememberPagerState(
            initialPage = fullscreenImageIndex.coerceIn(0, previewList.lastIndex),
            pageCount = { previewList.size }
        )
        val pagerScope = rememberCoroutineScope()
        Dialog(
            onDismissRequest = { showFullscreenImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                // 顶层整体的背景轻触关闭
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showFullscreenImage = false }
                )

                // 监控全局图片缩放因子，若被放大，锁定左右划页；翻页后自动复位缩放锁。
                var isZoomed by remember { mutableStateOf(false) }
                LaunchedEffect(pagerState.currentPage) {
                    isZoomed = false
                }

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isZoomed,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val previewImg = previewList[page]
                    val decodeState by produceState<Pair<Boolean, android.graphics.Bitmap?>>(false to null, previewImg) {
                        value = false to null
                        val decoded = withContext(Dispatchers.IO) { decodePreviewBitmap(previewImg) }
                        value = true to decoded
                    }
                    val (decoded, bitmap) = decodeState

                    when {
                        bitmap != null -> {
                            ZoomableImage(
                                bitmap = bitmap,
                                contentDescription = stringResource(R.string.detail_preview_image_cd, page + 1),
                                onScaleChanged = { scale: Float ->
                                    isZoomed = scale > 1f
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            )
                        }
                        !decoded -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                            }
                        }
                        else -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.wallet_detail_media_load_failed), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (previewList.size > 1) {
                    IconButton(
                        onClick = {
                            isZoomed = false
                            pagerScope.launch {
                                val target = if (pagerState.currentPage == 0) previewList.lastIndex else pagerState.currentPage - 1
                                pagerState.animateScrollToPage(target)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                            .size(46.dp)
                            .background(Color.Black.copy(alpha = 0.48f), CircleShape)
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.detail_prev_image_cd), tint = Color.White)
                    }

                    IconButton(
                        onClick = {
                            isZoomed = false
                            pagerScope.launch {
                                val target = if (pagerState.currentPage == previewList.lastIndex) 0 else pagerState.currentPage + 1
                                pagerState.animateScrollToPage(target)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp)
                            .size(46.dp)
                            .background(Color.Black.copy(alpha = 0.48f), CircleShape)
                    ) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.detail_next_image_cd), tint = Color.White)
                    }
                }

                // 底部指示器 (如: 1 / 3)
                if (previewList.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${previewList.size}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // 3. Glassmorphism 冲突录入流转决策引导悬浮条
    if (CardScanProgressManager.isPendingScan) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (isDark) Color(0xF21E293B) else Color(0xF9F1F5F9),
                    shape = RoundedCornerShape(18.dp)
                )
                .border(
                    width = 1.dp,
                    color = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.3f),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Nfc,
                        contentDescription = stringResource(R.string.detail_scan_pending_cd),
                        tint = if (isDark) NeonCyan else GoldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.detail_scan_pending_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (isDark) NeonCyan else GoldPrimary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.detail_scan_pending_body),
                    fontSize = 12.sp,
                    color = if (isDark) TextGray else TextMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDark) NeonCyan else GoldPrimary
                        ),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.detail_scan_pending_accept), fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            CardScanProgressManager.isRejectedFromDetail = true
                            onBack()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isDark) NeonCyan else GoldPrimary
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.detail_scan_pending_reject))
                    }
                }
            }
        }
    }
}
}

@Composable
private fun DetailQuickActionTile(
    active: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit
) {
    val contentTint = when {
        active -> MaterialTheme.colorScheme.onPrimary
        dimmed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
        ) {
            icon(contentTint)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DetailCardBox(
    title: String,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                trailing()
            }
            DetailDivider(isDark = false)
            content()
        }
    }
}

@Composable
private fun DetailDivider(isDark: Boolean) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.75f),
        thickness = 0.8.dp
    )
}

@Composable
private fun MediaThumbnail(
    preview: PreviewImage,
    index: Int,
    total: Int,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val decodeState by produceState<Pair<Boolean, android.graphics.Bitmap?>>(false to null, preview) {
        value = false to null
        val decoded = withContext(Dispatchers.IO) { decodePreviewBitmap(preview, thumbnail = true) }
        value = true to decoded
    }
    val (decoded, bitmap) = decodeState

    Column(
        modifier = Modifier.width(170.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.586f)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isDark) DarkBg else Color(0xFFF8FAFC))
                .border(
                    width = 1.dp,
                    color = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onClick)
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                bitmap != null -> {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.detail_card_image_cd, index + 1),
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(9.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }
                !decoded -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = if (isDark) NeonCyan else GoldPrimary
                    )
                }
                else -> {
                    Text(stringResource(R.string.wallet_detail_media_unavailable), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Color.Black.copy(alpha = 0.62f), shape = RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text("${index + 1}/$total", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        val fallbackImageName = stringResource(R.string.detail_image_fallback_name, index + 1)
        val unknownText = stringResource(R.string.common_unknown)
        Text(
            text = previewName(preview, fallbackImageName),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.detail_upload_time, formatPreviewUploadTime(preview, unknownText)),
            color = if (isDark) TextGray else TextMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
        Text(
            text = stringResource(R.string.detail_file_size, formatFileSize(previewByteSize(preview))),
            color = if (isDark) TextGray else TextMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
fun CollapsibleDetailSection(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    WalletSection(title, expanded, onExpandedChange, content)
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onBackground
) {
    val isDark by ThemeManager.isDarkTheme.collectAsState()
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (isDark) TextGray else TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

private fun formatDate(epochMillis: Long): String {
    return SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(Date(epochMillis))
}

private fun formatDateTime(epochMillis: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(Date(epochMillis))
}

private val sensitiveClipboardHandler = android.os.Handler(android.os.Looper.getMainLooper())
private var pendingClipboardClearRunnable: Runnable? = null

private fun copySensitiveToClipboard(
    context: android.content.Context,
    label: String,
    value: String,
    toastMessage: String
) {
    val appContext = context.applicationContext
    val clipboard = appContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    val clip = android.content.ClipData.newPlainText(label, value).apply {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            description.extras = android.os.PersistableBundle().apply {
                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
    }
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()

    // 60 秒后仅在剪贴板内容仍为本次复制的敏感值时自动清除
    pendingClipboardClearRunnable?.let(sensitiveClipboardHandler::removeCallbacks)
    val clearTask = Runnable {
        runCatching {
            val currentText = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            if (currentText == value) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    clipboard.clearPrimaryClip()
                } else {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
                }
            }
        }
    }
    pendingClipboardClearRunnable = clearTask
    sensitiveClipboardHandler.postDelayed(clearTask, 60_000L)
}

private fun copyCardNumberToClipboard(context: android.content.Context, cardNumber: String) {
    val cleanNumber = cardNumber.filter { it.isDigit() }
    if (cleanNumber.isBlank()) {
        Toast.makeText(context, context.getString(R.string.wallet_detail_copy_empty), Toast.LENGTH_SHORT).show()
        return
    }
    copySensitiveToClipboard(
        context = context,
        label = context.getString(R.string.wallet_card_number),
        value = cleanNumber,
        toastMessage = context.getString(R.string.wallet_detail_copied_auto_clear)
    )
}

private fun copyCvvToClipboard(context: android.content.Context, cvv: String) {
    val cleanCvv = cvv.trim()
    if (cleanCvv.isBlank()) {
        Toast.makeText(context, context.getString(R.string.wallet_detail_cvv_empty), Toast.LENGTH_SHORT).show()
        return
    }
    copySensitiveToClipboard(
        context = context,
        label = "CVV",
        value = cleanCvv,
        toastMessage = context.getString(R.string.wallet_detail_cvv_copied)
    )
}

private fun decodePreviewBitmap(preview: PreviewImage, thumbnail: Boolean = false): android.graphics.Bitmap? {
    return when (preview) {
        is PreviewImage.Asset -> if (thumbnail) CardImageCodec.decodeThumbnail(preview.asset) else CardImageCodec.decodeBitmap(preview.asset)
        is PreviewImage.LocalFile -> {
            try {
                BitmapFactory.decodeFile(preview.file.absolutePath)
            } catch (e: Exception) {
                null
            }
        }
    }
}

private fun formatCurrencyAmount(currency: String, value: Double): String {
    val currencyCode = currency.trim()
    val symbol = when (currencyCode.uppercase()) {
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
    val amountText = "$symbol${String.format("%,.2f", value)}"
    return listOf(currencyCode, amountText).filter { it.isNotBlank() }.joinToString(" ")
}

private fun annualFeeAmountText(card: SharedCard): String {
    return if (card.annualFee > 0.0) {
        formatCurrencyAmount(card.type, card.annualFee)
    } else {
        "--"
    }
}

private fun displayOrDash(value: String?): String {
    return value?.trim()?.takeIf { it.isNotEmpty() } ?: "--"
}

/**
 * 实时卡号格式化（加上 4 位空格）
 */
fun formatSpacingCardNumber(rawNum: String): String {
    val clean = rawNum.replace(" ", "")
    return clean.chunked(4).joinToString("  ")
}

/**
 * 获取年费收取提示
 */
private fun getAnnualFeeWarningMessage(context: android.content.Context, card: SharedCard): String? {
    val result = CardReminderRules.annualFeeDetection(card) ?: return null
    return when (result.kind) {
        AnnualFeeDetectionKind.UNQUALIFIED ->
            context.getString(R.string.wallet_detail_warn_fee_unqualified, result.days)
        AnnualFeeDetectionKind.WARNING ->
            context.getString(R.string.wallet_detail_warn_fee_upcoming, result.days)
        AnnualFeeDetectionKind.OVERDUE ->
            context.getString(R.string.wallet_detail_warn_fee_overdue, result.days)
    }
}

private fun getExpiryWarningMessage(context: android.content.Context, card: SharedCard): String? {
    return when (CardReminderRules.cardExpiryStatus(card.valid)) {
        CardExpiryStatus.EXPIRED -> context.getString(R.string.wallet_detail_warn_expired)
        CardExpiryStatus.SOON_EXPIRING -> context.getString(R.string.wallet_detail_warn_expiring)
        CardExpiryStatus.NORMAL, null -> null
    }
}

/**
 * 大图预览融合数据密封类
 */
sealed class PreviewImage {
    data class Asset(val asset: CardImageAsset) : PreviewImage()
    data class LocalFile(val file: java.io.File) : PreviewImage()
}

private fun previewByteSize(preview: PreviewImage): Long = when (preview) {
    is PreviewImage.Asset -> CardImageCodec.dataByteSize(preview.asset)
    is PreviewImage.LocalFile -> preview.file.length().coerceAtLeast(0L)
}

private fun previewName(preview: PreviewImage, fallbackName: String): String = when (preview) {
    is PreviewImage.Asset -> preview.asset.name.ifBlank { preview.asset.source.ifBlank { fallbackName } }
    is PreviewImage.LocalFile -> preview.file.name.ifBlank { fallbackName }
}

private fun formatPreviewUploadTime(preview: PreviewImage, unknownLabel: String): String {
    val rawTimestamp = when (preview) {
        is PreviewImage.Asset -> preview.asset.createdAt
        is PreviewImage.LocalFile -> preview.file.lastModified()
    }
    val timestamp = if (preview is PreviewImage.Asset && rawTimestamp in 1 until 1_000_000_000_000L) {
        rawTimestamp * 1000
    } else {
        rawTimestamp
    }
    return if (timestamp > 0) formatDateTime(timestamp) else unknownLabel
}

private fun formatFileSize(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    return when {
        value < 1024 -> "$value B"
        value < 1024L * 1024 -> String.format(java.util.Locale.CHINA, "%.1f KB", value / 1024.0)
        value < 1024L * 1024 * 1024 -> String.format(java.util.Locale.CHINA, "%.1f MB", value / 1024.0 / 1024.0)
        else -> String.format(java.util.Locale.CHINA, "%.1f GB", value / 1024.0 / 1024.0 / 1024.0)
    }
}

/**
 * 手势捏合缩放（Pinch-to-zoom）、双击还原与拖拽 pan 的大图渲染组件
 */
@Composable
private fun ZoomableImage(
    bitmap: android.graphics.Bitmap,
    contentDescription: String,
    onScaleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember(bitmap) { mutableStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(bitmap) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    onScaleChanged(newScale)
                    if (newScale > 1f) {
                        offset += pan
                    } else {
                        offset = androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = androidx.compose.ui.geometry.Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onScaleChanged(scale)
                    }
                )
            }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
    }
}
