package com.example.creditcard.ui.wallet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.creditcard.R
import com.example.creditcard.utils.AppIconManager
import com.example.creditcard.utils.AppIconOption
import com.example.creditcard.utils.AppLanguage
import com.example.creditcard.utils.AppLanguageManager
import com.example.creditcard.utils.AppThemeMode
import com.example.creditcard.utils.ThemeManager

/**
 * 单行紧凑三态外观模式切换（自动 / 浅色 / 深色）。
 */
@Composable
internal fun WalletThemePicker() {
    val context = LocalContext.current
    val current by ThemeManager.themeMode.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("wallet_theme_picker"),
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
                imageVector = Icons.Outlined.WbSunny,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.wallet_theme_mode_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    AppThemeMode.SYSTEM to R.string.wallet_theme_auto_short,
                    AppThemeMode.LIGHT to R.string.theme_light,
                    AppThemeMode.DARK to R.string.theme_dark
                ).forEach { (mode, labelRes) ->
                    val checked = current == mode
                    Surface(
                        onClick = { ThemeManager.setThemeMode(context, mode) },
                        modifier = Modifier
                            .semantics { selected = checked }
                            .testTag("wallet_theme_${mode.name}"),
                        shape = CircleShape,
                        color = if (checked) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shadowElevation = if (checked) 1.dp else 0.dp
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 收起式应用图标行：默认只占一行（右侧显示当前图标缩略图 + 名称），点击后弹出底部抽屉选择 4 套图标。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletAppIconPicker() {
    val context = LocalContext.current
    val current by AppIconManager.currentIcon.collectAsState()
    var showSheet by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { showSheet = true }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("wallet_app_icon_picker"),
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
                imageVector = Icons.Outlined.GridView,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.app_icon_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Image(
            painter = painterResource(current.previewRes),
            contentDescription = stringResource(current.labelRes),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
        )
        Text(
            text = stringResource(current.labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("wallet_app_icon_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.wallet_app_icon_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showSheet = false }) {
                        Text(stringResource(R.string.wallet_done))
                    }
                }
                AppIconOption.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { option ->
                            val checked = current == option
                            Surface(
                                onClick = { AppIconManager.setIcon(context, option) },
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { selected = checked }
                                    .testTag("wallet_icon_${option.id}"),
                                shape = RoundedCornerShape(18.dp),
                                color = if (checked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    if (checked) 1.5.dp else 1.dp,
                                    if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(option.previewRes),
                                        contentDescription = stringResource(option.labelRes),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
                                    )
                                    Text(
                                        text = stringResource(option.labelRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (checked) {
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
    }
}

/**
 * 自定义显示开关：控制展开卡面上是否展示金属 EMV 芯片与闪付图标。
 */
@Composable
internal fun WalletCardChipToggleRow() {
    val walletPreferences = rememberWalletPreferences()
    val checked = walletPreferences.state.showCardChip

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { walletPreferences.setShowCardChip(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("wallet_chip_toggle"),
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
                imageVector = Icons.Outlined.Memory,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.wallet_card_chip_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Switch(
            checked = checked,
            onCheckedChange = walletPreferences::setShowCardChip,
            modifier = Modifier.testTag("wallet_chip_switch")
        )
    }
}

/**
 * 收起式卡片提醒配置行（与语言、应用图标保持一致的底部抽屉交互）：
 * 点击展开账单提醒、年费提醒、卡片过期提醒三项独立开关。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletReminderSettingsPicker() {
    val walletPreferences = rememberWalletPreferences()
    val reminders = walletPreferences.state.reminders
    var showSheet by remember { mutableStateOf(false) }

    val enabledCount = listOf(reminders.bill, reminders.annual, reminders.expiry).count { it }
    val summaryText = when (enabledCount) {
        0 -> stringResource(R.string.wallet_reminders_summary_none)
        3 -> stringResource(R.string.wallet_reminders_summary_all)
        else -> stringResource(R.string.wallet_reminders_summary_count, enabledCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { showSheet = true }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("wallet_reminders_picker"),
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
                imageVector = Icons.Outlined.Notifications,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.wallet_reminders_section_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = summaryText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .testTag("wallet_reminders_sheet")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.wallet_reminders_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showSheet = false }) {
                        Text(stringResource(R.string.wallet_done))
                    }
                }
                WalletReminderToggleGroup()
            }
        }
    }
}

/**
 * 三项独立卡片提醒开关（账单提醒默认关闭，年费与卡片过期提醒默认开启）。
 */
@Composable
internal fun WalletReminderToggleGroup() {
    val walletPreferences = rememberWalletPreferences()
    val reminders = walletPreferences.state.reminders

    WalletReminderSwitchRow(
        icon = Icons.Outlined.CalendarMonth,
        title = stringResource(R.string.wallet_reminder_bill_title),
        desc = stringResource(R.string.wallet_reminder_bill_desc),
        checked = reminders.bill,
        onCheckedChange = walletPreferences::setReminderBillEnabled,
        rowTag = "wallet_reminder_bill_toggle",
        switchTag = "wallet_reminder_bill_switch"
    )
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    )
    WalletReminderSwitchRow(
        icon = Icons.Outlined.Payments,
        title = stringResource(R.string.wallet_reminder_annual_title),
        desc = stringResource(R.string.wallet_reminder_annual_desc),
        checked = reminders.annual,
        onCheckedChange = walletPreferences::setReminderAnnualEnabled,
        rowTag = "wallet_reminder_annual_toggle",
        switchTag = "wallet_reminder_annual_switch"
    )
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    )
    WalletReminderSwitchRow(
        icon = Icons.Outlined.EventBusy,
        title = stringResource(R.string.wallet_reminder_expiry_title),
        desc = stringResource(R.string.wallet_reminder_expiry_desc),
        checked = reminders.expiry,
        onCheckedChange = walletPreferences::setReminderExpiryEnabled,
        rowTag = "wallet_reminder_expiry_toggle",
        switchTag = "wallet_reminder_expiry_switch"
    )
}

@Composable
private fun WalletReminderSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    rowTag: String,
    switchTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(rowTag),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
internal fun WalletStartupReminderToggleRow() {
    WalletReminderToggleGroup()
}

/**
 * 收起式语言切换行：点击弹出底部抽屉，支持跟随系统 / 简体中文 / English。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletLanguagePicker() {
    val context = LocalContext.current
    val current by AppLanguageManager.currentLanguage.collectAsState()
    var showSheet by remember { mutableStateOf(false) }

    val currentLabelRes = when (current) {
        AppLanguage.SYSTEM -> R.string.wallet_language_system
        AppLanguage.ZH -> R.string.wallet_language_zh
        AppLanguage.EN -> R.string.wallet_language_en
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { showSheet = true }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("wallet_language_picker"),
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
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.wallet_language_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(currentLabelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("wallet_language_sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.wallet_language_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showSheet = false }) {
                        Text(stringResource(R.string.wallet_done))
                    }
                }
                listOf(
                    AppLanguage.SYSTEM to R.string.wallet_language_system,
                    AppLanguage.ZH to R.string.wallet_language_zh,
                    AppLanguage.EN to R.string.wallet_language_en
                ).forEach { (option, titleRes) ->
                    val checked = current == option
                    Surface(
                        onClick = {
                            showSheet = false
                            AppLanguageManager.setLanguage(context, option)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { selected = checked }
                            .testTag("wallet_language_${option.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (checked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            if (checked) 1.5.dp else 1.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (checked) {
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
