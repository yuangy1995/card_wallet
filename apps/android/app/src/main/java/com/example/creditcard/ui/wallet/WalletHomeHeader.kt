package com.example.creditcard.ui.wallet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.creditcard.R
import com.example.creditcard.theme.ForestGreen
import com.example.creditcard.theme.NeonGreen

/**
 * 融合版极简首页顶部：
 * - 无卡时仅展示清爽标题与云同步入口，不堆砌 0 计数搜索与筛选条；
 * - 有卡时采用一体化悬浮圆角搜索胶囊（内置云同步、提醒铃铛红点、整理筛选）+ 防裁切单行筛选条。
 */
@Composable
internal fun WalletHomeHeader(
    total: Int,
    search: String,
    onSearchChange: (String) -> Unit,
    category: String,
    onCategoryChange: (String) -> Unit,
    allCount: Int,
    creditCount: Int,
    debitCount: Int,
    isList: Boolean,
    onListModeChange: (Boolean) -> Unit,
    favoritesOnly: Boolean,
    favoriteCount: Int,
    onFavoritesChange: (Boolean) -> Unit,
    isSyncing: Boolean,
    syncType: String,
    syncReady: Boolean,
    onSync: () -> Unit,
    reminderCount: Int,
    onOpenReminders: () -> Unit,
    onManage: () -> Unit,
    isDark: Boolean
) {
    val syncTint = when {
        syncType == "error" -> MaterialTheme.colorScheme.error
        syncReady && syncType == "success" -> if (isDark) NeonGreen else ForestGreen
        syncReady -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_header")
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (total == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wallet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.wallet_empty_count_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = onSync,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSyncing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (syncType == "error") Icons.Rounded.CloudOff else Icons.Rounded.CloudQueue,
                                contentDescription = stringResource(R.string.settings_sync),
                                modifier = Modifier.size(20.dp),
                                tint = syncTint
                            )
                        }
                    }
                }
            }
            return
        }

        // 一体化圆角搜索胶囊
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = search,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_search"),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { field ->
                        Box(Modifier.padding(vertical = 8.dp)) {
                            if (search.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.wallet_search_with_count, total),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            field()
                        }
                    }
                )
                if (search.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clear_search),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onSync, modifier = Modifier.size(36.dp)) {
                    if (isSyncing) {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = when {
                                !syncReady -> Icons.Rounded.CloudQueue
                                syncType == "error" -> Icons.Rounded.CloudOff
                                syncType == "success" -> Icons.Rounded.CloudDone
                                else -> Icons.Rounded.CloudQueue
                            },
                            contentDescription = stringResource(R.string.settings_sync),
                            modifier = Modifier.size(19.dp),
                            tint = syncTint
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("wallet_reminders"),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = onOpenReminders, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = stringResource(R.string.wallet_reminders_count, reminderCount),
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (reminderCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                                .testTag("wallet_reminders_badge")
                        )
                    }
                }
                Surface(
                    onClick = onManage,
                    modifier = Modifier.size(36.dp).testTag("wallet_manage_button"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.manage_cards),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 单行紧凑筛选条：常规屏下全部/信用/储蓄/☆紧挨靠左，窄屏大字号下分类可横滚且☆与视图切换永不被挤出
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Triple("all", R.string.all_cards, allCount),
                        Triple("credit", R.string.wallet_credit_short, creditCount),
                        Triple("debit", R.string.wallet_debit_short, debitCount)
                    ).forEach { (key, titleRes, count) ->
                        val active = category == key
                        Surface(
                            onClick = { onCategoryChange(key) },
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("wallet_category_$key"),
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${stringResource(titleRes)} $count",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                WalletFavoritesChip(
                    selected = favoritesOnly,
                    count = favoriteCount,
                    onSelectedChange = onFavoritesChange
                )
            }
            WalletViewModeButton(isList = isList, onToggle = onListModeChange)
        }
    }
}

@Composable
internal fun WalletEmptyState(
    hasCards: Boolean,
    favoritesOnly: Boolean,
    onAddClick: () -> Unit,
    onSetupSync: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .testTag("wallet_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 1.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (favoritesOnly) Icons.Rounded.StarBorder else Icons.Rounded.CreditCard,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                when {
                    !hasCards -> R.string.wallet_empty_title
                    favoritesOnly -> R.string.wallet_no_favorites
                    else -> R.string.wallet_no_results
                }
            ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(
                if (!hasCards) R.string.wallet_empty_body
                else if (favoritesOnly) R.string.wallet_favorites_body
                else R.string.wallet_reset_hint
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        if (!hasCards) {
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("wallet_empty_add_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.wallet_empty_add_first), fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onSetupSync) {
                Text(
                    text = stringResource(R.string.wallet_empty_sync_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Button(
                onClick = onReset,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(stringResource(R.string.wallet_show_all))
            }
        }
    }
}
