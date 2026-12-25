package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.LocalAppLang
import com.example.ui.util.tr
import kotlin.math.ceil

data class ChartSeriesPoint(
    val label: String,
    val value: Double
)

/**
 * Displays the original official ALLOU FOOD logo untouched.
 */
@Composable
fun AllouBrandLogo(
    height: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.logo_allou_food_final),
        contentDescription = "ALLOU FOOD",
        contentScale = ContentScale.Fit,
        modifier = modifier.height(height)
    )
}

@Composable
fun AllouCleanTopBar(
    title: String,
    subtitle: String? = null,
    showBack: Boolean = false,
    showLogo: Boolean = false,
    alertCount: Int = 0,
    onBackClick: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onNotificationClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    Surface(
        color = SurfaceWhite,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (showBack) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("header_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = tr("رجوع", "Retour"),
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (showLogo) {
                        AllouBrandLogo(height = 30.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Column(modifier = Modifier.padding(start = if (!showBack && !showLogo) 4.dp else 0.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (trailingAction != null) {
                        trailingAction()
                    }

                    // Clean minimal AR/FR toggle chip
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceMuted)
                            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleLanguage)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("topbar_language_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (lang == AppLang.AR) "FR" else "AR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = palette.primary
                        )
                    }

                    IconButton(
                        onClick = onNotificationClick,
                        modifier = Modifier.testTag("topbar_notifications_button")
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = tr("التنبيهات", "Notifications"),
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            if (alertCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .offset(x = 1.dp, y = (-1).dp)
                                        .clip(CircleShape)
                                        .background(AlertRed)
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)
        }
    }
}

@Composable
fun ErpCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = SurfaceWhite,
    borderColor: Color = BorderHairline,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(onClick = onClick)
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun ErpKpiMetricCard(
    label: String,
    value: String,
    subtext: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = LocalBrandPalette.current.primary,
    highlighted: Boolean = false,
    isLtrValue: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    ErpCard(
        modifier = modifier,
        backgroundColor = if (highlighted) palette.soft else SurfaceWhite,
        borderColor = if (highlighted) palette.border else BorderHairline,
        onClick = onClick,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) palette.primary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlighted) palette.primary else TextMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (isLtrValue) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 19.sp
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 19.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!subtext.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) palette.primary.copy(alpha = 0.8f) else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ErpStatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ErpSectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.5.sp
            ),
            color = TextPrimary
        )
        if (actionText != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primary
                )
            }
        }
    }
}

@Composable
fun ErpEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun CleanSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "seg_tab"
) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceMuted,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) SurfaceWhite else Color.Transparent)
                        .then(
                            if (selected) Modifier.border(1.dp, BorderHairline, RoundedCornerShape(9.dp))
                            else Modifier
                        )
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 6.dp)
                        .testTag("${testTagPrefix}_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                        ),
                        color = if (selected) palette.primary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentedTabBar(
    firstLabel: String,
    secondLabel: String,
    isFirstSelected: Boolean,
    onSelectFirst: () -> Unit,
    onSelectSecond: () -> Unit,
    firstTag: String = "segment_first",
    secondTag: String = "segment_second"
) {
    CleanSegmentedTabs(
        tabs = listOf(firstLabel, secondLabel),
        selectedIndex = if (isFirstSelected) 0 else 1,
        onSelect = { if (it == 0) onSelectFirst() else onSelectSecond() },
        testTagPrefix = "${firstTag}_grp"
    )
}

@Composable
fun ErpLineChart(
    points: List<ChartSeriesPoint>,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val maxRaw = points.maxOfOrNull { it.value } ?: 0.0
    val ceiling = if (maxRaw <= 0.0) 100.0 else ceil(maxRaw * 1.15 / 100.0) * 100.0

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier
                        .width(42.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    val steps = listOf(ceiling, ceiling * 0.5, 0.0)
                    steps.forEach { v ->
                        val label = when {
                            v >= 1000 -> "${(v / 1000).toInt()}k"
                            else -> v.toInt().toString()
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val y = h * frac
                        drawLine(
                            color = BorderHairline,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.5f
                        )
                    }

                    if (points.size >= 2) {
                        val stepX = w / (points.size - 1)
                        val coords = points.mapIndexed { idx, p ->
                            val ratio = (p.value / ceiling).coerceIn(0.0, 1.0).toFloat()
                            Offset(x = idx * stepX, y = h - (ratio * h))
                        }

                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                val prev = coords[i - 1]
                                val curr = coords[i]
                                val cx = (prev.x + curr.x) / 2f
                                cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, h)
                            lineTo(coords.first().x, h)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    palette.primary.copy(alpha = 0.16f),
                                    palette.primary.copy(alpha = 0.01f)
                                )
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = palette.primary,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                        )

                        coords.forEachIndexed { idx, pt ->
                            val isLast = idx == coords.lastIndex
                            if (isLast || points.size <= 8) {
                                drawCircle(color = SurfaceWhite, radius = if (isLast) 9f else 6f, center = pt)
                                drawCircle(color = palette.primary, radius = if (isLast) 5.5f else 3.5f, center = pt)
                            }
                        }
                    } else if (points.size == 1) {
                        val ratio = (points[0].value / ceiling).coerceIn(0.0, 1.0).toFloat()
                        val pt = Offset(w / 2f, h - (ratio * h))
                        drawCircle(color = palette.primary, radius = 7f, center = pt)
                    }
                }
            }

            if (points.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val stride = if (points.size > 7) 2 else 1
                    points.forEachIndexed { idx, pt ->
                        if (idx % stride == 0 || idx == points.lastIndex) {
                            Text(
                                text = pt.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ErpBarChart(
    points: List<ChartSeriesPoint>,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val maxVal = (points.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                val w = size.width
                val h = size.height
                drawLine(color = BorderHairline, start = Offset(0f, h), end = Offset(w, h), strokeWidth = 1.5f)
                val count = points.size.coerceAtLeast(1)
                val slotW = w / count
                val barW = (slotW * 0.48f).coerceAtMost(42f)
                points.forEachIndexed { idx, pt ->
                    val ratio = if (pt.value <= 0.0) 0.03f else (pt.value / maxVal).coerceIn(0.06, 1.0).toFloat()
                    val barH = ratio * (h - 8f)
                    val cx = slotW * idx + slotW / 2f
                    drawRoundRect(
                        color = if (pt.value <= 0.0) SurfaceHover else palette.primary,
                        topLeft = Offset(cx - barW / 2f, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
            if (points.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    points.forEach { pt ->
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
