package com.healthstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.healthstats.app.ui.theme.spatialSpring
import java.util.Locale
import kotlin.math.abs

/** True: charts use the colors of the app theme (only the shades differ). False: each chart has its own colors. */
val LocalChartThemed = compositionLocalOf { false }

/** True: curves are smoothed (no sharp spikes). */
val LocalChartSmooth = compositionLocalOf { true }

/** Colors of the charts. With "theme colors" on, everything comes from the app accent, with different shades. */
object ChartColors {
    @Composable
    fun heart(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else Color(0xFFFF3B30)

    @Composable
    fun accent(default: Color): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else default

    /** Heart rate zones Z1..Z5. */
    @Composable
    fun zones(): List<Color> {
        val p = MaterialTheme.colorScheme.primary
        return if (LocalChartThemed.current) listOf(0.3f, 0.45f, 0.6f, 0.8f, 1f).map { p.copy(alpha = it) }
        else listOf(Color(0xFF8E8E93), Color(0xFF34C759), Color(0xFFFFCC00), Color(0xFFFF9500), Color(0xFFFF3B30))
    }

    /** Sleep: deep, REM, light, awake. */
    @Composable
    fun sleep(): List<Color> {
        val p = MaterialTheme.colorScheme.primary
        return if (LocalChartThemed.current) listOf(p, p.copy(alpha = 0.72f), p.copy(alpha = 0.45f), p.copy(alpha = 0.22f))
        else listOf(Color(0xFF5E5CE6), Color(0xFFBF5AF2), Color(0xFF64D2FF), Color(0xFFFF9F0A))
    }
}

/** Removes single-sample spikes (median of 3), then softens the curve (moving average). */
fun smoothValues(ys: List<Float>, window: Int = 5): List<Float> {
    if (ys.size < 3) return ys
    val med = ys.indices.map { i ->
        val a = ys[maxOf(0, i - 1)]
        val b = ys[i]
        val c = ys[minOf(ys.lastIndex, i + 1)]
        maxOf(minOf(a, b), minOf(maxOf(a, b), c))
    }
    val r = window / 2
    return med.indices.map { i ->
        var sum = 0f
        var n = 0
        for (k in maxOf(0, i - r)..minOf(med.lastIndex, i + r)) { sum += med[k]; n++ }
        sum / n
    }
}

private fun clean(v: Float): Float = if (v.isFinite()) v else 0f

private fun defaultNumber(v: Float): String =
    if (v >= 100f || v % 1f == 0f) v.toInt().toString() else String.format(Locale.getDefault(), "%.1f", v)

/** Bars. Tap or drag to select: the bar's label and value show in a bubble, with a grid and value axis. */
@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    color: Color,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    yLabel: (Float) -> String = ::defaultNumber,
) {
    val vals = remember(values) { values.map { clean(it).coerceAtLeast(0f) } }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(vals) {
        progress.snapTo(0f)
        progress.animateTo(1f, spatialSpring())
    }
    val content = LocalContentColor.current
    val track = content.copy(alpha = 0.10f)
    val grid = content.copy(alpha = 0.18f)
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = content.copy(alpha = 0.7f))
    val bubbleStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.inverseOnSurface)
    val bubbleBg = MaterialTheme.colorScheme.inverseSurface
    val measurer = rememberTextMeasurer()
    val select by rememberUpdatedState(onSelect)
    val haptics = rememberHaptics()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(vals.size) {
                    detectTapGestures { off ->
                        if (vals.isNotEmpty() && size.width > 0) {
                            select((off.x / size.width * vals.size).toInt().coerceIn(0, vals.size - 1))
                        }
                    }
                }
                .pointerInput(vals.size) {
                    var last = -1
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (vals.isNotEmpty() && size.width > 0) {
                            val i = (change.position.x / size.width * vals.size).toInt().coerceIn(0, vals.size - 1)
                            if (i != last) { last = i; haptics.tick() }
                            select(i)
                        }
                    }
                }
        ) {
            if (vals.isEmpty()) return@Canvas
            try {
                val topPad = 34.dp.toPx() // room for the bubble
                val plotH = (size.height - topPad).coerceAtLeast(1f)
                val max = vals.max().coerceAtLeast(0.0001f)
                val slot = size.width / vals.size
                val gap = (slot * 0.18f).coerceAtMost(8.dp.toPx())
                val barW = (slot - gap).coerceAtLeast(1f)
                val sel = selected?.takeIf { it in vals.indices }
                if (sel != null) {
                    for (g in 0..2) {
                        val y = topPad + plotH * (1f - g / 2f)
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        val t = measurer.measure(yLabel(max * g / 2f), axisStyle)
                        drawText(t, topLeft = Offset(2.dp.toPx(), (y - t.size.height - 1.dp.toPx()).coerceAtLeast(0f)))
                    }
                }
                vals.forEachIndexed { i, v ->
                    val x = i * slot + gap / 2
                    drawRoundRect(track, Offset(x, topPad), Size(barW, plotH), CornerRadius(barW / 2.5f))
                    val h = (v / max) * plotH * progress.value
                    if (h > 0.5f) {
                        val c = if (sel == null || sel == i) color else color.copy(alpha = 0.35f)
                        drawRoundRect(c, Offset(x, topPad + plotH - h), Size(barW, h), CornerRadius(barW / 2.5f))
                    }
                }
                if (sel != null) {
                    val text = (labels.getOrNull(sel)?.let { "$it · " } ?: "") + yLabel(vals[sel])
                    val t = measurer.measure(text, bubbleStyle)
                    val bw = t.size.width + 20.dp.toPx()
                    val bh = t.size.height + 10.dp.toPx()
                    val cx = sel * slot + slot / 2
                    val bx = (cx - bw / 2).coerceIn(0f, (size.width - bw).coerceAtLeast(0f))
                    drawRoundRect(bubbleBg, Offset(bx, 2.dp.toPx()), Size(bw, bh), CornerRadius(bh / 2))
                    drawText(t, topLeft = Offset(bx + 10.dp.toPx(), 2.dp.toPx() + 5.dp.toPx()))
                }
            } catch (e: Exception) {
                // never crash because of a drawing detail
            }
        }
        if (labels.size >= 2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(labels.first(), style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f))
                if (labels.size >= 5) Text(labels[labels.size / 2], style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f))
                Text(labels.last(), style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.7f))
            }
        }
    }
}

/**
 * Smooth line chart. [xs] are positions 0..1 (increasing), [ys] the values.
 * Touch or drag: a cursor, a value bubble, a grid and the value axis appear. Double tap clears the cursor.
 * [xLabel] turns a position (0..1) into text (a time, a date...).
 */
@Composable
fun LineChart(
    xs: List<Float>,
    ys: List<Float>,
    color: Color,
    cursor: Float?,
    onCursor: (Float?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    smooth: Boolean = LocalChartSmooth.current,
    yLabel: (Float) -> String = ::defaultNumber,
    xLabel: (Float) -> String = { "" },
) {
    val update by rememberUpdatedState(onCursor)
    val x = remember(xs) { xs.map { clean(it).coerceIn(0f, 1f) } }
    val y = remember(ys, smooth) { (if (smooth) smoothValues(ys.map { clean(it) }) else ys.map { clean(it) }) }
    val content = LocalContentColor.current
    val grid = content.copy(alpha = 0.18f)
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = content.copy(alpha = 0.7f))
    val bubbleStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.inverseOnSurface)
    val bubbleBg = MaterialTheme.colorScheme.inverseSurface
    val measurer = rememberTextMeasurer()
    val haptics = rememberHaptics()
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { off -> if (size.width > 0) update((off.x / size.width).coerceIn(0f, 1f)) },
                    onDoubleTap = { update(null) },
                )
            }
            .pointerInput(Unit) {
                var lastTick = -1f
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        val f = (change.position.x / size.width).coerceIn(0f, 1f)
                        if (abs(f - lastTick) > 0.04f) { lastTick = f; haptics.tick() }
                        update(f)
                    }
                }
            }
    ) {
        if (x.size < 2 || x.size != y.size) return@Canvas
        try {
            val topPad = 34.dp.toPx()
            val bottomPad = 18.dp.toPx()
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val minY = y.min()
            val maxY = y.max()
            val range = (maxY - minY).coerceAtLeast(1f)
            val pad = range * 0.08f
            fun px(v: Float) = v * size.width
            fun py(v: Float) = topPad + plotH - ((v - (minY - pad)) / (range + 2 * pad)) * plotH

            // Grid and value axis, only while touching
            if (cursor != null) {
                for (g in 0..2) {
                    val v = minY + (maxY - minY) * g / 2f
                    val yy = py(v)
                    drawLine(grid, Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1.dp.toPx())
                    val t = measurer.measure(yLabel(v), axisStyle)
                    drawText(t, topLeft = Offset(2.dp.toPx(), (yy - t.size.height - 1.dp.toPx()).coerceAtLeast(0f)))
                }
                val l = measurer.measure(xLabel(0f), axisStyle)
                val r = measurer.measure(xLabel(1f), axisStyle)
                drawText(l, topLeft = Offset(0f, size.height - l.size.height))
                drawText(r, topLeft = Offset(size.width - r.size.width, size.height - r.size.height))
            }

            // Smooth curve: horizontal tangents at every point, so it never overshoots
            val line = Path()
            line.moveTo(px(x[0]), py(y[0]))
            for (i in 1 until x.size) {
                val cx = (px(x[i - 1]) + px(x[i])) / 2f
                line.cubicTo(cx, py(y[i - 1]), cx, py(y[i]), px(x[i]), py(y[i]))
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(px(x.last()), topPad + plotH)
                lineTo(px(x.first()), topPad + plotH)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent), startY = topPad, endY = topPad + plotH))
            drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            if (cursor != null) {
                val cx = px(cursor)
                drawLine(color.copy(alpha = 0.6f), Offset(cx, topPad), Offset(cx, topPad + plotH), strokeWidth = 2.dp.toPx())
                val idx = x.indices.minByOrNull { abs(x[it] - cursor) } ?: 0
                drawCircle(Color.White, 7.dp.toPx(), Offset(px(x[idx]), py(y[idx])))
                drawCircle(color, 5.dp.toPx(), Offset(px(x[idx]), py(y[idx])))
                val text = yLabel(y[idx]) + xLabel(cursor).let { if (it.isEmpty()) "" else " · $it" }
                val t = measurer.measure(text, bubbleStyle)
                val bw = t.size.width + 20.dp.toPx()
                val bh = t.size.height + 10.dp.toPx()
                val bx = (cx - bw / 2).coerceIn(0f, (size.width - bw).coerceAtLeast(0f))
                drawRoundRect(bubbleBg, Offset(bx, 2.dp.toPx()), Size(bw, bh), CornerRadius(bh / 2))
                drawText(t, topLeft = Offset(bx + 10.dp.toPx(), 2.dp.toPx() + 5.dp.toPx()))
            }
        } catch (e: Exception) {
            // never crash because of a drawing detail
        }
    }
}

/** Value of a line chart at the cursor (nearest sample), or null. */
fun valueAt(xs: List<Float>, ys: List<Float>, cursor: Float?): Float? {
    if (cursor == null || xs.isEmpty() || xs.size != ys.size) return null
    val idx = xs.indices.minByOrNull { abs(xs[it] - cursor) } ?: return null
    return ys[idx].takeIf { it.isFinite() }
}
