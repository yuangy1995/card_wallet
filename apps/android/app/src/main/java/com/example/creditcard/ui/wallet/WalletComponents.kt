package com.example.creditcard.ui.wallet

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.creditcard.R
import com.example.creditcard.data.SharedCard

/** 单按钮视图切换（卡面堆叠 <-> 简洁列表），更节省移动端横向空间。 */
@Composable
internal fun WalletViewModeButton(
    isList: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onToggle(!isList) },
        modifier = modifier
            .size(34.dp)
            .semantics { selected = isList }
            .testTag(if (isList) "wallet_mode_cards" else "wallet_mode_list"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isList) Icons.Rounded.CreditCard else Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = stringResource(if (isList) R.string.wallet_mode_cards else R.string.wallet_mode_list),
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun WalletFavoritesChip(
    selected: Boolean,
    count: Int,
    onSelectedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { onSelectedChange(!selected) },
        modifier = Modifier
            .height(34.dp)
            .semantics { this.selected = selected }
            .testTag("wallet_favorites_filter"),
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(R.string.wallet_favorites_count, count),
                modifier = Modifier.size(15.dp),
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun WalletFavoriteButton(
    favorite: Boolean,
    cardName: String,
    onClick: () -> Unit,
    onCard: Boolean = false
) {
    IconToggleButton(
        checked = favorite,
        onCheckedChange = { onClick() },
        modifier = Modifier.size(40.dp),
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = if (onCard) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContentColor = if (onCard) Color(0xFFFDE047) else Color(0xFFEAB308)
        )
    ) {
        Icon(
            imageVector = if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = stringResource(
                if (favorite) R.string.wallet_remove_favorite else R.string.wallet_add_favorite,
                cardName
            ),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
internal fun WalletBankLogo(
    logo: WalletIssuerLogo?,
    name: String,
    onCard: Boolean,
    width: Dp = 36.dp,
    height: Dp = 30.dp
) {
    val lightMark = onCard || MaterialTheme.colorScheme.surface.luminance() < 0.3f
    Box(Modifier.width(width).height(height), contentAlignment = Alignment.Center) {
        if (logo != null) {
            Image(
                painter = painterResource(if (lightMark) logo.cardDrawable else logo.drawable),
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.CreditCard,
                contentDescription = stringResource(R.string.wallet_bank_fallback),
                modifier = Modifier.size(minOf(width, height) * 0.8f).testTag("wallet_bank_fallback"),
                tint = if (onCard) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun WalletNetworkLogo(
    network: WalletNetwork,
    onCard: Boolean = false,
    width: Dp = 44.dp,
    height: Dp = 24.dp
) {
    val lightMark = onCard || MaterialTheme.colorScheme.surface.luminance() < 0.3f
    val asset = WalletBrandAssets.network(network)
    Box(Modifier.width(width).height(height), contentAlignment = Alignment.Center) {
        if (asset != null) {
            Image(
                painter = painterResource(asset),
                contentDescription = network.label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                colorFilter = if (lightMark && network in listOf(WalletNetwork.VISA, WalletNetwork.AMEX)) {
                    ColorFilter.tint(Color.White)
                } else {
                    null
                }
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.CreditCard,
                contentDescription = stringResource(R.string.wallet_network_unknown),
                modifier = Modifier.size(20.dp),
                tint = if (onCard) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 精致金属拉丝 EMV 6 触点芯片 + 非接闪付波纹微标。
 * 自动根据卡面气质区分香槟金与冷铂金两种金属光泽。
 */
@Composable
internal fun WalletMetalEmvChip(
    platinum: Boolean = false,
    showContactless: Boolean = true,
    modifier: Modifier = Modifier
) {
    val stops = remember(platinum) {
        if (platinum) {
            listOf(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFFE2E8F0), Color(0xFF94A3B8))
        } else {
            listOf(Color(0xFFF3E3B3), Color(0xFFD5B567), Color(0xFFEFE0B0), Color(0xFFB38E40))
        }
    }
    val lineColor = if (platinum) Color(0x7A334155) else Color(0x7A5C4212)
    val rimColor = if (platinum) Color(0x8CFFFFFF) else Color(0x8CFFF4D2)

    Row(
        modifier = modifier.testTag("wallet_card_chip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(36.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Brush.linearGradient(stops))
                .border(0.8.dp, rimColor, RoundedCornerShape(5.dp))
        ) {
            val w = size.width
            val h = size.height
            val sw = 0.9.dp.toPx()

            // 左右电极竖线
            drawLine(lineColor, Offset(w * 0.34f, 0f), Offset(w * 0.34f, h * 0.36f), sw)
            drawLine(lineColor, Offset(w * 0.34f, h * 0.64f), Offset(w * 0.34f, h), sw)
            drawLine(lineColor, Offset(w * 0.66f, 0f), Offset(w * 0.66f, h * 0.36f), sw)
            drawLine(lineColor, Offset(w * 0.66f, h * 0.64f), Offset(w * 0.66f, h), sw)

            // 两侧水平分叉线
            drawLine(lineColor, Offset(0f, h * 0.36f), Offset(w * 0.40f, h * 0.36f), sw)
            drawLine(lineColor, Offset(0f, h * 0.64f), Offset(w * 0.40f, h * 0.64f), sw)
            drawLine(lineColor, Offset(w * 0.60f, h * 0.36f), Offset(w, h * 0.36f), sw)
            drawLine(lineColor, Offset(w * 0.60f, h * 0.64f), Offset(w, h * 0.64f), sw)

            // 中心微处理器接触核心
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(w * 0.40f, h * 0.28f),
                size = Size(w * 0.20f, h * 0.44f),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
            )
            drawRoundRect(
                color = lineColor,
                topLeft = Offset(w * 0.40f, h * 0.28f),
                size = Size(w * 0.20f, h * 0.44f),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                style = Stroke(width = sw)
            )
            drawLine(lineColor, Offset(w * 0.50f, 0f), Offset(w * 0.50f, h * 0.28f), sw * 0.9f)
            drawLine(lineColor, Offset(w * 0.50f, h * 0.72f), Offset(w * 0.50f, h), sw * 0.9f)
        }

        if (showContactless) {
            Canvas(modifier = Modifier.size(16.dp)) {
                val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                val waveColor = Color.White.copy(alpha = 0.66f)
                val centerY = size.height / 2f
                listOf(0.26f, 0.46f, 0.68f).forEach { ratio ->
                    val r = size.width * ratio
                    drawArc(
                        color = waveColor,
                        startAngle = -38f,
                        sweepAngle = 76f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.14f - r, centerY - r),
                        size = Size(r * 2f, r * 2f),
                        style = stroke
                    )
                }
            }
        }
    }
}

/** 丝滑环形倒计时指示器，内嵌于按钮图标位，零布局跳动。 */
@Composable
internal fun WalletCountdownRing(
    progress: Float,
    remainingSeconds: Int,
    color: Color,
    size: Dp = 20.dp
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            val inset = 1.5.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(
                color = color.copy(alpha = 0.24f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
        }
        Text(
            text = remainingSeconds.coerceAtLeast(1).toString(),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

/** 每秒平滑推进的倒计时环：仅在秒数变化时插值，既避免 20Hz 整页重组，也不会阻塞测试时钟。 */
@Composable
internal fun WalletAnimatedCountdownRing(
    remainingSeconds: Int,
    totalSeconds: Int = 5,
    color: Color,
    size: Dp = 20.dp
) {
    val targetFraction = (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val animatedProgress = animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 300, easing = LinearEasing),
        label = "countdown_arc"
    )
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            val inset = 1.5.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(
                color = color.copy(alpha = 0.24f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress.value.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
        }
        Text(
            text = remainingSeconds.coerceAtLeast(1).toString(),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

/** The lower extension is decoration only. It fills the next card's two top corners. */
private fun Modifier.walletStackOverlap(enabled: Boolean): Modifier = if (!enabled) this else layout { measurable, constraints ->
    val item = measurable.measure(constraints)
    layout(item.width, (item.height - 18.dp.roundToPx()).coerceAtLeast(0)) { item.placeRelative(0, 0) }
}

/** 极简高质感实体卡面，支持堆叠折叠、自定义金属芯片与详情页防窥展开。 */
@Composable
internal fun WalletCardFace(
    card: SharedCard,
    favorite: Boolean,
    onFavoriteClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    collapsed: Boolean = false,
    showChip: Boolean = true,
    revealNumber: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val issuer = remember(card.bank, card.country) { WalletLogoCatalog.match(card.bank, card.country) }
    val bank = remember(card.bank) { WalletBank.fromName(card.bank) }
    val network = remember(card.cardNumber, card.level) { WalletNetwork.fromCard(card.cardNumber, card.level) }
    val bankName = card.bank.ifBlank { stringResource(R.string.bank_unset) }
    val cardName = card.alias.ifBlank { bankName }
    val category = stringResource(if (card.cardCategory == "debit") R.string.debit_cards else R.string.credit_cards)
    val accent = Color(issuer?.accent ?: bank.accent)
    val platinumChip = remember(accent) { accent.luminance() > 0.14f && accent.red - accent.blue < 0.18f }
    val brush = remember(accent) {
        Brush.linearGradient(
            listOf(
                lerp(accent, Color.Black, 0.08f),
                accent,
                lerp(accent, Color.White, 0.10f)
            )
        )
    }
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (collapsed) 0.dp else 20.dp,
        bottomEnd = if (collapsed) 0.dp else 20.dp
    )
    val digits = remember(card.cardNumber) { card.cardNumber.filter { it in '0'..'9' } }
    val displayNumber = if (revealNumber && digits.isNotEmpty()) {
        digits.chunked(4).joinToString(" ")
    } else {
        "••••  ••••  ${walletLastFour(card.cardNumber)}"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .walletStackOverlap(collapsed)
            .testTag("wallet_card_${card.id}")
            .semantics { if (selectionMode) this.selected = selected },
        shape = shape,
        color = Color.Transparent,
        contentColor = Color.White,
        shadowElevation = if (collapsed) 2.dp else 6.dp,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.6.dp, Color.White.copy(alpha = 0.16f))
        }
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().background(brush)) {
            // 柔和右上角微光层
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.14f),
                        radius = size.width * 0.58f
                    ),
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.86f, size.height * 0.14f)
                )
            }
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val faceHeight = maxOf(maxWidth / 1.586f, (176f * fontScale).dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (collapsed) Modifier else Modifier.height(faceHeight))
                    .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = if (collapsed) 26.dp else 16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WalletBankLogo(issuer, bankName, onCard = true)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = bankName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = card.alias.ifBlank { category },
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (collapsed) {
                                Text(
                                    text = " · ${walletLastFour(card.cardNumber)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    WalletNetworkLogo(network, onCard = true)
                    if (selectionMode) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = stringResource(if (selected) R.string.selected else R.string.not_selected),
                            modifier = Modifier.padding(10.dp).size(22.dp)
                        )
                    } else {
                        WalletFavoriteButton(favorite, cardName, onFavoriteClick, onCard = true)
                    }
                }
                if (!collapsed) {
                    Spacer(Modifier.weight(1f))
                    if (showChip) {
                        WalletMetalEmvChip(
                            platinum = platinumChip,
                            modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                        )
                    }
                    Text(
                        text = displayNumber,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = if (revealNumber) 0.5.sp else 1.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 2.dp, end = 6.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth().padding(start = 2.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = stringResource(R.string.wallet_card_expiry_prefix, card.valid.ifBlank { "--/--" }),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WalletListRow(
    card: SharedCard,
    favorite: Boolean,
    onFavoriteClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    first: Boolean = true,
    last: Boolean = true,
    onClick: () -> Unit
) {
    val issuer = remember(card.bank, card.country) { WalletLogoCatalog.match(card.bank, card.country) }
    val network = remember(card.cardNumber, card.level) { WalletNetwork.fromCard(card.cardNumber, card.level) }
    val bankName = card.bank.ifBlank { stringResource(R.string.bank_unset) }
    val cardName = card.alias.ifBlank { bankName }
    val shape = RoundedCornerShape(
        topStart = if (first) 20.dp else 0.dp,
        topEnd = if (first) 20.dp else 0.dp,
        bottomStart = if (last) 20.dp else 0.dp,
        bottomEnd = if (last) 20.dp else 0.dp
    )
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_list_${card.id}")
            .semantics { if (selectionMode) this.selected = selected },
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = shape,
        border = if (first && last) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        } else {
            null
        }
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    WalletBankLogo(issuer, bankName, onCard = false, width = 32.dp, height = 26.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = cardName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = bankName,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = " · ${walletLastFour(card.cardNumber)}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                WalletNetworkLogo(network, onCard = false, width = 40.dp, height = 22.dp)
                if (selectionMode) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = stringResource(if (selected) R.string.selected else R.string.not_selected),
                        modifier = Modifier.padding(10.dp).size(22.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                } else {
                    WalletFavoriteButton(favorite, cardName, onFavoriteClick)
                }
            }
            if (!last) {
                HorizontalDivider(
                    Modifier.padding(start = 68.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}
