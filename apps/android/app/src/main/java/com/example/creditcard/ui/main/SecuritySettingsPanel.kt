package com.example.creditcard.ui.main

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.creditcard.R
import com.example.creditcard.theme.ForestGreen
import com.example.creditcard.theme.NeonGreen
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.ui.components.WalletSection
import com.example.creditcard.utils.BiometricAuthHelper
import com.example.creditcard.utils.SecurityLockManager
import com.example.creditcard.utils.findFragmentActivity
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSecurityPanel(
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val state by SecurityLockManager.state.collectAsState()
    val biometricAvailable = remember(state.enabled, state.biometricEnabled) {
        BiometricAuthHelper.canAuthenticate(context)
    }
    val biometricLabel = remember(state.enabled, state.biometricEnabled) {
        BiometricAuthHelper.modalityLabel(context)
    }
    val biometricUnlockLabel = remember(state.enabled, state.biometricEnabled) {
        BiometricAuthHelper.unlockLabel(context)
    }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var disableDialogVisible by remember { mutableStateOf(false) }
    var disablePassword by remember { mutableStateOf("") }
    var pinBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val mismatchMsg = stringResource(R.string.security_pin_mismatch)
    val updatedMsg = stringResource(R.string.security_pin_updated)
    val lockedMsg = stringResource(R.string.security_locked_toast)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.security_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    AppBackButton(onClick = onBack, contentDescription = stringResource(R.string.back))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            WalletSection(title = stringResource(R.string.security_status_section)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.enabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (state.enabled) {
                                if (isDark) NeonGreen else ForestGreen
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(if (state.enabled) R.string.security_status_on else R.string.security_status_off),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (state.enabled) {
                            Text(
                                text = stringResource(
                                    if (state.biometricEnabled) R.string.security_status_on_bio
                                    else R.string.security_status_on_pin
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!state.enabled) {
                WalletSection(title = stringResource(R.string.security_enable_section)) {
                    SecurityPasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = stringResource(R.string.security_pin_label)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SecurityPasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.security_pin_confirm_label)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (newPassword != confirmPassword) {
                                Toast.makeText(context, mismatchMsg, Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            pinBusy = true
                            scope.launch {
                                try {
                                    val result = SecurityLockManager.setPassword(context, newPassword)
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                    if (result.success) {
                                        newPassword = ""
                                        confirmPassword = ""
                                    }
                                } finally {
                                    pinBusy = false
                                }
                            }
                        },
                        enabled = !pinBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (pinBusy) R.string.security_pin_working else R.string.security_enable_action),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                WalletSection(title = stringResource(R.string.security_change_section)) {
                    SecurityPasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = stringResource(R.string.security_pin_new_label)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SecurityPasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.security_pin_new_confirm_label)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (newPassword != confirmPassword) {
                                Toast.makeText(context, mismatchMsg, Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            pinBusy = true
                            scope.launch {
                                try {
                                    val result = SecurityLockManager.setPassword(context, newPassword)
                                    Toast.makeText(context, if (result.success) updatedMsg else result.message, Toast.LENGTH_SHORT).show()
                                    if (result.success) {
                                        newPassword = ""
                                        confirmPassword = ""
                                    }
                                } finally {
                                    pinBusy = false
                                }
                            }
                        },
                        enabled = !pinBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Password, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (pinBusy) R.string.security_pin_working else R.string.security_pin_save),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                WalletSection(title = stringResource(R.string.security_biometric_section)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(biometricUnlockLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (!biometricAvailable) {
                                Text(
                                    text = BiometricAuthHelper.availabilityMessage(context),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Switch(
                            checked = state.biometricEnabled,
                            enabled = biometricAvailable,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    SecurityLockManager.setBiometricEnabled(context, false)
                                    return@Switch
                                }
                                val activity = context.findFragmentActivity() ?: return@Switch
                                BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = biometricUnlockLabel,
                                    subtitle = biometricLabel,
                                    negativeButtonText = resources.getString(R.string.wallet_cancel),
                                    onSuccess = { SecurityLockManager.setBiometricEnabled(context, true) },
                                    onError = { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
                                )
                            }
                        )
                    }
                }

                WalletSection(title = stringResource(R.string.security_auto_lock_section)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.security_auto_lock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    1 * 60 * 1000L to R.string.security_auto_lock_1m,
                                    5 * 60 * 1000L to R.string.security_auto_lock_5m,
                                    15 * 60 * 1000L to R.string.security_auto_lock_15m,
                                    30 * 60 * 1000L to R.string.security_auto_lock_30m
                                ).forEach { (timeoutMs, labelRes) ->
                                    val selected = state.autoLockTimeoutMs == timeoutMs
                                    Surface(
                                        onClick = { SecurityLockManager.setAutoLockTimeoutMs(context, timeoutMs) },
                                        modifier = Modifier.weight(1f),
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
                                        shadowElevation = if (selected) 1.dp else 0.dp
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                WalletSection(title = stringResource(R.string.security_actions_section)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                SecurityLockManager.lock(context)
                                Toast.makeText(context, lockedMsg, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.security_lock_now))
                        }
                        OutlinedButton(
                            onClick = { disableDialogVisible = true },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.security_disable_action))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (disableDialogVisible) {
        AlertDialog(
            onDismissRequest = {
                if (!pinBusy) {
                    disableDialogVisible = false
                    disablePassword = ""
                }
            },
            title = { Text(stringResource(R.string.security_disable_action)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.security_disable_dialog_body))
                    SecurityPasswordField(
                        value = disablePassword,
                        onValueChange = { disablePassword = it },
                        label = stringResource(R.string.security_pin_current_label)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !pinBusy,
                    onClick = {
                        pinBusy = true
                        scope.launch {
                            try {
                                val result = SecurityLockManager.disableWithPassword(context, disablePassword)
                                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                if (result.success) {
                                    disablePassword = ""
                                    disableDialogVisible = false
                                }
                            } finally {
                                pinBusy = false
                            }
                        }
                    }
                ) {
                    Text(
                        text = stringResource(if (pinBusy) R.string.security_pin_working else R.string.security_disable_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !pinBusy,
                    onClick = {
                        disableDialogVisible = false
                        disablePassword = ""
                    }
                ) {
                    Text(stringResource(R.string.wallet_cancel))
                }
            }
        )
    }
}

@Composable
private fun SecurityPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(12)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.NumberPassword
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
