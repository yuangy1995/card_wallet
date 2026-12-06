package com.example.creditcard.ui

import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import androidx.compose.ui.res.stringResource
import com.example.creditcard.R
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.OnBackPressedCallback
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.creditcard.ui.components.WalletSection
import com.example.creditcard.ui.wallet.WalletBankLogo
import com.example.creditcard.ui.wallet.WalletCardFace
import com.example.creditcard.ui.wallet.WalletLogoCatalog
import com.example.creditcard.ui.wallet.WalletNetwork
import com.example.creditcard.ui.wallet.WalletNetworkLogo
import com.example.creditcard.ui.wallet.rememberWalletPreferences
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.ui.window.PopupProperties
import com.example.creditcard.data.CardImageAsset
import com.example.creditcard.data.CardReferenceData
import com.example.creditcard.data.DatabaseHelper
import com.example.creditcard.data.SharedCard
import com.example.creditcard.theme.*
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.ui.main.CardBrandBadge
import com.example.creditcard.ui.main.getCardBrand
import com.example.creditcard.utils.SyncCoordinator
import com.example.creditcard.utils.ThemeManager
import com.example.creditcard.utils.NfcScannerManager
import com.example.creditcard.utils.CardScanProgressManager
import com.example.creditcard.utils.CardImageCodec
import com.example.creditcard.utils.CardReminderRules
import com.example.creditcard.utils.VibrationUtils
import com.example.creditcard.utils.bankNamesReferToSameBank

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.exifinterface.media.ExifInterface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * 录入银行卡三阶段状态机
 */
enum class FormStep {
    SCAN_NFC,     // 1. NFC 扫描录入状态
    SCAN_CAMERA,  // 2. 相机激光扫描录入状态
    MANUAL_FORM   // 3. 常规手动表单录入状态
}

private const val REFERENCE_AUTO_MATCH_DELAY_MILLIS = 200L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardFormScreen(
    cardId: String?,
    prefillCardNumber: String = "",
    prefillValid: String = "",
    initialCardCategory: String = "credit",
    onBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = context as? ComponentActivity
    val isDark by ThemeManager.isDarkTheme.collectAsState()
    val appContext = context.applicationContext
    val allCards by SyncCoordinator.cardsFlow.collectAsState()

    // 判断是编辑还是新建
    val isEditMode = !cardId.isNullOrEmpty()
    val originalCard = remember(cardId, allCards) {
        if (cardId.isNullOrEmpty()) null
        else allCards.firstOrNull { it.id == cardId }
            ?: runCatching { DatabaseHelper(appContext).use { it.getCardById(cardId) } }.getOrNull()
    }

    // ==========================================
    // NFC、相机状态与步骤管理器
    // ==========================================
    val nfcAdapter = remember { android.nfc.NfcAdapter.getDefaultAdapter(context) }
    val isNfcSupported = remember { nfcAdapter != null }
    
    // 新建模式下保留临时 ID，用于清理相机扫描生成的临时裁剪原件。
    val tempCardId = remember { UUID.randomUUID().toString() }
    fun cleanupTempScanImage() {
        if (!isEditMode) {
            runCatching {
                val file = File(File(context.filesDir, "scanned_cards"), "${tempCardId}.jpg")
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    // 初始化进入步骤：新建模式下若有 NFC 硬件进入 NFC 雷达扫描，否则降级至相机扫描，编辑模式直接进常规表单
    var currentStep by remember {
        mutableStateOf(
            if (isEditMode) FormStep.MANUAL_FORM else {
                if (prefillCardNumber.isNotBlank() || prefillValid.isNotBlank()) {
                    FormStep.MANUAL_FORM
                } else if (isNfcSupported) FormStep.SCAN_NFC else FormStep.SCAN_CAMERA
            }
        )
    }

    // ==========================================
    // 表单状态变量
    // ==========================================
    var country by remember { mutableStateOf(originalCard?.country ?: "") }
    var cardCategory by remember { mutableStateOf(originalCard?.cardCategory ?: if (initialCardCategory == "debit") "debit" else "credit") }
    val isDebitCard = cardCategory == "debit"
    var bank by remember { mutableStateOf(originalCard?.bank ?: "") }
    var alias by remember { mutableStateOf(originalCard?.alias ?: "") }
    var level by remember { mutableStateOf(CardReferenceData.normalizeLevel(originalCard?.level) ?: "") }
    
    var cardNumber by remember { mutableStateOf(originalCard?.cardNumber ?: prefillCardNumber) }
    var cvv by remember { mutableStateOf(originalCard?.cvv ?: "") }
    var valid by remember { mutableStateOf(originalCard?.valid ?: prefillValid) }
    var validFieldValue by remember {
        mutableStateOf(TextFieldValue(valid, selection = TextRange(valid.length)))
    }

    LaunchedEffect(valid) {
        if (validFieldValue.text != valid) {
            validFieldValue = TextFieldValue(valid, selection = TextRange(valid.length))
        }
    }
    
    var limitText by remember {
        mutableStateOf(if (isEditMode) formatEditableAmount(originalCard?.limit ?: 0.0) else "")
    }
    var type by remember { mutableStateOf(originalCard?.type ?: "") }
    var isSharedLimit by remember { mutableStateOf(originalCard?.isSharedLimit ?: true) }
    
    var accountBillDate by remember { mutableStateOf(originalCard?.accountBillDate ?: "") }
    var dueDate by remember { mutableStateOf(originalCard?.dueDate ?: "") }
    var billingDaySpendingToNextBill by remember { mutableStateOf(originalCard?.billingDaySpendingToNextBill ?: true) }
    
    var annualFeeText by remember {
        mutableStateOf(if (isEditMode) formatEditableAmount(originalCard?.annualFee ?: 0.0) else "")
    }
    var isQualified by remember { mutableStateOf(originalCard?.isQualified ?: "") }
    var nextAnnualFeeCollectionTime by remember { mutableStateOf(originalCard?.nextAnnualFeeCollectionTime) }
    var lastTime by remember { mutableStateOf(originalCard?.lastTime) }
    
    var equity by remember { mutableStateOf(originalCard?.equity ?: "") }
    var remark by remember { mutableStateOf(originalCard?.remark ?: "") }
    var cardImages by remember { mutableStateOf(originalCard?.cardImages ?: emptyList()) }
    var showFullscreenImage by remember { mutableStateOf(false) }
    var fullscreenImageIndex by remember { mutableStateOf(0) }
    var activeDatePickerField by remember { mutableStateOf<String?>(null) }
    var coreSectionExpanded by remember { mutableStateOf(true) }
    var mediaSectionExpanded by remember { mutableStateOf(false) }
    var limitFeeSectionExpanded by remember { mutableStateOf(false) }
    var benefitSectionExpanded by remember { mutableStateOf(false) }

    // ==========================================
    // 重名冲突对话框与拦截状态
    // ==========================================
    var showConflictDialog by remember { mutableStateOf(false) }
    var existingCardIdForConflict by remember { mutableStateOf("") }
    var scannedTempNumber by remember { mutableStateOf("") }
    var scannedTempValid by remember { mutableStateOf("") }
    var scannedTempImagePath by remember { mutableStateOf<String?>(null) }
    var scannedTempSource by remember { mutableStateOf("NFC") }

    val imageScope = rememberCoroutineScope()
    val imageImportErrorMessage = stringResource(R.string.wallet_image_import_error)
    fun imageImportError() { Toast.makeText(context, imageImportErrorMessage, Toast.LENGTH_LONG).show() }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            if (!CardImageCodec.canAppend(cardImages.size, uris.size)) imageImportError()
            else imageScope.launch {
                val imported = withContext(Dispatchers.IO) { uris.mapNotNull { CardImageCodec.fromUri(context, it, "gallery") } }
                if (CardImageCodec.canAppend(cardImages.size, imported.size)) cardImages = cardImages + imported
                if (imported.size != uris.size) imageImportError()
            }
        }
    }

    var pendingCameraPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val photoFile = pendingCameraPhotoPath?.let { File(it) }
        pendingCameraPhotoPath = null

        if (success && photoFile != null && photoFile.exists()) {
            imageScope.launch {
                try {
                    if (!CardImageCodec.canAppend(cardImages.size, 1)) { imageImportError(); return@launch }
                    val image = withContext(Dispatchers.IO) { CardImageCodec.fromFile(photoFile, "manual_camera") }
                    if (image != null && CardImageCodec.canAppend(cardImages.size, 1)) cardImages = cardImages + image
                    else imageImportError()
                } finally { photoFile.delete() }
            }
        } else { photoFile?.delete() }

    }

    fun launchManualCameraPhoto() {
        val photoFile = try {
            File.createTempFile("manual_card_", ".jpg", context.cacheDir)
        } catch (e: Exception) {
            Toast.makeText(context, resources.getString(R.string.form_photo_temp_err), Toast.LENGTH_SHORT).show()
            return
        }

        val photoUri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
        } catch (e: Exception) {
            try { photoFile.delete() } catch (_: Exception) {}
            Toast.makeText(context, resources.getString(R.string.form_photo_launch_err), Toast.LENGTH_SHORT).show()
            return
        }

        pendingCameraPhotoPath = photoFile.absolutePath
        try {
            cameraPhotoLauncher.launch(photoUri)
        } catch (e: Exception) {
            pendingCameraPhotoPath = null
            try { photoFile.delete() } catch (_: Exception) {}
            Toast.makeText(context, resources.getString(R.string.form_photo_no_camera), Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                runCatching {
                    pendingCameraPhotoPath?.let { File(it).delete() }
                }
            }
        }
    }

    fun appendScannedImage(imagePath: String?, source: String) {
        if (imagePath.isNullOrBlank()) return
        if (!CardImageCodec.canAppend(cardImages.size, 1)) { imageImportError(); return }
        imageScope.launch {
            val image = withContext(Dispatchers.IO) { CardImageCodec.fromFile(File(imagePath), source.lowercase()) }
            if (image != null && CardImageCodec.canAppend(cardImages.size, 1)) cardImages = cardImages + image
            else imageImportError()
        }
    }

    /**
     * 核心重名冲突拦截比对方法
     */
    fun handleScannedCard(scannedNo: String, scannedVal: String, imagePath: String?, source: String) {
        val existingCard = allCards.firstOrNull { it.cardNumber == scannedNo }
        if (existingCard != null) {
            // 本地已有相同卡号，拉起冲突确认引导弹窗
            scannedTempNumber = scannedNo
            scannedTempValid = scannedVal
            scannedTempImagePath = imagePath
            scannedTempSource = source
            existingCardIdForConflict = existingCard.id
            showConflictDialog = true
        } else {
            // 无任何重名卡号，直接愉快代入手动表单
            cardNumber = scannedNo
            valid = scannedVal
            appendScannedImage(imagePath, source)
            currentStep = FormStep.MANUAL_FORM
        }
    }

    // ==========================================
    // 物理 NFC 刷卡感应广播已由 NfcScanLayout 页面内部状态机统一截获与延迟解析回调处理
    // ==========================================

    // ==========================================
    // 监听页面生命周期 Resume，完美拦截处理“详情页流转决策”
    // ==========================================
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    
    LaunchedEffect(lifecycleState) {
        if (lifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED) {
            // 如果处于待录入挂起状态，说明刚从已存在的卡片详情页跳转返回！
            if (CardScanProgressManager.isPendingScan) {
                if (CardScanProgressManager.isRejectedFromDetail) {
                    currentStep = if (CardScanProgressManager.scanSource == "NFC") FormStep.SCAN_NFC else FormStep.SCAN_CAMERA
                    CardScanProgressManager.clear()
                    Toast.makeText(context, resources.getString(R.string.form_returned_to_scan), Toast.LENGTH_SHORT).show()
                } else {
                    cardNumber = CardScanProgressManager.pendingScanCardNumber ?: ""
                    valid = CardScanProgressManager.pendingScanValid ?: ""
                    appendScannedImage(CardScanProgressManager.pendingScanImagePath, CardScanProgressManager.scanSource)
                    currentStep = FormStep.MANUAL_FORM
                    CardScanProgressManager.clear()
                    Toast.makeText(context, resources.getString(R.string.form_scan_filled_toast), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 新建模式退出时统一清理临时扫描原件（保存时图片已编码写入 cardImages，避免留下孤儿文件）
    DisposableEffect(Unit) {
        onDispose {
            cleanupTempScanImage()
        }
    }

    // 监听卡号前缀判定卡组织品牌
    val detectedBrand = remember(cardNumber) { getCardBrand(cardNumber) }
    val countryOptions = remember(allCards) {
        CardReferenceData.mergeOptions(CardReferenceData.countries, allCards.map { it.country })
    }
    val bankOptions = remember(allCards) {
        CardReferenceData.mergeOptions(CardReferenceData.banks, allCards.map { it.bank })
    }
    val currencyOptions = remember(allCards) {
        CardReferenceData.mergeOptions(CardReferenceData.currencies, allCards.map { it.type }, uppercase = true)
    }
    val levelSelection = CardReferenceData.levelSelection(level)
    val selectedLevelOptions = CardReferenceData.levelGroups
        .firstOrNull { it.brand == levelSelection?.brand }
        ?.levels
        .orEmpty()

    // ==========================================
    // 共享额度智能联动逻辑
    // ==========================================
    // 查询同国家同银行是否存在其他的“共享额度”卡片，并提取其共享额度
    val existingSharedLimitCard = remember(allCards, cardId, country, bank, type, isSharedLimit, cardCategory) {
        if (!isDebitCard && isSharedLimit && bank.trim().isNotEmpty()) {
            allCards.firstOrNull {
                it.id != cardId &&
                    it.cardCategory != "debit" &&
                    it.country == country &&
                    bankNamesReferToSameBank(it.bank, bank) &&
                    it.type == type &&
                    it.isSharedLimit
            }
        } else null
    }
    val shouldLockSharedLimitInput = !isEditMode && existingSharedLimitCard != null

    // 新增同组共享卡时沿用既有额度；编辑已有卡时允许修改，并在保存前批量确认。
    LaunchedEffect(existingSharedLimitCard) {
        if (!isEditMode && existingSharedLimitCard != null) {
            limitText = formatEditableAmount(existingSharedLimitCard.limit)
            if (type.isBlank()) {
                type = existingSharedLimitCard.type
            }
        }
    }

    LaunchedEffect(isQualified) {
        if (isQualified == "3") {
            nextAnnualFeeCollectionTime = null
        }
    }

    // 全局修改警告弹窗控制
    var showSharedLimitWarningDialog by remember { mutableStateOf(false) }

    val handleBackAction = {
        if (!isEditMode && currentStep == FormStep.MANUAL_FORM) {
            // 新增：如果是新建模式且正处于手动表单，返回时自动退回到之前的扫描录入状态
            currentStep = if (isNfcSupported) FormStep.SCAN_NFC else FormStep.SCAN_CAMERA
        } else {
            onBack()
        }
    }

    // 直接将 OnBackPressedCallback 注册到主 Activity 的 OnBackPressedDispatcher 上，
    // 彻底解决局部 OnBackPressedDispatcher 链接失效导致的全面屏返回闪退问题
    val currentHandleBackAction by rememberUpdatedState(handleBackAction)
    DisposableEffect(activity) {
        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                currentHandleBackAction()
            }
        }
        activity?.onBackPressedDispatcher?.addCallback(backCallback)
        onDispose {
            backCallback.remove()
        }
    }

    when (currentStep) {
        FormStep.SCAN_NFC -> {
            NfcScanLayout(
                context = context,
                isDark = isDark,
                onBack = onBack,
                onSwitchCamera = { currentStep = FormStep.SCAN_CAMERA },
                onSwitchManual = { currentStep = FormStep.MANUAL_FORM },
                onScanSuccess = { scannedNo, scannedVal ->
                    handleScannedCard(scannedNo, scannedVal, null, "NFC")
                }
            )
        }
        FormStep.SCAN_CAMERA -> {
            CameraScanLayout(
                context = context,
                isDark = isDark,
                lifecycleOwner = lifecycleOwner,
                onBack = onBack,
                onSwitchManual = { currentStep = FormStep.MANUAL_FORM },
                tempCardId = if (isEditMode) cardId else tempCardId,
                onCardScanned = { scannedNo, scannedVal, imagePath ->
                    handleScannedCard(scannedNo, scannedVal, imagePath, "Camera")
                }
            )
        }
        FormStep.MANUAL_FORM -> {
            val walletPrefs = rememberWalletPreferences()
            val previewCard = remember(
                cardCategory, country, bank, alias, level, cardNumber, valid, type
            ) {
                SharedCard(
                    id = cardId ?: "preview",
                    cardCategory = cardCategory,
                    country = country.trim(),
                    bank = bank.trim(),
                    alias = alias.trim(),
                    level = level,
                    cardNumber = cardNumber.filter { it.isDigit() },
                    valid = valid.trim(),
                    type = type.trim()
                )
            }

            fun onSaveClick() {
                val cleanCountry = country.trim()
                val cleanBank = bank.trim()
                val cleanCardNumber = cardNumber.filter { it.isDigit() }
                val cleanValid = valid.trim()
                val parsedLimit = if (isDebitCard) 0.0 else parseAmountOrNull(limitText) ?: 0.0
                val parsedAnnualFee = if (isDebitCard) 0.0 else parseAmountOrNull(annualFeeText) ?: 0.0

                if (cleanCountry.isEmpty()) {
                    Toast.makeText(context, resources.getString(R.string.form_err_country), Toast.LENGTH_SHORT).show()
                    return
                }
                if (cleanBank.isEmpty()) {
                    Toast.makeText(context, resources.getString(R.string.form_err_bank), Toast.LENGTH_SHORT).show()
                    return
                }
                if (cleanCardNumber.isEmpty()) {
                    Toast.makeText(context, resources.getString(R.string.form_err_number), Toast.LENGTH_SHORT).show()
                    return
                }
                if (cleanCardNumber.length !in 13..20) {
                    Toast.makeText(context, resources.getString(R.string.form_err_number_length), Toast.LENGTH_SHORT).show()
                    return
                }
                if (!isValidExpiry(cleanValid)) {
                    Toast.makeText(context, resources.getString(R.string.form_err_valid), Toast.LENGTH_SHORT).show()
                    return
                }
                if (!isDebitCard && limitText.isNotBlank() && parseAmountOrNull(limitText) == null) {
                    Toast.makeText(context, resources.getString(R.string.form_err_limit), Toast.LENGTH_SHORT).show()
                    return
                }
                if (!isDebitCard && annualFeeText.isNotBlank() && parseAmountOrNull(annualFeeText) == null) {
                    Toast.makeText(context, resources.getString(R.string.form_err_fee), Toast.LENGTH_SHORT).show()
                    return
                }
                if (!isDebitCard && isQualified.isNotBlank() && isQualified !in listOf("1", "2", "3")) {
                    Toast.makeText(context, resources.getString(R.string.form_err_fee_policy), Toast.LENGTH_SHORT).show()
                    return
                }

                val sameGroupCards = if (!isDebitCard && isSharedLimit) {
                    allCards.filter {
                        it.id != cardId &&
                            it.cardCategory != "debit" &&
                            it.country == cleanCountry &&
                            bankNamesReferToSameBank(it.bank, cleanBank) &&
                            it.type == type &&
                            it.isSharedLimit
                    }
                } else emptyList()

                if (sameGroupCards.isNotEmpty() && parsedLimit != sameGroupCards[0].limit) {
                    showSharedLimitWarningDialog = true
                } else {
                    val finalCard = buildSavedCard(
                        cardId, originalCard, cardCategory, cleanCountry, cleanBank, alias, level,
                        cleanCardNumber, cvv, cleanValid, parsedLimit, type, isSharedLimit,
                        accountBillDate, dueDate, billingDaySpendingToNextBill,
                        parsedAnnualFee, isQualified, nextAnnualFeeCollectionTime, lastTime, equity, remark,
                        cardImages
                    )
                    SyncCoordinator.commitCardChange(context, finalCard)
                    cleanupTempScanImage()
                    Toast.makeText(context, resources.getString(R.string.form_saved_toast), Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }

            Scaffold(
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            val titleRes = when {
                                isEditMode && isDebitCard -> R.string.form_title_edit_debit
                                isEditMode -> R.string.form_title_edit_credit
                                isDebitCard -> R.string.form_title_add_debit
                                else -> R.string.form_title_add_credit
                            }
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            AppBackButton(onClick = handleBackAction)
                        },
                        actions = {
                            if (!isEditMode) {
                                Surface(
                                    onClick = {
                                        currentStep = if (isNfcSupported) FormStep.SCAN_NFC else FormStep.SCAN_CAMERA
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.padding(end = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = stringResource(R.string.form_scan_cd),
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.form_scan_action),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Button(
                                    onClick = { onSaveClick() },
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = stringResource(R.string.common_save),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(modifier = Modifier.height(2.dp))

                    // 顶部实时卡面预览（随输入实时联动银行 Logo、卡组织 Logo、卡号与有效期）
                    WalletCardFace(
                        card = previewCard,
                        favorite = false,
                        onFavoriteClick = {},
                        showChip = walletPrefs.state.showCardChip,
                        revealNumber = true,
                        onClick = {}
                    )

                    CollapsibleFormSection(
                        title = stringResource(R.string.form_section_core),
                        expanded = coreSectionExpanded,
                        onExpandedChange = { coreSectionExpanded = it }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // 新增模式下已在入口明确选择卡类别，仅在编辑已有卡片时展示类别切换
                            if (isEditMode) {
                                FormSegmentedControl(
                                    options = listOf(
                                        "credit" to stringResource(R.string.common_credit_card),
                                        "debit" to stringResource(R.string.common_debit_card)
                                    ),
                                    selectedKey = cardCategory,
                                    onSelect = { cardCategory = it }
                                )
                            }

                            ReferenceDropdownField(
                                value = country,
                                onValueChange = { country = it },
                                label = stringResource(R.string.form_label_country_req),
                                options = countryOptions,
                                isDark = isDark,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            ReferenceDropdownField(
                                value = bank,
                                onValueChange = { bank = it },
                                label = stringResource(R.string.form_label_bank_req),
                                options = bankOptions,
                                isDark = isDark,
                                modifier = Modifier.fillMaxWidth(),
                                leadingContent = { option ->
                                    val logo = remember(option, country) { WalletLogoCatalog.match(option, country) }
                                    WalletBankLogo(
                                        logo = logo,
                                        name = option,
                                        onCard = false,
                                        width = 26.dp,
                                        height = 22.dp
                                    )
                                }
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedTextField(
                                    value = cardNumber,
                                    onValueChange = { input ->
                                        cardNumber = input.filter { it.isDigit() }.take(20)
                                    },
                                    label = { Text(stringResource(R.string.form_label_number_req)) },
                                    placeholder = { Text(stringResource(R.string.form_placeholder_digits)) },
                                    trailingIcon = {
                                        if (detectedBrand != "Unknown") {
                                            Box(Modifier.padding(end = 8.dp)) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant
                                                ) {
                                                    Text(
                                                        text = detectedBrand.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (cardNumber.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.form_number_preview, formatSpacingCardNumber(cardNumber)),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = validFieldValue,
                                    onValueChange = { input ->
                                        val formatted = formatExpiryInput(input.text, validFieldValue.text)
                                        valid = formatted
                                        validFieldValue = TextFieldValue(
                                            text = formatted,
                                            selection = TextRange(formatted.length)
                                        )
                                    },
                                    label = { Text(stringResource(R.string.form_label_valid_req)) },
                                    placeholder = { Text("MM/YY") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = cvv,
                                    onValueChange = { input ->
                                        cvv = input.filter { it.isDigit() }.take(4)
                                    },
                                    label = { Text("CVV") },
                                    placeholder = { Text("***") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = alias,
                                onValueChange = { alias = it },
                                label = { Text(stringResource(R.string.form_label_alias)) },
                                placeholder = { Text(stringResource(R.string.form_placeholder_alias)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ReferenceDropdownField(
                                    value = levelSelection?.brand.orEmpty(),
                                    onValueChange = { level = CardReferenceData.selectLevelBrand(it, level) },
                                    label = stringResource(R.string.form_label_network),
                                    options = CardReferenceData.levelGroups.map { it.brand },
                                    isDark = isDark,
                                    modifier = Modifier.weight(1f),
                                    allowCustomValue = false,
                                    readOnly = true,
                                    leadingContent = { option ->
                                        WalletNetworkLogo(
                                            network = WalletNetwork.fromCard("", option),
                                            onCard = false,
                                            width = 30.dp,
                                            height = 18.dp
                                        )
                                    }
                                )

                                ReferenceDropdownField(
                                    value = levelSelection?.level.orEmpty(),
                                    onValueChange = {
                                        level = CardReferenceData.selectLevel(levelSelection?.brand.orEmpty(), it)
                                    },
                                    label = stringResource(R.string.form_label_tier),
                                    options = selectedLevelOptions,
                                    isDark = isDark,
                                    modifier = Modifier.weight(1f),
                                    allowCustomValue = false,
                                    readOnly = true,
                                )
                            }

                            if (isDebitCard) {
                                ReferenceDropdownField(
                                    value = type,
                                    onValueChange = { type = it },
                                    label = stringResource(R.string.form_label_currency),
                                    options = currencyOptions,
                                    isDark = isDark,
                                    modifier = Modifier.fillMaxWidth(),
                                    uppercase = true,
                                    optionLabel = { CardReferenceData.currencyDisplayLabel(it) },
                                )
                            }
                        }
                    }

                    CollapsibleFormSection(
                        title = stringResource(R.string.form_section_media),
                        badgeText = if (cardImages.isNotEmpty()) "${cardImages.size}" else stringResource(R.string.form_optional_badge),
                        expanded = mediaSectionExpanded,
                        onExpandedChange = { mediaSectionExpanded = it }
                    ) {
                        CardMediaSection(
                            images = cardImages,
                            isDark = isDark,
                            onTakePhoto = { launchManualCameraPhoto() },
                            onPickImages = { galleryLauncher.launch("image/*") },
                            onDelete = { imageId ->
                                cardImages = cardImages.filterNot { it.id == imageId }
                            },
                            onImageClick = { image ->
                                val idx = cardImages.indexOf(image)
                                if (idx != -1) {
                                    fullscreenImageIndex = idx
                                    showFullscreenImage = true
                                }
                            }
                        )
                    }

                    if (!isDebitCard) {
                        val hasLimitOrFee = limitText.isNotBlank() || accountBillDate.isNotBlank() || dueDate.isNotBlank() || annualFeeText.isNotBlank()
                        CollapsibleFormSection(
                            title = stringResource(R.string.form_section_limit_fee),
                            badgeText = stringResource(if (hasLimitOrFee) R.string.form_configured_badge else R.string.form_optional_badge),
                            expanded = limitFeeSectionExpanded,
                            onExpandedChange = { limitFeeSectionExpanded = it }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ReferenceDropdownField(
                                    value = type,
                                    onValueChange = { type = it },
                                    label = stringResource(R.string.form_label_billing_currency),
                                    options = currencyOptions,
                                    isDark = isDark,
                                    modifier = Modifier.fillMaxWidth(),
                                    uppercase = true,
                                    optionLabel = { CardReferenceData.currencyDisplayLabel(it) },
                                )

                                OutlinedTextField(
                                    value = limitText,
                                    onValueChange = { input ->
                                        limitText = filterAmountInput(input)
                                    },
                                    label = { Text(stringResource(R.string.form_label_limit)) },
                                    placeholder = { Text("0") },
                                    enabled = !shouldLockSharedLimitInput,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (existingSharedLimitCard != null) {
                                    val okColor = if (isDark) NeonGreen else ForestGreen
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = okColor.copy(alpha = 0.10f)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (shouldLockSharedLimitInput) R.string.form_shared_limit_linked else R.string.form_shared_limit_current,
                                                String.format("%,.0f", existingSharedLimitCard.limit),
                                                type.ifBlank { existingSharedLimitCard.type }
                                            ),
                                            color = okColor,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        .clickable { isSharedLimit = !isSharedLimit }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.form_label_shared_limit),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Switch(
                                        checked = isSharedLimit,
                                        onCheckedChange = { isSharedLimit = it }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = accountBillDate,
                                        onValueChange = { input ->
                                            val filtered = input.filter { it.isDigit() }
                                            val num = filtered.toIntOrNull()
                                            if (num == null || num in 1..31) accountBillDate = filtered
                                        },
                                        label = { Text(stringResource(R.string.form_label_bill_day)) },
                                        placeholder = { Text("1-31") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )

                                    OutlinedTextField(
                                        value = dueDate,
                                        onValueChange = { input ->
                                            val filtered = input.filter { it.isDigit() }
                                            val num = filtered.toIntOrNull()
                                            if (num == null || num in 1..31) dueDate = filtered
                                        },
                                        label = { Text(stringResource(R.string.form_label_due_day)) },
                                        placeholder = { Text("1-31") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        .clickable { billingDaySpendingToNextBill = !billingDaySpendingToNextBill }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.form_label_next_bill_spend),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                                    )
                                    Switch(
                                        checked = billingDaySpendingToNextBill,
                                        onCheckedChange = { billingDaySpendingToNextBill = it }
                                    )
                                }

                                OutlinedTextField(
                                    value = annualFeeText,
                                    onValueChange = { input ->
                                        annualFeeText = filterAmountInput(input)
                                    },
                                    label = { Text(stringResource(R.string.form_label_fee_amount)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.form_label_fee_policy),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FormSegmentedControl(
                                        options = listOf(
                                            "1" to stringResource(R.string.wallet_detail_fee_qualified),
                                            "2" to stringResource(R.string.wallet_detail_fee_unqualified),
                                            "3" to stringResource(R.string.wallet_detail_fee_waived)
                                        ),
                                        selectedKey = isQualified,
                                        onSelect = { isQualified = it }
                                    )
                                }

                                if (isQualified != "3") {
                                    FormDateRow(
                                        label = stringResource(R.string.form_label_next_fee_date),
                                        timestamp = nextAnnualFeeCollectionTime,
                                        onPick = { activeDatePickerField = "annual_fee" },
                                        onClear = { nextAnnualFeeCollectionTime = null }
                                    )
                                }

                                FormDateRow(
                                    label = stringResource(R.string.form_label_last_raise_date),
                                    timestamp = lastTime,
                                    onPick = { activeDatePickerField = "last_raise" },
                                    onClear = { lastTime = null }
                                )
                            }
                        }
                    }

                    val hasNotes = equity.isNotBlank() || remark.isNotBlank()
                    CollapsibleFormSection(
                        title = stringResource(R.string.form_section_benefits),
                        badgeText = stringResource(if (hasNotes) R.string.form_configured_badge else R.string.form_optional_badge),
                        expanded = benefitSectionExpanded,
                        onExpandedChange = { benefitSectionExpanded = it }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = equity,
                                onValueChange = { equity = it },
                                label = { Text(stringResource(R.string.form_label_equity)) },
                                placeholder = { Text(stringResource(R.string.form_placeholder_equity)) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = remark,
                                onValueChange = { remark = it },
                                label = { Text(stringResource(R.string.form_label_remark)) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }

    if (activeDatePickerField != null) {
        val isAnnualFee = activeDatePickerField == "annual_fee"
        WalletCalendarSheet(
            title = stringResource(if (isAnnualFee) R.string.form_label_next_fee_date else R.string.form_label_last_raise_date),
            initialTimestamp = if (isAnnualFee) nextAnnualFeeCollectionTime else lastTime,
            onDismiss = { activeDatePickerField = null },
            onConfirm = { pickedMillis ->
                if (isAnnualFee) nextAnnualFeeCollectionTime = pickedMillis else lastTime = pickedMillis
                activeDatePickerField = null
            }
        )
    }

    if (showSharedLimitWarningDialog) {
        AlertDialog(
            onDismissRequest = { showSharedLimitWarningDialog = false },
            title = { Text(stringResource(R.string.form_shared_dialog_title)) },
            text = { Text(stringResource(R.string.form_shared_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSharedLimitWarningDialog = false
                        val parsedLimit = parseAmountOrNull(limitText) ?: 0.0
                        val parsedAnnualFee = parseAmountOrNull(annualFeeText) ?: 0.0
                        val cleanCardNumber = cardNumber.filter { it.isDigit() }
                        val cleanCountry = country.trim()
                        val cleanBank = bank.trim()
                        val finalCard = buildSavedCard(
                            cardId, originalCard, cardCategory, cleanCountry, cleanBank, alias, level,
                            cleanCardNumber, cvv, valid.trim(), parsedLimit, type, isSharedLimit,
                            accountBillDate, dueDate, billingDaySpendingToNextBill,
                            parsedAnnualFee, isQualified, nextAnnualFeeCollectionTime, lastTime, equity, remark,
                            cardImages
                        )
                        val updatedOtherCards = allCards
                            .filter {
                                it.id != finalCard.id &&
                                    it.cardCategory != "debit" &&
                                    it.country == cleanCountry &&
                                    bankNamesReferToSameBank(it.bank, cleanBank) &&
                                    it.type == type &&
                                    it.isSharedLimit
                            }
                            .map { it.copy(limit = parsedLimit) }
                        SyncCoordinator.commitCardChanges(context, listOf(finalCard) + updatedOtherCards)
                        cleanupTempScanImage()

                        Toast.makeText(context, resources.getString(R.string.form_shared_updated_toast), Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = if (isDark) NeonCyan else GoldPrimary)
                ) {
                    Text(stringResource(R.string.form_shared_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSharedLimitWarningDialog = false }) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }

    if (showConflictDialog) {
        AlertDialog(
            onDismissRequest = { showConflictDialog = false },
            title = { Text(stringResource(R.string.form_conflict_dialog_title)) },
            text = { Text(stringResource(R.string.form_conflict_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConflictDialog = false
                        CardScanProgressManager.startPending(
                            scannedTempNumber,
                            scannedTempValid,
                            scannedTempImagePath,
                            scannedTempSource
                        )
                        onNavigateToDetail(existingCardIdForConflict)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = if (isDark) NeonCyan else GoldPrimary)
                ) {
                    Text(stringResource(R.string.form_conflict_view_detail))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConflictDialog = false
                        cardNumber = scannedTempNumber
                        valid = scannedTempValid
                        appendScannedImage(scannedTempImagePath, scannedTempSource)
                        currentStep = FormStep.MANUAL_FORM
                        Toast.makeText(context, resources.getString(R.string.form_conflict_forced_toast), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.form_conflict_add_anyway))
                }
            }
        )
    }

    // 4. 全屏大图预览模态 Dialog (支持捏合缩放、双击还原与左右Pager滑动)
    if (showFullscreenImage && cardImages.isNotEmpty()) {
        val pagerState = rememberPagerState(
            initialPage = fullscreenImageIndex.coerceIn(0, cardImages.lastIndex),
            pageCount = { cardImages.size }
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
                // 顶层整体背景轻触关闭
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showFullscreenImage = false }
                )

                // 监控全局图片缩放因子，若被放大，锁定左右划页；切页后自动复位缩放状态。
                var isZoomed by remember { mutableStateOf(false) }
                LaunchedEffect(pagerState.currentPage) {
                    isZoomed = false
                }

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isZoomed,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val image = cardImages[page]
                    val decodeState by produceState<Pair<Boolean, Bitmap?>>(false to null, image.id, image.data) {
                        value = false to null
                        val decoded = withContext(Dispatchers.Default) { CardImageCodec.decodeBitmap(image) }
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

                if (cardImages.size > 1) {
                    IconButton(
                        onClick = {
                            isZoomed = false
                            pagerScope.launch {
                                val target = if (pagerState.currentPage == 0) cardImages.lastIndex else pagerState.currentPage - 1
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
                                val target = if (pagerState.currentPage == cardImages.lastIndex) 0 else pagerState.currentPage + 1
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
                if (cardImages.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${cardImages.size}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CollapsibleFormSection(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    badgeText: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandedChange(!expanded) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun FormSegmentedControl(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEach { (key, label) ->
                val active = selectedKey == key
                Surface(
                    onClick = { onSelect(key) },
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (active) 1.dp else 0.dp
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormDateRow(
    label: String,
    timestamp: Long?,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    val dateStr = timestamp?.let {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))
    } ?: stringResource(R.string.form_date_unset)
    Surface(
        onClick = onPick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (timestamp != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (timestamp != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (timestamp != null) {
                TextButton(
                    onClick = onClear,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(stringResource(R.string.common_clear), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * 极简黑白单色底部日历选择器，匹配应用整体浅色/深色主题与底部抽屉交互风格。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletCalendarSheet(
    title: String,
    initialTimestamp: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val initialDate = remember(initialTimestamp) {
        initialTimestamp?.let {
            runCatching { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.getOrNull()
        } ?: today
    }
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    var displayedMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var pickingYear by remember { mutableStateOf(false) }

    val weekdays = stringResource(R.string.cal_weekdays).split(",")
    val monthNames = stringResource(R.string.cal_months).split(",")
    val currentMonthName = monthNames.getOrElse(displayedMonth.monthValue - 1) { "${displayedMonth.monthValue}" }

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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题 + 快捷「今天」胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = selectedDate.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = {
                        selectedDate = today
                        displayedMonth = YearMonth.from(today)
                        pickingYear = false
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = stringResource(R.string.cal_today),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // 年月切换栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                    enabled = !pickingYear,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(R.string.cal_prev_month),
                            tint = if (!pickingYear) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = { pickingYear = !pickingYear },
                    shape = CircleShape,
                    color = if (pickingYear) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cal_year_month, currentMonthName, displayedMonth.year),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (pickingYear) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = if (pickingYear) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = if (pickingYear) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                    enabled = !pickingYear,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = stringResource(R.string.cal_next_month),
                            tint = if (!pickingYear) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (pickingYear) {
                val years = remember(today.year) { ((today.year - 10)..(today.year + 15)).toList() }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(268.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(years.chunked(4)) { rowYears ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowYears.forEach { year ->
                                val isSelectedYear = year == displayedMonth.year
                                Surface(
                                    onClick = {
                                        displayedMonth = YearMonth.of(year, displayedMonth.monthValue)
                                        pickingYear = false
                                    },
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    shape = CircleShape,
                                    color = if (isSelectedYear) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = year.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelectedYear) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelectedYear) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowYears.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                // 星期表头（周一 ~ 周日）
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdays.forEach { dayLabel ->
                        Box(
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 当月 6 行日期网格
                val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value - 1 // Monday=0 .. Sunday=6
                val daysInMonth = displayedMonth.lengthOfMonth()
                val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (rowStart in 0 until totalCells step 7) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val cellIndex = rowStart + col
                                val dayNum = cellIndex - firstDayOffset + 1
                                Box(
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (dayNum in 1..daysInMonth) {
                                        val cellDate = displayedMonth.atDay(dayNum)
                                        val isSelected = cellDate == selectedDate
                                        val isToday = cellDate == today
                                        Surface(
                                            onClick = { selectedDate = cellDate },
                                            shape = CircleShape,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            border = if (!isSelected && isToday) {
                                                BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                            } else {
                                                null
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        isToday -> MaterialTheme.colorScheme.primary
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    }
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

            // 底部取消 + 确定胶囊按钮
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(stringResource(R.string.wallet_cancel))
                }
                Button(
                    onClick = {
                        val millis = selectedDate.atStartOfDay(zone).toInstant().toEpochMilli()
                        onConfirm(millis)
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.cal_confirm), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceDropdownField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    options: List<String>,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    allowCustomValue: Boolean = true,
    readOnly: Boolean = false,
    uppercase: Boolean = false,
    optionLabel: (String) -> String = { it },
    leadingContent: (@Composable (String) -> Unit)? = null,
) {
    // 可搜索输入并支持新建的字段（国家/地区、发卡银行、币种）：对齐 Web 端逻辑，聚焦直接展示所有选项并实时匹配，无匹配时新建
    if (allowCustomValue && !readOnly) {
        val focusManager = LocalFocusManager.current
        val focusRequester = remember { FocusRequester() }
        var isFocused by remember { mutableStateOf(false) }
        var expanded by remember { mutableStateOf(false) }
        var isFiltering by remember { mutableStateOf(false) }

        val normalizedInput = remember(value, uppercase) {
            val trimmed = value.trim()
            if (uppercase) trimmed.uppercase(Locale.ROOT) else trimmed
        }
        val filteredOptions = remember(value, isFiltering, options, optionLabel) {
            val keyword = value.trim()
            if (!isFiltering || keyword.isEmpty()) options
            else options.filter { option ->
                option.contains(keyword, ignoreCase = true) ||
                    optionLabel(option).contains(keyword, ignoreCase = true)
            }
        }
        val canCreateCustom = remember(isFiltering, normalizedInput, options, uppercase) {
            isFiltering &&
                normalizedInput.isNotEmpty() &&
                options.none { it.equals(normalizedInput, ignoreCase = true) }
        }
        val arrowRotation by animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            label = "dropdownArrowRotation"
        )
        // 阻止内部选项列表滑动穿透到外层表单 ScrollView
        val innerScrollConnection = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset = Offset(0f, available.y)
            }
        }

        val fieldDisplayValue = if (isFocused || expanded || value.isBlank()) value else optionLabel(value)

        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = fieldDisplayValue,
                onValueChange = { input ->
                    val formatted = if (uppercase) input.uppercase(Locale.ROOT) else input
                    onValueChange(formatted)
                    isFiltering = formatted.trim().isNotEmpty()
                    expanded = true
                },
                label = { Text(label) },
                singleLine = true,
                leadingIcon = if (leadingContent != null && value.isNotBlank()) {
                    {
                        Box(modifier = Modifier.padding(start = 6.dp), contentAlignment = Alignment.Center) {
                            leadingContent(value)
                        }
                    }
                } else null,
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (value.isNotEmpty() && (isFocused || expanded)) {
                            IconButton(
                                onClick = {
                                    onValueChange("")
                                    isFiltering = false
                                    expanded = true
                                    focusRequester.requestFocus()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.common_clear),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (expanded) {
                                    expanded = false
                                    isFiltering = false
                                } else {
                                    isFiltering = false
                                    expanded = true
                                    focusRequester.requestFocus()
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.form_dropdown_show_options),
                                tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.rotate(arrowRotation)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (expanded) {
                            if (canCreateCustom) {
                                onValueChange(normalizedInput)
                            } else if (isFiltering && filteredOptions.isNotEmpty()) {
                                onValueChange(filteredOptions.first())
                            } else if (normalizedInput.isNotEmpty()) {
                                onValueChange(normalizedInput)
                            }
                        }
                        expanded = false
                        isFiltering = false
                        focusManager.clearFocus()
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        val wasFocused = isFocused
                        isFocused = state.isFocused
                        if (state.isFocused && !wasFocused) {
                            isFiltering = false
                            expanded = true
                        } else if (!state.isFocused && wasFocused) {
                            expanded = false
                            isFiltering = false
                        }
                    }
            )

            AnimatedVisibility(
                visible = expanded && (canCreateCustom || filteredOptions.isNotEmpty()),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val totalRows = filteredOptions.size + if (canCreateCustom) 1 else 0
                val listHeight = (totalRows.coerceAtLeast(1) * 52).coerceAtMost(236).dp
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = if (isDark) 2.dp else 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(listHeight)
                            .nestedScroll(innerScrollConnection),
                        contentPadding = PaddingValues(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (canCreateCustom) {
                            item(key = "custom") {
                                Surface(
                                    onClick = {
                                        onValueChange(normalizedInput)
                                        expanded = false
                                        isFiltering = false
                                        focusManager.clearFocus()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddCircleOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.form_dropdown_use_custom, normalizedInput),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        items(filteredOptions, key = { it }) { option ->
                            val isSelected = option.equals(normalizedInput, ignoreCase = true)
                            Surface(
                                onClick = {
                                    onValueChange(option)
                                    expanded = false
                                    isFiltering = false
                                    focusManager.clearFocus()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (leadingContent != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.surface
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            leadingContent(option)
                                        }
                                    }
                                    Text(
                                        text = optionLabel(option),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        Surface(
                                            modifier = Modifier.size(18.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = stringResource(R.string.selected),
                                                modifier = Modifier.padding(2.dp)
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
        return
    }

    // 只读预设选择器（如卡组织、卡片等级）保持底部选择面板
    var showSheet by remember { mutableStateOf(false) }
    val displayText = if (value.isBlank()) "" else optionLabel(value)

    Box(modifier = modifier) {
        OutlinedTextField(
            value = displayText,
            onValueChange = {},
            label = { Text(label) },
            readOnly = true,
            enabled = false,
            singleLine = true,
            leadingIcon = if (leadingContent != null && value.isNotBlank()) {
                {
                    Box(modifier = Modifier.padding(start = 6.dp), contentAlignment = Alignment.Center) {
                        leadingContent(value)
                    }
                }
            } else null,
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.form_dropdown_show_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledLeadingIconColor = MaterialTheme.colorScheme.onSurface,
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { showSheet = true }
        )
    }

    if (showSheet) {
        var query by remember { mutableStateOf("") }
        val filteredOptions = remember(query, options, optionLabel) {
            val keyword = query.trim()
            if (keyword.isEmpty()) options
            else options.filter { option ->
                option.contains(keyword, ignoreCase = true) ||
                    optionLabel(option).contains(keyword, ignoreCase = true)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label.removeSuffix(" *").trim(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showSheet = false }) {
                        Text(stringResource(R.string.wallet_done))
                    }
                }

                if (options.size > 6) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { input ->
                            query = if (uppercase) input.uppercase(Locale.ROOT) else input
                        },
                        placeholder = { Text(stringResource(R.string.form_picker_search)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Clear, null, Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filteredOptions.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = stringResource(R.string.form_picker_no_match),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(filteredOptions, key = { it }) { option ->
                            val isSelected = option.equals(value.trim(), ignoreCase = uppercase)
                            Surface(
                                onClick = {
                                    onValueChange(option)
                                    showSheet = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (leadingContent != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.surface
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            leadingContent(option)
                                        }
                                    }
                                    Text(
                                        text = optionLabel(option),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        Surface(
                                            modifier = Modifier.size(20.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = stringResource(R.string.selected),
                                                modifier = Modifier.padding(2.dp)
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
    }
}

@Composable
fun CardMediaSection(
    images: List<CardImageAsset>,
    isDark: Boolean,
    onTakePhoto: () -> Unit,
    onPickImages: () -> Unit,
    onDelete: (String) -> Unit,
    onImageClick: (CardImageAsset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onTakePhoto,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.form_media_take_photo), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.form_media_take_photo))
            }

            OutlinedButton(
                onClick = onPickImages,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = stringResource(R.string.form_media_gallery), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.form_media_gallery))
            }
        }

        if (images.isNotEmpty()) {
            val unknownText = stringResource(R.string.common_unknown)
            Text(
                text = stringResource(R.string.form_media_summary, images.size, formatFileSize(images.sumOf { CardImageCodec.dataByteSize(it) })),
                color = if (isDark) TextGray else TextMuted,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                images.forEachIndexed { index, image ->
                    Column(
                        modifier = Modifier.width(160.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.586f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) DarkBg else Color.White)
                            .border(
                                width = 1.dp,
                                color = (if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.25f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onImageClick(image) }
                        ) {
                        val decodeState by produceState<Pair<Boolean, Bitmap?>>(false to null, image.id, image.data) {
                            value = false to null
                            val decoded = withContext(Dispatchers.Default) { CardImageCodec.decodeBitmap(image) }
                            value = true to decoded
                        }
                        val (decoded, bitmap) = decodeState
                        when {
                            bitmap != null -> {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.detail_card_image_cd, index + 1),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            !decoded -> {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .align(Alignment.Center),
                                    strokeWidth = 2.dp,
                                    color = if (isDark) NeonCyan else GoldPrimary
                                )
                            }
                            else -> {
                                Text(
                                    text = stringResource(R.string.form_media_preview_err),
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 12.sp,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }

                        IconButton(
                            onClick = { onDelete(image.id) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(30.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.form_media_delete_cd),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Text(
                            text = image.source.ifBlank { "image" },
                            color = Color.White,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(topEnd = 6.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                        }
                        Text(
                            text = image.name.ifBlank { image.source.ifBlank { stringResource(R.string.detail_image_fallback_name, index + 1) } },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.detail_upload_time, formatImageUploadTime(image.createdAt, unknownText)),
                            color = if (isDark) TextGray else TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.detail_file_size, formatFileSize(CardImageCodec.dataByteSize(image))),
                            color = if (isDark) TextGray else TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun formatImageUploadTime(timestamp: Long, unknownLabel: String): String {
    if (timestamp <= 0) return unknownLabel
    val normalizedTimestamp = if (timestamp < 1_000_000_000_000L) timestamp * 1000 else timestamp
    return java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        .format(java.util.Date(normalizedTimestamp))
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
 * 定制输入框色彩集
 */
@Composable
fun getOutlinedTextFieldColors(isDark: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = if (isDark) NeonCyan else GoldPrimary,
    unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.15f),
    focusedLabelColor = if (isDark) NeonCyan else GoldPrimary,
    unfocusedLabelColor = if (isDark) TextGray else TextMuted,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedPlaceholderColor = (if (isDark) TextGray else TextMuted).copy(alpha = 0.75f),
    unfocusedPlaceholderColor = (if (isDark) TextGray else TextMuted).copy(alpha = 0.75f),
    cursorColor = if (isDark) NeonCyan else GoldPrimary,
    focusedContainerColor = if (isDark) DarkBg else Color.White,
    unfocusedContainerColor = if (isDark) DarkBg else Color.White
)

/**
 * 组装待保存的卡片对象
 */
private fun buildSavedCard(
    cardId: String?,
    originalCard: SharedCard?,
    cardCategory: String,
    country: String,
    bank: String,
    alias: String,
    level: String,
    cardNumber: String,
    cvv: String,
    valid: String,
    limit: Double,
    type: String,
    isSharedLimit: Boolean,
    accountBillDate: String,
    dueDate: String,
    billingDaySpendingToNextBill: Boolean,
    annualFee: Double,
    isQualified: String,
    nextAnnualFeeCollectionTime: Long?,
    lastTime: Long?,
    equity: String,
    remark: String,
    cardImages: List<CardImageAsset>
): SharedCard {
    // 编辑时首次切换为已达标，需要同时完成当前周期并顺延年费日期。
    val finalNextAnnualFeeTime = if (
        cardCategory != "debit" &&
        originalCard != null &&
        originalCard.isQualified != "1" &&
        isQualified == "1"
    ) {
        CardReminderRules.timestampByAddingOneYear(nextAnnualFeeCollectionTime)
    } else {
        nextAnnualFeeCollectionTime
    }

    return SharedCard(
        id = cardId ?: UUID.randomUUID().toString(),
        cardCategory = if (cardCategory == "debit") "debit" else "credit",
        country = country.trim(),
        bank = bank.trim(),
        alias = alias.trim(),
        level = level.trim(),
        cardNumber = cardNumber.trim(),
        cvv = cvv.trim(),
        valid = valid.trim(),
        limit = if (cardCategory == "debit") 0.0 else limit,
        type = type.trim().uppercase(),
        isSharedLimit = if (cardCategory == "debit") false else isSharedLimit,
        accountBillDate = if (cardCategory == "debit") "" else accountBillDate,
        dueDate = if (cardCategory == "debit") "" else dueDate,
        billingDaySpendingToNextBill = if (cardCategory == "debit") false else billingDaySpendingToNextBill,
        annualFee = if (cardCategory == "debit") 0.0 else annualFee,
        isQualified = if (cardCategory == "debit") "" else isQualified,
        nextAnnualFeeCollectionTime = if (cardCategory == "debit") null else finalNextAnnualFeeTime,
        lastTime = if (cardCategory == "debit") null else lastTime,
        equity = equity.trim(),
        remark = remark.trim(),
        isFavorite = originalCard?.isFavorite ?: false,
        cardImages = cardImages,
        extraFields = originalCard?.extraFields.orEmpty()
    )
}

private fun formatExpiryInput(input: String, previousValue: String): String {
    val digits = input.filter { it.isDigit() }.take(4)
    val deletingAutoSlash = previousValue.endsWith("/") &&
        input == previousValue.dropLast(1) &&
        digits.length == 2

    if (deletingAutoSlash) {
        return digits.take(1)
    }

    return when {
        digits.length < 2 -> digits
        else -> digits.take(2) + "/" + digits.drop(2)
    }
}

private fun filterAmountInput(input: String): String {
    val normalized = input.replace(",", "")
    val builder = StringBuilder()
    var hasDot = false
    normalized.forEach { char ->
        when {
            char.isDigit() -> builder.append(char)
            char == '.' && !hasDot -> {
                builder.append(char)
                hasDot = true
            }
        }
    }
    return builder.toString()
}

private fun parseAmountOrNull(value: String): Double? {
    val cleaned = value.replace(",", "").trim()
    if (cleaned.isEmpty()) return null
    return cleaned.toDoubleOrNull()?.takeIf { it >= 0.0 }
}

private fun formatEditableAmount(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        value.toString()
    }
}

private fun isValidExpiry(value: String): Boolean {
    if (!Regex("^\\d{2}/\\d{2}$").matches(value)) return false
    val month = value.substring(0, 2).toIntOrNull() ?: return false
    return month in 1..12
}

enum class NfcUiState {
    WAITING,
    READING,
    PARSING,
    SUCCESS,
    ERROR
}

/**
 * NFC 读卡页面，使用克制的状态动效和原生操作引导。
 */
@Composable
fun NfcScanLayout(
    context: android.content.Context,
    isDark: Boolean,
    onBack: () -> Unit,
    onSwitchCamera: () -> Unit,
    onSwitchManual: () -> Unit,
    onScanSuccess: (String, String) -> Unit
) {
    var uiState by remember { mutableStateOf(NfcUiState.WAITING) }

    DisposableEffect(Unit) {
        NfcScannerManager.beginReaderSession("card-form-nfc")
        onDispose {
            NfcScannerManager.endReaderSession("card-form-nfc")
        }
    }

    LaunchedEffect(Unit) {
        launch {
            NfcScannerManager.nfcReadingState.collect { state ->
                if (state == "READING") {
                    uiState = NfcUiState.READING
                }
            }
        }
        launch {
            NfcScannerManager.nfcCardData.collect { (number, valid) ->
                // 1. 进入“读取完成，正在解析数据”
                uiState = NfcUiState.PARSING
                
                // 2. 模拟高保真数据流解析仪式感延迟
                kotlinx.coroutines.delay(1200)
                
                // 3. 解析成功
                uiState = NfcUiState.SUCCESS
                
                // 4. 触发智能震动
                VibrationUtils.vibrate(context, 120)
                
                // 5. 让用户看清成功动画后，执行成功回调
                kotlinx.coroutines.delay(1000)
                onScanSuccess(number, valid)
            }
        }
        launch {
            NfcScannerManager.nfcUnsupportedCard.collect {
                uiState = NfcUiState.ERROR
                
                // 触发错误震动反馈
                VibrationUtils.vibratePattern(context, longArrayOf(0, 80, 80, 80))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        val isAnimating = uiState == NfcUiState.WAITING || uiState == NfcUiState.READING || uiState == NfcUiState.PARSING

        val accentColor = when (uiState) {
            NfcUiState.PARSING -> if (isDark) NeonGreen else ForestGreen
            NfcUiState.SUCCESS -> if (isDark) NeonGreen else ForestGreen
            NfcUiState.ERROR -> if (isDark) NeonRed else Color.Red
            else -> if (isDark) NeonCyan else GoldPrimary
        }

        // 顶部 Overlay 状态返回导航
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            AppBackButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
                tint = if (isDark) Color.White else Color.Black,
                containerColor = if (isDark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.88f),
                borderColor = accentColor.copy(alpha = 0.45f)
            )
            Text(
                text = stringResource(R.string.form_nfc_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) Color.White else Color.Black,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 中央雷达与手机靠近微动画
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isAnimating) {
                    val transition = rememberInfiniteTransition(label = "nfc")
                    val pulse = transition.animateFloat(0.55f, 1f,
                        infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "pulse")
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            color = accentColor.copy(alpha = (1f - pulse.value) * 0.5f),
                            radius = size.minDimension / 2 * pulse.value,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.38f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    when (uiState) {
                        NfcUiState.READING -> {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                color = accentColor,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        NfcUiState.PARSING -> {
                            CircularProgressIndicator(
                                strokeWidth = 3.dp,
                                color = accentColor,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        NfcUiState.SUCCESS -> {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.verify_hero_success_cd),
                                modifier = Modifier.size(48.dp),
                                tint = accentColor
                            )
                        }
                        NfcUiState.ERROR -> {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.verify_hero_failed_cd),
                                modifier = Modifier.size(48.dp),
                                tint = accentColor
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.Nfc,
                                contentDescription = stringResource(R.string.form_nfc_chip_cd),
                                modifier = Modifier.size(48.dp),
                                tint = accentColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = stringResource(
                    when (uiState) {
                        NfcUiState.WAITING -> R.string.form_nfc_waiting_title
                        NfcUiState.READING -> R.string.form_nfc_reading_title
                        NfcUiState.PARSING -> R.string.form_nfc_parsing_title
                        NfcUiState.SUCCESS -> R.string.form_nfc_success_title
                        NfcUiState.ERROR -> R.string.form_nfc_error_title
                    }
                ),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = if (uiState == NfcUiState.ERROR) (if (isDark) NeonRed else Color.Red) else (if (isDark) Color.White else Color.Black),
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(
                    when (uiState) {
                        NfcUiState.WAITING -> R.string.form_nfc_waiting_desc
                        NfcUiState.READING -> R.string.form_nfc_reading_desc
                        NfcUiState.PARSING -> R.string.form_nfc_parsing_desc
                        NfcUiState.SUCCESS -> R.string.form_nfc_success_desc
                        NfcUiState.ERROR -> R.string.form_nfc_error_desc
                    }
                ),
                fontSize = 13.sp,
                color = if (uiState == NfcUiState.ERROR) (if (isDark) NeonRed.copy(alpha = 0.8f) else Color.Red.copy(alpha = 0.8f)) else (if (isDark) TextGray else TextMuted),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .background(
                        color = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSwitchCamera) {
                    Icon(imageVector = Icons.Default.PhotoCamera, contentDescription = stringResource(R.string.form_switch_camera), tint = accentColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.form_switch_camera), fontSize = 13.sp, color = accentColor, fontWeight = FontWeight.SemiBold)
                }
                
                Box(modifier = Modifier.size(width = 1.dp, height = 16.dp).background(Color.Gray.copy(alpha = 0.3f)))

                TextButton(onClick = onSwitchManual) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = stringResource(R.string.form_switch_manual), tint = accentColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.form_switch_manual), fontSize = 13.sp, color = accentColor, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
fun CameraScanLayout(
    context: android.content.Context,
    isDark: Boolean,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onBack: () -> Unit,
    onSwitchManual: () -> Unit,
    tempCardId: String,
    onCardScanned: (String, String, String?) -> Unit,
    scanTitle: String = stringResource(R.string.form_camera_title),
    secondaryActionText: String = stringResource(R.string.form_camera_manual_action),
    secondaryActionUseNfcIcon: Boolean = false
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val disposed = remember { AtomicBoolean(false) }
        val analysisInFlight = remember { AtomicBoolean(false) }
        val lastAnalysisAtMillis = remember { AtomicLong(0L) }
        val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        val streamTextRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

        DisposableEffect(Unit) {
            onDispose {
                disposed.set(true)
                cameraProviderRef.getAndSet(null)?.unbindAll()
                analysisExecutor.shutdownNow()
                streamTextRecognizer.close()
            }
        }

        // 动态相机权限检查与索要 Launcher
        var hasCameraPermission by remember {
            mutableStateOf(
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.CAMERA
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            )
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            hasCameraPermission = isGranted
            if (!isGranted) {
                Toast.makeText(context, context.getString(R.string.form_camera_denied), Toast.LENGTH_LONG).show()
            }
        }

        // 进入页面时自动索要相机权限
        LaunchedEffect(Unit) {
            if (!hasCameraPermission) {
                permissionLauncher.launch(android.Manifest.permission.CAMERA)
            }
        }

        var cameraBindError by remember { mutableStateOf(false) }

        // 用以控制防抖，防止识别到后多次回调
        var isScannedTriggered by remember { mutableStateOf(false) }

        // 快门拍照时的 Loading 状态层
        var isCapturing by remember { mutableStateOf(false) }

        // 拍照用 ImageCapture
        val imageCapture = remember {
            ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
        }

        fun takePhotoAndRecognize(ctx: android.content.Context) {
            if (isCapturing || disposed.get()) return
            isCapturing = true

            val rawFile = try {
                File.createTempFile("raw_card_", ".jpg", ctx.cacheDir)
            } catch (e: Exception) {
                isCapturing = false
                Toast.makeText(ctx, ctx.getString(R.string.form_camera_temp_err), Toast.LENGTH_SHORT).show()
                return
            }

            val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()
            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(ctx),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (disposed.get()) {
                            runCatching { rawFile.delete() }
                            return
                        }
                        Thread {
                            var croppedPath: String? = null
                            val parsed = try {
                                val photoTextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                try {
                                    recognizeCardPhoto(rawFile, photoTextRecognizer)
                                } finally {
                                    photoTextRecognizer.close()
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                                null
                            } finally {
                                if (!disposed.get()) {
                                    croppedPath = cropCardImage(ctx, rawFile, tempCardId)
                                }
                                runCatching { rawFile.delete() }
                            }

                            if (disposed.get()) {
                                croppedPath?.let { path -> runCatching { File(path).delete() } }
                                return@Thread
                            }

                            ContextCompat.getMainExecutor(ctx).execute {
                                if (disposed.get()) {
                                    croppedPath?.let { path -> runCatching { File(path).delete() } }
                                    return@execute
                                }
                                isCapturing = false
                                VibrationUtils.vibrate(ctx, 100)
                                if (parsed != null) {
                                    val (cardNo, expiry) = parsed
                                    Toast.makeText(ctx, ctx.getString(R.string.form_camera_recognized), Toast.LENGTH_SHORT).show()
                                    onCardScanned(cardNo, expiry, croppedPath)
                                } else {
                                    Toast.makeText(ctx, ctx.getString(R.string.form_camera_saved_photo_only), Toast.LENGTH_LONG).show()
                                    onCardScanned("", "", croppedPath)
                                }
                            }
                        }.start()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        runCatching { rawFile.delete() }
                        if (disposed.get()) return
                        isCapturing = false
                        Toast.makeText(ctx, ctx.getString(R.string.form_camera_capture_err, exception.message ?: ""), Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        if (hasCameraPermission && !cameraBindError) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        if (disposed.get()) return@addListener
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            if (disposed.get()) {
                                cameraProvider.unbindAll()
                                return@addListener
                            }
                            cameraProviderRef.set(cameraProvider)
                            val preview = Preview.Builder().build().apply {
                                setSurfaceProvider(previewView.surfaceProvider)
                            }

                            // A. 初始化 ImageAnalysis 帧分析器（在后台单线程执行，避免阻塞主线程）
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            val mainExecutor = ContextCompat.getMainExecutor(ctx)
                            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (
                                    disposed.get() ||
                                    isScannedTriggered ||
                                    isCapturing ||
                                    analysisInFlight.get() ||
                                    now - lastAnalysisAtMillis.get() < 650L
                                ) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }

                                val mediaImage = imageProxy.image
                                if (mediaImage != null) {
                                    analysisInFlight.set(true)
                                    lastAnalysisAtMillis.set(now)
                                    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                    try {
                                        streamTextRecognizer.process(inputImage)
                                            .addOnSuccessListener(mainExecutor) { visionText ->
                                                if (disposed.get()) return@addOnSuccessListener
                                                val text = visionText.text
                                                val parsed = parseCardInfoFromText(text)
                                                if (parsed != null && !isScannedTriggered && !isCapturing) {
                                                    isScannedTriggered = true
                                                    val (cardNo, expiry) = parsed
                                                    VibrationUtils.vibrate(ctx, 100)
                                                    // 自动流解析无法提取裁剪图，代入 null
                                                    onCardScanned(cardNo, expiry, null)
                                                }
                                            }
                                            .addOnCompleteListener {
                                                analysisInFlight.set(false)
                                                imageProxy.close()
                                            }
                                    } catch (_: Exception) {
                                        analysisInFlight.set(false)
                                        imageProxy.close()
                                    }
                                } else {
                                    imageProxy.close()
                                }
                            }

                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                imageAnalysis,
                                imageCapture // 同时绑定 ImageCapture 快门组件
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                            if (!disposed.get()) {
                                cameraBindError = true
                            }
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // 备用取景器背景 (用于无相机权限或模拟器运行容错)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(Color(0xFF0D1117), Color.Black))),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoCamera,
                        contentDescription = stringResource(R.string.scan_permission),
                        tint = (if (isDark) Color(0xFF22D3EE) else Color(0xFFC0A060)).copy(alpha = 0.4f),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(if (!hasCameraPermission) R.string.scan_permission else R.string.scan_waiting),
                        color = Color.LightGray.copy(alpha = 0.85f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (!hasCameraPermission) {
                        Text(
                            text = stringResource(R.string.scan_permission_hint),
                            color = Color.Gray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = {
                                permissionLauncher.launch(android.Manifest.permission.CAMERA)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = (if (isDark) Color(0xFF22D3EE) else Color(0xFFC0A060)).copy(alpha = 0.15f),
                                contentColor = if (isDark) Color(0xFF22D3EE) else Color(0xFFC0A060)
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, (if (isDark) Color(0xFF22D3EE) else Color(0xFFC0A060)).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(stringResource(R.string.scan_allow), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 绘制对准框与霓虹绿色粗直角四角包边
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .aspectRatio(1.586f) // 完美符合银行卡 85.6 : 53.98 的国际黄金比例
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                ) {
                    if (hasCameraPermission && !cameraBindError && !isScannedTriggered && !isCapturing) {
                        val transition = rememberInfiniteTransition(label = "scanGuide")
                        val scan = transition.animateFloat(0.1f, 0.9f,
                            infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Reverse), label = "scanPosition")
                        Canvas(Modifier.fillMaxSize()) {
                            val y = size.height * scan.value
                            drawLine(NeonCyan.copy(alpha = 0.7f), Offset(size.width * 0.05f, y),
                                Offset(size.width * 0.95f, y), strokeWidth = 1.dp.toPx())
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = stringResource(R.string.scan_align),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.scan_hint),
                    color = Color.LightGray.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // 顶层半透明导航栏
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            AppBackButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
                tint = Color.White,
                containerColor = Color.Black.copy(alpha = 0.48f),
                borderColor = Color.White.copy(alpha = 0.32f)
            )
            Text(
                text = scanTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 底部操控区：快门拍照 + 手动输入
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 快门拍照大按钮
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .background(
                        color = GoldPrimary,
                        shape = CircleShape
                    )
                    .border(4.dp, Color.White, CircleShape)
                    .shadow(elevation = 8.dp, shape = CircleShape)
                    .clickable {
                        takePhotoAndRecognize(context)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = stringResource(R.string.form_camera_shutter_cd),
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }

            // 切换手动直接填写按钮
            TextButton(
                onClick = onSwitchManual,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.35f), shape = RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (secondaryActionUseNfcIcon) Icons.Default.Nfc else Icons.Default.Edit,
                    contentDescription = secondaryActionText,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(secondaryActionText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 快门拍照时的智能 Loading 解析蒙层
        if (isCapturing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = NeonGreen)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(stringResource(R.string.form_camera_capturing), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.form_camera_recognizing), color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * 高清拍照后做多区域 OCR。复杂花纹卡面直接识别整图容易被背景和装饰文字干扰，
 * 因此按「卡片框区域 -> 卡号常见区域 -> 对比度增强区域 -> 全图兜底」逐级尝试。
 */
fun recognizeCardPhoto(rawFile: File, recognizer: TextRecognizer): Pair<String, String>? {
    val ownedBitmaps = mutableListOf<Bitmap>()
    val candidates = mutableListOf<Bitmap>()

    fun own(bitmap: Bitmap?): Bitmap? {
        if (bitmap != null) {
            ownedBitmaps.add(bitmap)
        }
        return bitmap
    }

    fun addCandidate(bitmap: Bitmap?) {
        if (bitmap != null) {
            candidates.add(bitmap)
        }
    }

    return try {
        val fullBitmap = own(decodeOrientedBitmap(rawFile, maxDimension = 2400)) ?: return null
        val cardBitmap = own(cropCenteredCardBitmap(fullBitmap, widthRatio = 0.90f, centerYRatio = 0.52f))
        val numberBand = own(cardBitmap?.let { cropRelativeBitmap(it, 0.04f, 0.34f, 0.96f, 0.72f) })
        val lowerBand = own(cardBitmap?.let { cropRelativeBitmap(it, 0.04f, 0.48f, 0.96f, 0.88f) })
        val enhancedCard = own(cardBitmap?.let { createHighContrastBitmap(it) })
        val enhancedNumberBand = own(numberBand?.let { createHighContrastBitmap(it) })
        val enlargedNumberBand = own(numberBand?.let { createScaledBitmapForOcr(it, maxWidth = 1800) })

        addCandidate(cardBitmap)
        addCandidate(numberBand)
        addCandidate(enlargedNumberBand)
        addCandidate(enhancedNumberBand)
        addCandidate(lowerBand)
        addCandidate(enhancedCard)
        addCandidate(fullBitmap)

        val allText = StringBuilder()
        for (candidate in candidates) {
            val text = try {
                Tasks.await(recognizer.process(InputImage.fromBitmap(candidate, 0))).text
            } catch (e: Exception) {
                ""
            }
            if (text.isNotBlank()) {
                allText.appendLine(text)
                parseCardInfoFromText(text)?.let { return it }
            }
        }
        parseCardInfoFromText(allText.toString())
    } finally {
        ownedBitmaps.forEach { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}

private fun decodeOrientedBitmap(rawFile: File, maxDimension: Int = 2400): Bitmap? {
    val exifInterface = ExifInterface(rawFile.absolutePath)
    val orientation = exifInterface.getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
    )
    val rotationDegrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeFile(rawFile.absolutePath, bounds)
    val sampleSize = calculateBitmapSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }

    var bitmap = BitmapFactory.decodeFile(rawFile.absolutePath, options) ?: return null
    if (rotationDegrees != 0) {
        val matrix = Matrix()
        matrix.postRotate(rotationDegrees.toFloat())
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) {
            bitmap.recycle()
            bitmap = rotated
        }
    }
    return bitmap
}

private fun calculateBitmapSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    if (width <= 0 || height <= 0 || maxDimension <= 0) return 1
    var sampleSize = 1
    var scaledWidth = width
    var scaledHeight = height
    while (scaledWidth / 2 >= maxDimension || scaledHeight / 2 >= maxDimension) {
        sampleSize *= 2
        scaledWidth /= 2
        scaledHeight /= 2
    }
    return sampleSize
}

private fun cropCenteredCardBitmap(
    bitmap: Bitmap,
    widthRatio: Float,
    centerYRatio: Float
): Bitmap? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null

    val cropW = (w * widthRatio).toInt().coerceIn(1, w)
    val cropH = (cropW / 1.586f).toInt().coerceIn(1, h)
    val startX = ((w - cropW) / 2).coerceIn(0, w - cropW)
    val desiredCenterY = (h * centerYRatio).toInt()
    val startY = (desiredCenterY - cropH / 2).coerceIn(0, h - cropH)
    return Bitmap.createBitmap(bitmap, startX, startY, cropW, cropH)
}

private fun cropRelativeBitmap(
    bitmap: Bitmap,
    leftRatio: Float,
    topRatio: Float,
    rightRatio: Float,
    bottomRatio: Float
): Bitmap? {
    val left = (bitmap.width * leftRatio).toInt().coerceIn(0, bitmap.width - 1)
    val top = (bitmap.height * topRatio).toInt().coerceIn(0, bitmap.height - 1)
    val right = (bitmap.width * rightRatio).toInt().coerceIn(left + 1, bitmap.width)
    val bottom = (bitmap.height * bottomRatio).toInt().coerceIn(top + 1, bitmap.height)
    return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
}

private fun createScaledBitmapForOcr(bitmap: Bitmap, maxWidth: Int): Bitmap? {
    if (bitmap.width <= 0 || bitmap.height <= 0 || bitmap.width >= maxWidth) return null
    val scale = (maxWidth.toFloat() / bitmap.width).coerceAtMost(2.2f)
    if (scale <= 1.05f) return null
    val targetW = (bitmap.width * scale).toInt().coerceAtLeast(bitmap.width)
    val targetH = (bitmap.height * scale).toInt().coerceAtLeast(bitmap.height)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
}

private fun createHighContrastBitmap(bitmap: Bitmap): Bitmap {
    val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    for (index in pixels.indices) {
        val color = pixels[index]
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val gray = (r * 0.299f + g * 0.587f + b * 0.114f).toInt()
        val contrasted = ((gray - 128) * 1.65f + 128).toInt().coerceIn(0, 255)
        pixels[index] = (0xFF shl 24) or (contrasted shl 16) or (contrasted shl 8) or contrasted
    }
    output.setPixels(pixels, 0, width, 0, 0, width, height)
    return output
}

/**
 * Exif 物理方向旋转还原并 1.586 银行卡中间比例居中裁剪
 */
fun cropCardImage(context: android.content.Context, rawFile: File, cardId: String): String? {
    try {
        val bitmap = decodeOrientedBitmap(rawFile) ?: return null
        val cropped = cropCenteredCardBitmap(bitmap, widthRatio = 0.85f, centerYRatio = 0.52f) ?: run {
            bitmap.recycle()
            return null
        }

        // 5. 保存剪裁卡片至沙盒 scanned_cards 目录
        val outputDir = File(context.filesDir, "scanned_cards")
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }
        val outputFile = File(outputDir, "${cardId}.jpg")
        outputFile.outputStream().use { out ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }

        // 6. 严密回收 Bitmap 对象，释放 Heap 物理内存，规避 OOM
        bitmap.recycle()
        cropped.recycle()

        return outputFile.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return null
}

/**
 * 从识别出的文本中智能过滤匹配卡号及有效期
 */
fun parseCardInfoFromText(text: String): Pair<String, String>? {
    val normalizedTexts = listOf(text, normalizeOcrDigitLikeText(text)).distinct()
    val candidates = linkedSetOf<String>()

    normalizedTexts.forEach { candidateText ->
        candidateText.lineSequence().forEach { line ->
            collectCardNumberCandidatesFromLine(line, candidates)
        }
        collectCardNumberCandidatesFromDenseText(candidateText, candidates)
    }

    for (candidate in candidates) {
        // 对识别到的潜在卡号执行 Luhn 校验过滤，防噪点和错码。
        if (candidate.length in 13..19 && luhnCheck(candidate)) {
            val expiry = findExpiryFromText(text).ifEmpty { findExpiryFromText(normalizeOcrDigitLikeText(text)) }
            return Pair(candidate, expiry)
        }
    }
    return null
}

private fun collectCardNumberCandidatesFromLine(line: String, output: MutableSet<String>) {
    val digitGroups = Regex("\\d+").findAll(line).map { it.value }.toList()
    for (start in digitGroups.indices) {
        val builder = StringBuilder()
        for (index in start until digitGroups.size) {
            builder.append(digitGroups[index])
            val value = builder.toString()
            when {
                value.length in 13..19 -> output.add(value)
                value.length > 19 -> break
            }
        }
    }

    val compact = line.replace("\\s".toRegex(), "").replace("-", "")
    if (compact.length in 13..19 && compact.all { it.isDigit() }) {
        output.add(compact)
    }
}

private fun collectCardNumberCandidatesFromDenseText(text: String, output: MutableSet<String>) {
    val pattern = Regex("(?:\\d[\\s\\-·•]*){13,23}")
    pattern.findAll(text).forEach { match ->
        val digits = match.value.filter { it.isDigit() }
        if (digits.length in 13..19) {
            output.add(digits)
        } else if (digits.length > 19) {
            for (start in 0..(digits.length - 13)) {
                for (length in 13..19) {
                    if (start + length <= digits.length) {
                        output.add(digits.substring(start, start + length))
                    }
                }
            }
        }
    }
}

private fun normalizeOcrDigitLikeText(text: String): String {
    return buildString(text.length) {
        text.forEach { char ->
            append(
                when (char) {
                    '０' -> '0'
                    '１' -> '1'
                    '２' -> '2'
                    '３' -> '3'
                    '４' -> '4'
                    '５' -> '5'
                    '６' -> '6'
                    '７' -> '7'
                    '８' -> '8'
                    '９' -> '9'
                    'O', 'o', 'D' -> '0'
                    'I', 'l', '|', '!' -> '1'
                    'S', 's' -> '5'
                    'B' -> '8'
                    else -> char
                }
            )
        }
    }
}

/**
 * 银行卡标准卡号 Luhn 逻辑校验算法
 */
fun luhnCheck(number: String): Boolean {
    var sum = 0
    var alternate = false
    for (i in number.length - 1 downTo 0) {
        var n = Character.getNumericValue(number[i])
        if (alternate) {
            n *= 2
            if (n > 9) {
                n = n % 10 + 1
            }
        }
        sum += n
        alternate = !alternate
    }
    return sum % 10 == 0
}

/**
 * 从文本中正则扫描符合 MM/YY 格式的有效期字段
 */
fun findExpiryFromText(text: String): String {
    val keywordPattern = Regex("(?i)(EXP|VALID|THRU|VALID\\s+THRU|有效期)\\D{0,12}(0[1-9]|1[0-2])\\D{0,4}(\\d{2}|\\d{4})")
    keywordPattern.find(text)?.let { match ->
        return formatExpiryValue(match.groupValues[2], match.groupValues[3])
    }

    val separatedPattern = Regex("(?<!\\d)(0[1-9]|1[0-2])\\s*[/\\.\\-]\\s*(\\d{2}|\\d{4})(?!\\d)")
    separatedPattern.find(text)?.let { match ->
        return formatExpiryValue(match.groupValues[1], match.groupValues[2])
    }

    return ""
}

private fun formatExpiryValue(month: String, year: String): String {
    val finalYear = if (year.length == 4) year.takeLast(2) else year
    return "${month.padStart(2, '0')}/$finalYear"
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
            contentScale = ContentScale.Fit
        )
    }
}
