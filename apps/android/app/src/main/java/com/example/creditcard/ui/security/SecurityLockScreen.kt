package com.example.creditcard.ui.security

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.creditcard.R
import com.example.creditcard.theme.DarkBg
import com.example.creditcard.theme.GoldPrimary
import com.example.creditcard.theme.NeonCyan
import com.example.creditcard.theme.NeonRed
import com.example.creditcard.theme.TextGray
import com.example.creditcard.theme.TextMuted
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
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 4.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SecurityHeroIcon(isDark = isDark)
            Spacer(modifier = Modifier.height(14.dp))

            UnlockContent(
                isDark = isDark,
                failedAttempts = state.failedAttempts,
                biometricEnabled = state.biometricEnabled
            )
        }
    }
}

@Composable
private fun SecurityHeroIcon(isDark: Boolean) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background((if (isDark) NeonCyan else GoldPrimary).copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = "安全锁",
            tint = if (isDark) NeonCyan else GoldPrimary,
            modifier = Modifier.size(34.dp)
        )
    }
}

@Composable
private fun UnlockContent(
    isDark: Boolean,
    failedAttempts: Int,
    biometricEnabled: Boolean
) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val biometricLabel = remember(biometricEnabled) { BiometricAuthHelper.modalityLabel(context) }
    val biometricUnlockLabel = remember(biometricEnabled) { BiometricAuthHelper.unlockLabel(context) }
    val biometricAvailable = remember(biometricEnabled) {
        biometricEnabled && BiometricAuthHelper.canAuthenticate(context)
    }

    Text("应用已锁定", style = MaterialTheme.typography.headlineSmall)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = if (biometricEnabled) "请输入数字密码，或使用${biometricLabel}解锁" else "请输入数字密码解锁",
        fontSize = 13.sp,
        color = if (isDark) TextGray else TextMuted,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(18.dp))

    OutlinedTextField(
        value = password,
        onValueChange = { password = it.filter(Char::isDigit).take(12) },
        label = { Text("数字密码") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
        colors = securityTextFieldColors(isDark)
    )
    if (failedAttempts > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "密码错误 $failedAttempts 次${if (failedAttempts >= 5) "，请稍后再试" else ""}",
            color = if (isDark) NeonRed else Color(0xFFD32F2F),
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = {
            busy = true
            scope.launch {
                try {
                    val result = SecurityLockManager.verifyPassword(context, password)
                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    if (result.success) password = ""
                } finally { busy = false }
            }
        },
        enabled = password.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isDark) NeonCyan else GoldPrimary,
            contentColor = if (isDark) DarkBg else Color.White
        )
    ) {
        Icon(Icons.Filled.Lock, contentDescription = "解锁", modifier = Modifier.size(17.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (busy) stringResource(R.string.security_pin_working) else "解锁", fontWeight = FontWeight.Bold)
    }

    if (biometricEnabled) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                val activity = context.findFragmentActivity()
                if (activity == null) {
                    Toast.makeText(context, "当前页面无法调起生物识别解锁", Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                if (!biometricAvailable) {
                    Toast.makeText(context, BiometricAuthHelper.availabilityMessage(context), Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                busy = true
                BiometricAuthHelper.authenticate(
                    activity = activity,
                    title = "${biometricLabel}解锁",
                    subtitle = "验证通过后解锁卡包",
                    onSuccess = {
                        busy = false
                        SecurityLockManager.unlock(context)
                        Toast.makeText(context, "解锁成功", Toast.LENGTH_SHORT).show()
                    },
                    onError = { message ->
                        busy = false
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                )
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.Fingerprint, contentDescription = biometricLabel, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (biometricAvailable) biometricUnlockLabel else "${biometricLabel}不可用")
        }
    }
}

@Composable
private fun securityTextFieldColors(isDark: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = if (isDark) NeonCyan else GoldPrimary,
    focusedLabelColor = if (isDark) NeonCyan else GoldPrimary,
    cursorColor = if (isDark) NeonCyan else GoldPrimary,
    focusedContainerColor = if (isDark) DarkBg else Color.White,
    unfocusedContainerColor = if (isDark) DarkBg else Color.White,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedBorderColor = (if (isDark) TextGray else TextMuted).copy(alpha = 0.32f),
    focusedPlaceholderColor = (if (isDark) TextGray else TextMuted).copy(alpha = 0.7f),
    unfocusedPlaceholderColor = (if (isDark) TextGray else TextMuted).copy(alpha = 0.7f)
)
