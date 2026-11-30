package com.example.creditcard.ui.update

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.creditcard.R
import com.example.creditcard.theme.ForestGreen
import com.example.creditcard.theme.NeonGreen
import com.example.creditcard.ui.components.AppBackButton
import com.example.creditcard.update.*
import com.example.creditcard.utils.AppIconManager
import com.example.creditcard.utils.ThemeManager
import java.util.Locale

// Activity 持有同一个更新器，设置页与提示窗共享下载状态。
val LocalAppUpdater = staticCompositionLocalOf<AppUpdater> { error("AppUpdater is not provided") }

@Composable
fun AppUpdateHost(locked: Boolean) {
    val updater = LocalAppUpdater.current
    val state by updater.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (!locked) updater.checkAutomatically() }
    LaunchedEffect(locked) { if (!locked) updater.checkAutomatically() }
    if (locked || !state.showDialog || state.release == null) return
    val release = state.release!!
    AlertDialog(
        onDismissRequest = updater::dismissDialog,
        icon = { Icon(Icons.Outlined.SystemUpdate, null) },
        title = { Text(stringResource(R.string.update_available, release.versionName)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = release.notes.ifBlank { stringResource(R.string.update_no_notes) },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.update_size, String.format(Locale.getDefault(), "%.1f", release.asset.size / 1048576.0)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UpdateStatus(state)
            }
        },
        confirmButton = { UpdateAction(state, updater, fullWidth = false) },
        dismissButton = {
            TextButton(onClick = updater::dismissDialog) { Text(stringResource(R.string.update_later)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettingsPanel(onBack: () -> Unit) {
    val updater = LocalAppUpdater.current
    val state by updater.state.collectAsStateWithLifecycle()
    val currentIcon by AppIconManager.currentIcon.collectAsState()
    val isDark by ThemeManager.isDarkTheme.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.update_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = { AppBackButton(onBack) },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 顶部版本与状态主卡片
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(currentIcon.previewRes),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                text = stringResource(R.string.update_current, updater.currentVersion),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    UpdateStatusBanner(state = state, isDark = isDark)

                    state.release?.let { release ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NewReleases,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.update_available, release.versionName),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.update_size,
                                        String.format(Locale.getDefault(), "%.1f", release.asset.size / 1048576.0)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = release.notes.ifBlank { stringResource(R.string.update_no_notes) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    UpdateAction(state = state, updater = updater, fullWidth = true)
                }
            }

            // 更新偏好与官方发布页（统一分组卡片）
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val automaticLabel = stringResource(R.string.update_auto)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { updater.setAutomatic(!state.automatic) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                imageVector = Icons.Outlined.AutoMode,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = automaticLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.automatic,
                            onCheckedChange = updater::setAutomatic,
                            modifier = Modifier.semantics { contentDescription = automaticLabel }
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )

                    val autoDownloadLabel = stringResource(R.string.update_auto_download)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { updater.setAutoDownload(!state.autoDownload) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = autoDownloadLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.autoDownload,
                            onCheckedChange = updater::setAutoDownload,
                            modifier = Modifier.semantics { contentDescription = autoDownloadLabel }
                        )
                    }

                    AnimatedVisibility(
                        visible = state.autoDownload,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    UpdateDownloadNetwork.entries.forEach { choice ->
                                        val active = state.downloadNetwork == choice
                                        Surface(
                                            onClick = { updater.setDownloadNetwork(choice) },
                                            modifier = Modifier.weight(1f),
                                            shape = CircleShape,
                                            color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                                            shadowElevation = if (active) 1.dp else 0.dp
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        if (choice == UpdateDownloadNetwork.WIFI_ONLY) R.string.update_download_network_wifi
                                                        else R.string.update_download_network_any
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (active) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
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

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun UpdateStatusBanner(state: UpdateState, isDark: Boolean) {
    val okColor = if (isDark) NeonGreen else ForestGreen
    when (state.phase) {
        UpdatePhase.CHECKING -> Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.update_checking),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        UpdatePhase.CURRENT -> Surface(
            shape = CircleShape,
            color = okColor.copy(alpha = 0.12f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(15.dp), tint = okColor)
                Text(
                    text = stringResource(R.string.update_latest),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = okColor
                )
            }
        }
        UpdatePhase.DOWNLOADING -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.update_downloading, state.progress),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                drawStopIndicator = {}
            )
        }
        UpdatePhase.READY -> Surface(
            shape = CircleShape,
            color = okColor.copy(alpha = 0.12f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(15.dp), tint = okColor)
                Text(
                    text = stringResource(R.string.update_ready),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = okColor
                )
            }
        }
        else -> Unit
    }

    state.message?.let { msgRes ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(msgRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun UpdateStatus(state: UpdateState) {
    when (state.phase) {
        UpdatePhase.CHECKING -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.update_checking))
        }
        UpdatePhase.CURRENT -> Text(stringResource(R.string.update_latest))
        UpdatePhase.DOWNLOADING -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.update_downloading, state.progress))
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                drawStopIndicator = {}
            )
        }
        UpdatePhase.READY -> Text(stringResource(R.string.update_ready))
        else -> Unit
    }
    state.message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun UpdateAction(state: UpdateState, updater: AppUpdater, fullWidth: Boolean) {
    val context = LocalContext.current
    var needsPermission by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        needsPermission = !updater.canInstall()
    }
    val btnModifier = if (fullWidth) Modifier.fillMaxWidth().height(48.dp) else Modifier
    when (state.phase) {
        UpdatePhase.CHECKING -> Unit
        UpdatePhase.DOWNLOADING -> OutlinedButton(
            onClick = updater::cancelDownload,
            modifier = btnModifier,
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(stringResource(R.string.update_cancel))
        }
        UpdatePhase.READY -> Column(
            modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (needsPermission) {
                Text(
                    text = stringResource(R.string.update_permission_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    if (updater.canInstall()) {
                        needsPermission = false
                        updater.install(context)
                    } else {
                        needsPermission = true
                        try { permissionLauncher.launch(updater.permissionIntent()) }
                        catch (_: Exception) { updater.reportPermissionFailure() }
                    }
                },
                modifier = btnModifier,
                shape = CircleShape
            ) {
                Text(stringResource(R.string.update_install))
            }
        }
        else -> Button(
            onClick = {
                if (state.release != null) updater.download() else updater.check()
            },
            modifier = btnModifier,
            shape = CircleShape
        ) {
            Text(stringResource(if (state.release != null) R.string.update_download else R.string.update_check))
        }
    }
}
