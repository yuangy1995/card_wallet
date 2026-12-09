package com.example.creditcard.ui.security

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.creditcard.R
import com.example.creditcard.theme.NeonRed
import com.example.creditcard.utils.AppStorageManager
import com.example.creditcard.utils.BiometricAuthHelper
import com.example.creditcard.utils.SecurityLockManager
import com.example.creditcard.utils.findFragmentActivity
import kotlinx.coroutines.launch

@Composable
fun SecurityLockScreen(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val state by SecurityLockManager.state.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        UnlockContent(
            isDark = isDark,
            failedAttempts = state.failedAttempts,
            biometricEnabled = state.biometricEnabled,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 340.dp)
        )
    }
}

@Composable
private fun UnlockContent(
    isDark: Boolean,
    failedAttempts: Int,
    biometricEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var allowLongPinSubmit by remember { mutableStateOf(false) }
    var showForgotStep1 by remember { mutableStateOf(false) }
    var showForgotStep2 by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val forgotResetDoneMsg = stringResource(R.string.security_forgot_reset_done)
    val biometricLabel = remember(biometricEnabled) { BiometricAuthHelper.modalityLabel(context) }
    val biometricUnlockLabel = remember(biometricEnabled) { BiometricAuthHelper.unlockLabel(context) }
    val biometricAvailable = remember(biometricEnabled) {
        biometricEnabled && BiometricAuthHelper.canAuthenticate(context)
    }
    val unlockSuccessMsg = stringResource(R.string.security_unlock_success)

    fun triggerBiometric() {
        val activity = context.findFragmentActivity() ?: return
        if (!biometricAvailable) {
            Toast.makeText(context, BiometricAuthHelper.availabilityMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = biometricUnlockLabel,
            subtitle = resources.getString(R.string.security_lock_screen_subtitle_bio),
            negativeButtonText = resources.getString(R.string.wallet_cancel),
            onSuccess = {
                busy = false
                SecurityLockManager.unlock(context)
                Toast.makeText(context, unlockSuccessMsg, Toast.LENGTH_SHORT).show()
            },
            onError = { message ->
                busy = false
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        )
    }

    fun submitPin(candidate: String, autoFromSixDigits: Boolean = false) {
        if (candidate.isBlank() || busy) return
        busy = true
        scope.launch {
            try {
                val result = SecurityLockManager.verifyPassword(context, candidate)
                if (result.success) {
                    password = ""
                    allowLongPinSubmit = false
                    Toast.makeText(context, unlockSuccessMsg, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    if (autoFromSixDigits) {
                        allowLongPinSubmit = true
                    }
                    password = ""
                }
            } finally {
                busy = false
            }
        }
    }

    fun onDigit(digit: String) {
        if (busy || password.length >= 12) return
        val next = password + digit
        password = next
        // 严格对齐设计图：输入满 6 位自动即时验证解锁，无需底部多余按钮
        if (next.length == 6 && !allowLongPinSubmit) {
            submitPin(next, autoFromSixDigits = true)
        }
    }

    Column(
        modifier = modifier.padding(top = 48.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 顶部极简锁徽 + 标题 + 6 位圆点指示
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                modifier = Modifier.size(54.dp),
                shape = RoundedCornerShape(17.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.settings_security),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.security_lock_screen_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (biometricEnabled) R.string.security_lock_screen_subtitle_bio
                    else R.string.security_lock_screen_subtitle_pin
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(26.dp))

            val dotCount = maxOf(6, password.length)
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(dotCount) { index ->
                    val filled = index < password.length
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else if (failedAttempts > 0) {
                Text(
                    text = stringResource(
                        if (failedAttempts >= 5) R.string.security_lock_failed_wait else R.string.security_lock_failed,
                        failedAttempts
                    ),
                    color = if (isDark) NeonRed else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (allowLongPinSubmit && password.length >= 6 && !busy) {
                TextButton(onClick = { submitPin(password) }) {
                    Text(stringResource(R.string.security_unlock_action), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 严格对齐设计图：3×4 纯净大圆角数字键盘（左下指纹 / 中间 0 / 右下退格）
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 276.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            ).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    row.forEach { digit ->
                        KeypadDigitButton(
                            digit = digit,
                            enabled = !busy && password.length < 12,
                            modifier = Modifier.weight(1f),
                            onClick = { onDigit(digit) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f).height(60.dp), contentAlignment = Alignment.Center) {
                    if (biometricEnabled) {
                        IconButton(
                            onClick = ::triggerBiometric,
                            enabled = !busy,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = biometricLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
                KeypadDigitButton(
                    digit = "0",
                    enabled = !busy && password.length < 12,
                    modifier = Modifier.weight(1f),
                    onClick = { onDigit("0") }
                )
                Box(modifier = Modifier.weight(1f).height(60.dp), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = { if (password.isNotEmpty()) password = password.dropLast(1) },
                        enabled = !busy && password.isNotEmpty(),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Backspace,
                            contentDescription = stringResource(R.string.wallet_batch_delete),
                            tint = if (password.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = { showForgotStep1 = true },
                enabled = !busy
            ) {
                Text(
                    text = stringResource(R.string.security_forgot_pin_button),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showForgotStep1) {
        AlertDialog(
            onDismissRequest = { showForgotStep1 = false },
            title = { Text(stringResource(R.string.security_forgot_step1_title)) },
            text = { Text(stringResource(R.string.security_forgot_step1_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForgotStep1 = false
                        showForgotStep2 = true
                    }
                ) {
                    Text(
                        text = stringResource(R.string.security_forgot_step1_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotStep1 = false }) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }

    if (showForgotStep2) {
        AlertDialog(
            onDismissRequest = { if (!busy) showForgotStep2 = false },
            title = { Text(stringResource(R.string.security_forgot_step2_title)) },
            text = { Text(stringResource(R.string.security_forgot_step2_body)) },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                AppStorageManager.resetApplicationData(context)
                                showForgotStep2 = false
                                password = ""
                                Toast.makeText(context, forgotResetDoneMsg, Toast.LENGTH_SHORT).show()
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.security_forgot_step2_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showForgotStep2 = false }) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
