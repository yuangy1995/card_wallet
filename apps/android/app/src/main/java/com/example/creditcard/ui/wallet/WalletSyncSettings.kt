package com.example.creditcard.ui.wallet

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.creditcard.R
import com.example.creditcard.theme.ForestGreen
import com.example.creditcard.theme.NeonGreen
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.ui.components.WalletSection
import com.example.creditcard.utils.SyncCoordinator
import com.example.creditcard.utils.SyncNetworkPreference
import com.example.creditcard.utils.ThemeManager
import com.example.creditcard.utils.WebDAVClient
import com.example.creditcard.utils.WebDAVConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 兼容中文输入法下常见网址标点误输入，确保域名中的点号与斜杠正常生效。 */
private fun normalizeUrlInput(raw: String): String = raw
    .replace('。', '.')
    .replace('．', '.')
    .replace('：', ':')
    .replace('／', '/')

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletSyncSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark by ThemeManager.isDarkTheme.collectAsState()
    val initialLoad = remember { runCatching { SyncCoordinator.loadConfig(context) } }
    var saved by remember { mutableStateOf(initialLoad.getOrDefault(WebDAVConfig())) }
    var draft by remember { mutableStateOf(saved.copy(isEnabled = true)) }
    var editing by remember { mutableStateOf(!saved.isReadyForSync) }
    var testing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(if (initialLoad.isFailure) R.string.wallet_sync_load_failed else null) }
    var testPassed by remember { mutableStateOf<Boolean?>(null) }
    val status by SyncCoordinator.syncStatus.collectAsState()
    val progress by SyncCoordinator.syncProgress.collectAsState()
    val okColor = if (isDark) NeonGreen else ForestGreen

    fun cancelEdit() {
        draft = saved.copy(isEnabled = true)
        editing = false
        error = null
        testPassed = null
    }
    BackHandler(enabled = editing && saved.isReadyForSync) { cancelEdit() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(if (editing) R.string.wallet_sync_edit else R.string.settings_sync),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            },
            navigationIcon = {
                AppBackButton(onClick = { if (editing && saved.isReadyForSync) cancelEdit() else onBack() })
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!editing) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val isSyncing = status.isSyncing
                        val isError = !isSyncing && status.type == "error"
                        val isOk = !isSyncing && status.type == "success" && !status.pending
                        val syncingBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        val syncingFg = MaterialTheme.colorScheme.primary
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSyncing -> syncingBg
                                            isError -> MaterialTheme.colorScheme.errorContainer
                                            isOk -> okColor.copy(alpha = 0.14f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSyncing) {
                                    val spin by rememberInfiniteTransition(label = "walletSyncSpin").animateFloat(
                                        initialValue = 0f,
                                        targetValue = -360f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(durationMillis = 1000, easing = LinearEasing),
                                            repeatMode = RepeatMode.Restart
                                        ),
                                        label = "walletSyncRotation"
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = spin },
                                        tint = syncingFg
                                    )
                                } else {
                                    Icon(
                                        imageVector = when {
                                            isError -> Icons.Rounded.CloudOff
                                            isOk -> Icons.Rounded.CloudDone
                                            else -> Icons.Rounded.CloudQueue
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = when {
                                            isError -> MaterialTheme.colorScheme.error
                                            isOk -> okColor
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(
                                        when {
                                            status.isSyncing -> R.string.wallet_sync_busy
                                            isError -> R.string.wallet_sync_error
                                            isOk -> R.string.wallet_sync_current
                                            else -> R.string.wallet_sync_configured
                                        }
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.wallet_sync_always_on),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SyncInfoRow(stringResource(R.string.wallet_sync_server), Uri.parse(saved.url).host.orEmpty())
                            SyncInfoRow(stringResource(R.string.wallet_sync_user), saved.user)
                        }

                        if (status.isSyncing) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (progress.total > 0) {
                                    LinearProgressIndicator(
                                        progress = { progress.step.toFloat() / progress.total },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                        drawStopIndicator = {}
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                                    )
                                }
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (isError || status.pending) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { SyncCoordinator.requestManualSync(context) },
                                enabled = !status.isSyncing,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = CircleShape
                            ) {
                                Text(stringResource(R.string.wallet_sync_now), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { draft = saved.copy(isEnabled = true); editing = true; testPassed = null },
                                enabled = !status.isSyncing,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(stringResource(R.string.wallet_sync_edit), maxLines = 1)
                            }
                        }
                        if (status.isSyncing) {
                            TextButton(
                                onClick = { SyncCoordinator.cancelCurrentSync(context) },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(stringResource(R.string.wallet_sync_cancel_run))
                            }
                        }
                    }
                }

                WalletSection(stringResource(R.string.wallet_sync_network)) {
                    WalletSyncNetworkSelector(saved.networkPreference) { choice ->
                        saved = saved.copy(networkPreference = choice, isEnabled = true)
                        SyncCoordinator.saveConfig(context, saved)
                    }
                }
            } else {
                WalletSection(stringResource(R.string.wallet_sync_server)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = draft.url,
                            onValueChange = {
                                draft = draft.copy(url = normalizeUrlInput(it))
                                error = null
                                testPassed = null
                            },
                            label = { Text(stringResource(R.string.wallet_sync_url)) },
                            placeholder = { Text("https://example.com/dav") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(19.dp))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            enabled = !testing,
                            modifier = Modifier.fillMaxWidth().testTag("sync_url"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        if (draft.url.trim().startsWith("http://", ignoreCase = true)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = stringResource(R.string.wallet_sync_http_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draft.user,
                            onValueChange = {
                                draft = draft.copy(user = it)
                                error = null
                                testPassed = null
                            },
                            label = { Text(stringResource(R.string.wallet_sync_user)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(19.dp))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            enabled = !testing,
                            modifier = Modifier.fillMaxWidth().testTag("sync_user"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        WalletSecretField(
                            value = draft.pass,
                            onChange = { draft = draft.copy(pass = it); error = null; testPassed = null },
                            title = stringResource(R.string.wallet_sync_password),
                            leadingIcon = Icons.Outlined.Lock,
                            enabled = !testing
                        )
                    }
                }

                WalletSection(stringResource(R.string.wallet_sync_key)) {
                    WalletSecretField(
                        value = draft.syncPassword,
                        onChange = { draft = draft.copy(syncPassword = it); error = null },
                        title = stringResource(R.string.wallet_sync_key),
                        leadingIcon = Icons.Outlined.Key,
                        enabled = !testing
                    )
                }

                WalletSection(stringResource(R.string.wallet_sync_network)) {
                    WalletSyncNetworkSelector(draft.networkPreference) { draft = draft.copy(networkPreference = it) }
                }

                error?.let { errRes ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = stringResource(errRes),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                testPassed?.let { passed ->
                    val tint = if (passed) okColor else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (passed) okColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = tint
                            )
                            Text(
                                text = stringResource(if (passed) R.string.wallet_sync_test_success else R.string.wallet_sync_test_failed),
                                color = tint,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val candidate = draft.copy(url = draft.url.trim(), user = draft.user.trim(), isEnabled = true)
                            val address = Uri.parse(candidate.url)
                            if (candidate.url.isBlank() || candidate.user.isBlank() || candidate.pass.isBlank() ||
                                address.scheme !in listOf("https", "http") || address.host.isNullOrBlank() || address.userInfo != null
                            ) {
                                error = R.string.wallet_sync_invalid
                                return@OutlinedButton
                            }
                            testing = true
                            testPassed = null
                            scope.launch {
                                try {
                                    val outcome = withContext(Dispatchers.IO) {
                                        WebDAVClient.testConnection(candidate.url, candidate.user, candidate.pass)
                                    }
                                    testPassed = outcome.first
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    testPassed = false
                                } finally {
                                    testing = false
                                }
                            }
                        },
                        enabled = !testing && !status.isSyncing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        if (testing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(stringResource(R.string.wallet_sync_test), maxLines = 1)
                        }
                    }
                    Button(
                        onClick = {
                            val candidate = draft.copy(url = draft.url.trim(), user = draft.user.trim(), isEnabled = true)
                            val address = Uri.parse(candidate.url)
                            if (!candidate.isReadyForSync || address.scheme !in listOf("https", "http") ||
                                address.host.isNullOrBlank() || address.userInfo != null
                            ) {
                                error = R.string.wallet_sync_invalid
                                return@Button
                            }
                            if (candidate.syncPassword != saved.syncPassword && candidate.syncPassword.length < 10) {
                                error = R.string.wallet_sync_short_key
                                return@Button
                            }
                            SyncCoordinator.saveConfig(context, candidate)
                            saved = candidate
                            editing = false
                            error = null
                            testPassed = null
                            SyncCoordinator.requestManualSync(context)
                        },
                        enabled = !testing && !status.isSyncing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = CircleShape
                    ) {
                        Text(stringResource(R.string.wallet_sync_save), maxLines = 1)
                    }
                }
                if (saved.isReadyForSync) {
                    TextButton(
                        onClick = { cancelEdit() },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(stringResource(R.string.wallet_cancel))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SyncInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WalletSecretField(
    value: String,
    onChange: (String) -> Unit,
    title: String,
    leadingIcon: ImageVector,
    enabled: Boolean
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(title) },
        leadingIcon = { Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(19.dp)) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(if (visible) R.string.wallet_hide_secret else R.string.wallet_show_secret)
                )
            }
        }
    )
}

@Composable
internal fun WalletSyncNetworkSelector(value: SyncNetworkPreference, onChange: (SyncNetworkPreference) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SyncNetworkPreference.entries.forEach { choice ->
                val active = value == choice
                Surface(
                    onClick = { onChange(choice) },
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (active) 1.dp else 0.dp
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(
                                if (choice == SyncNetworkPreference.WIFI_ONLY) R.string.wallet_wifi_only else R.string.wallet_wifi_mobile
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
