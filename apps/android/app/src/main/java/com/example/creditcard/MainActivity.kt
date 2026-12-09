package com.example.creditcard

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelProvider
import com.example.creditcard.update.AppUpdater
import com.example.creditcard.ui.update.AppUpdateHost
import com.example.creditcard.ui.update.LocalAppUpdater
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.example.creditcard.theme.CreditCardTheme
import com.example.creditcard.ui.security.SecurityLockScreen
import com.example.creditcard.ui.security.LocalCardsLoadingScreen
import com.example.creditcard.utils.AppIconManager
import com.example.creditcard.utils.AppLanguageManager
import com.example.creditcard.utils.LocalCardLoadState
import com.example.creditcard.utils.SecurityLockManager
import com.example.creditcard.utils.SyncCoordinator
import com.example.creditcard.utils.ThemeManager

import com.example.creditcard.utils.EmvCardReader
import com.example.creditcard.utils.NfcScannerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主页面 Activity，按页面需求启停 NFC 前台事件捕捉与分发
 */
class MainActivity : FragmentActivity() {

    private var nfcAdapter: NfcAdapter? = null
    private var pendingIntent: PendingIntent? = null
    private var isActivityResumed = false
    private var isNfcDispatchEnabled = false
    private var nfcReadJob: Job? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        // 1. 初始化本地主题、语言、应用图标偏好及数据仓库
        ThemeManager.init(this)
        AppLanguageManager.init(this)
        AppIconManager.init(this)
        SecurityLockManager.init(this)
        com.example.creditcard.utils.CardSystemNotifier.scheduleDailyReminderWork(applicationContext)
        if (savedInstanceState == null) {
            SecurityLockManager.lockIfEnabled(this)
        }

        // 2. 初始化 NFC 适配器及前台调度意图
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        pendingIntent = PendingIntent.getActivity(this, 0, intent, pendingFlags)

        lifecycleScope.launch {
            NfcScannerManager.readerEnabled.collect {
                updateNfcForegroundDispatch()
            }
        }
        lifecycleScope.launch {
            SecurityLockManager.state.collect {
                if (it.locked) {
                    CardFormPrefillStore.clear()
                }
                SyncCoordinator.setSuspended(applicationContext, it.locked)
                updateNfcForegroundDispatch()
            }
        }

        enableEdgeToEdge()
        val appUpdater = ViewModelProvider(this)[AppUpdater::class.java]
        setContent {
            // 监听全局主题状态，动态响应热切换
            val isDark by ThemeManager.isDarkTheme.collectAsState()
            val securityState by SecurityLockManager.state.collectAsState()
            val localDataState by SyncCoordinator.localDataState.collectAsState()

            // 系统栏图标跟随应用主题，确保深浅色模式均清晰可见。
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
            
            CreditCardTheme(darkTheme = isDark) { 
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { 
                    Box(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalAppUpdater provides appUpdater) {
                            if (!securityState.locked) {
                                if (localDataState == LocalCardLoadState.READY) MainNavigation()
                                else LocalCardsLoadingScreen(
                                    state = localDataState,
                                    onRetry = { SyncCoordinator.initLocalData(applicationContext) }
                                )
                            }
                            AppUpdateHost(locked = securityState.locked || localDataState != LocalCardLoadState.READY)
                        }
                        if (securityState.locked) {
                            SecurityLockScreen(
                                isDark = isDark,
                                modifier = Modifier.zIndex(100f)
                            )
                        }
                    }
                } 
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        SecurityLockManager.refreshLockState(this)
        updateNfcForegroundDispatch()
    }

    override fun onPause() {
        super.onPause()
        isActivityResumed = false
        SecurityLockManager.markInactive(this)
        disableNfcForegroundDispatch()
    }

    private fun updateNfcForegroundDispatch() {
        val shouldEnable = isActivityResumed &&
            NfcScannerManager.isReaderEnabled &&
            !SecurityLockManager.state.value.locked

        if (shouldEnable) {
            enableNfcForegroundDispatch()
        } else {
            disableNfcForegroundDispatch()
        }
    }

    private fun enableNfcForegroundDispatch() {
        if (isNfcDispatchEnabled) return
        val adapter = nfcAdapter ?: return
        val intent = pendingIntent ?: return
        try {
            adapter.enableForegroundDispatch(this, intent, null, null)
            isNfcDispatchEnabled = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun disableNfcForegroundDispatch() {
        nfcReadJob?.cancel()
        nfcReadJob = null
        if (!isNfcDispatchEnabled) return
        try {
            nfcAdapter?.disableForegroundDispatch(this)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            isNfcDispatchEnabled = false
        }
    }

    /**
     * 当在前台拦截到 NFC 感应卡片时的回调
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!NfcScannerManager.isReaderEnabled) {
            return
        }
        if (SecurityLockManager.state.value.locked) {
            Toast.makeText(this, getString(R.string.nfc_unlock_first), Toast.LENGTH_SHORT).show()
            return
        }
        val action = intent.action
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == action ||
            NfcAdapter.ACTION_TECH_DISCOVERED == action ||
            NfcAdapter.ACTION_TAG_DISCOVERED == action) {
            
            // 1. 获取 EMV 实体卡片
            val tag = IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)

            if (tag != null) {
                // 启动前分发正在读取状态
                NfcScannerManager.onReadingStarted()
                nfcReadJob?.cancel()
                nfcReadJob = lifecycleScope.launch {
                    var finishedNotified = false
                    try {
                        val cardInfo = withContext(Dispatchers.IO) {
                            EmvCardReader.readCard(tag)
                        }
                        if (!isActivityResumed || SecurityLockManager.state.value.locked) {
                            NfcScannerManager.onReadingFinished()
                            finishedNotified = true
                            return@launch
                        }
                        NfcScannerManager.onReadingFinished()
                        finishedNotified = true
                        if (cardInfo != null) {
                            val (scannedNo, scannedVal) = cardInfo
                            NfcScannerManager.onCardScanned(scannedNo, scannedVal)
                            val lastFour = scannedNo.filter(Char::isDigit).takeLast(4)
                            val message = if (lastFour.isNotEmpty()) {
                                getString(R.string.nfc_read_success_last4, lastFour)
                            } else {
                                getString(R.string.nfc_read_success)
                            }
                            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                        } else {
                            NfcScannerManager.onUnsupportedCardDetected()
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.nfc_read_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } finally {
                        if (!finishedNotified) {
                            NfcScannerManager.onReadingFinished()
                        }
                    }
                }
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.nfc_read_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
