package com.healthstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.healthstats.app.ui.theme.spatialSpring

/*
 * Apple Health style building blocks, painted with the Material You theme:
 * neutral tonal cards, a small icon + colored label on top, the time of the data on the right,
 * big numbers, tiny charts. The accent colors come from ChartColors, so they follow the
 * "Charts use the app colors" option and the wallpaper colors.
 */

/** Text or icon color that stays readable on top of [accent]. */
fun onAccent(accent: Color): Color = if (accent.luminance() > 0.5f) Color.Black else Color.White

/**
 * One card of the summary: icon + colored label, time on the right (and a chevron when it opens something),
 * then free content.
 */
@Composable
fun SummaryCard(
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    stamp: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val base = modifier.fillMaxWidth()
    Card(
        if (onClick != null) base.springClick(shape, onClick) else base,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = shape,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = accent)
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stamp != null) {
                    Text(stamp, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onClick != null) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            content()
        }
    }
}

/** A big number with its small unit next to it ("63 bpm"). */
@Composable
fun BigValue(value: String, unit: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold))
        if (unit != null) {
            Text(
                unit,
                Modifier.padding(bottom = 5.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Small label over a value, like the "Move / Exercise / Stand" columns of Apple's Activity card. */
@Composable
fun StatColumn(label: String, value: String, modifier: Modifier = Modifier, labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A ring that fills up to [progress] (0..1), with free content in the middle. */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 72.dp,
    stroke: Dp = 9.dp,
    content: @Composable () -> Unit = {},
) {
    val target = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val animated = remember { Animatable(0f) }
    LaunchedEffect(target) { animated.animateTo(target, spatialSpring()) }
    val track = color.copy(alpha = 0.18f)
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter)) {
            val sw = stroke.toPx()
            val inset = sw / 2f
            val arc = Size(this.size.width - sw, this.size.height - sw)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(sw, cap = StrokeCap.Round))
            if (animated.value > 0.001f) {
                drawArc(color, -90f, 360f * animated.value, false, Offset(inset, inset), arc, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** A few bars, the last one in full color. Empty or invalid data draws nothing. */
@Composable
fun MiniBars(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val max = values.filter { it.isFinite() }.maxOrNull() ?: 0f
        if (max <= 0f) return@Canvas
        val n = values.size
        val gap = 5.dp.toPx()
        val barW = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val minH = minOf(4.dp.toPx(), size.height)
        val radius = minOf(barW / 2f, 5.dp.toPx())
        values.forEachIndexed { i, v ->
            val value = if (v.isFinite()) v.coerceAtLeast(0f) else 0f
            val h = (value / max * size.height).coerceIn(minH, size.height)
            drawRoundRect(
                color = color.copy(alpha = if (i == n - 1) 1f else 0.4f),
                topLeft = Offset(i * (barW + gap), size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}

/** A tiny trend line with a dot on the last value. Needs at least 2 valid values. */
@Composable
fun MiniLine(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val ys = values.filter { it.isFinite() }
        if (ys.size < 2) return@Canvas
        val lo = ys.min()
        val hi = ys.max()
        val span = if (hi - lo > 1e-6f) hi - lo else 1f
        val pad = 6.dp.toPx()
        val w = size.width - pad
        val path = Path()
        var lastX = 0f
        var lastY = 0f
        ys.forEachIndexed { i, v ->
            val x = i.toFloat() / (ys.size - 1) * w
            val y = pad + (1f - (v - lo) / span) * (size.height - 2 * pad)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
            lastY = y
        }
        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 4.5.dp.toPx(), center = Offset(lastX, lastY))
    }
}

/** A "highlight": a colored category label and one sentence about what changed. */
@Composable
fun HighlightCard(
    label: String,
    icon: ImageVector,
    accent: Color,
    text: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = accent)
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}
