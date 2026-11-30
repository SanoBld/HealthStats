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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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

/**
 * Colors of the charts. Every chart, everywhere in the app, takes its colors from here.
 * "Theme colors" on: the colors come from the app accent (only the shades differ).
 * "Theme colors" off: each kind of data keeps its own base color.
 */
object ChartColors {
    @Composable
    fun heart(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else Color(0xFFFF3B30)

    @Composable
    fun accent(default: Color): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else default

    @Composable
    fun steps(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else Color(0xFFFF9500)

    @Composable
    fun kcal(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.tertiary else Color(0xFFFF2D55)

    @Composable
    fun distance(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.secondary else Color(0xFF34C759)

    @Composable
    fun workouts(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.primary else Color(0xFF5E5CE6)

    @Composable
    fun weight(): Color = if (LocalChartThemed.current) MaterialTheme.colorScheme.tertiary else Color(0xFF64D2FF)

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

/** Width kept on the right of every chart for the value axis (like Apple Health). */
private val AxisWidth = 52.dp

private fun niceStep(raw: Float): Float {
    if (!raw.isFinite() || raw <= 0f) return 1f
    val exp = Math.floor(Math.log10(raw.toDouble())).toInt()
    val base = Math.pow(10.0, exp.toDouble()).toFloat()
    val f = raw / base
    val nf = when {
        f <= 1f -> 1f
        f <= 2f -> 2f
        f <= 5f -> 5f
        else -> 10f
    }
    return nf * base
}

/** Round top value for a bar chart that starts at 0. */
private fun niceMax(max: Float): Float {
    if (max <= 0f) return 1f
    val exp = Math.floor(Math.log10(max.toDouble())).toInt()
    val base = Math.pow(10.0, exp.toDouble()).toFloat()
    val f = max / base
    val nf = when {
        f <= 1f -> 1f
        f <= 2f -> 2f
        f <= 2.5f -> 2.5f
        f <= 5f -> 5f
        else -> 10f
    }
    return nf * base
}

private fun clean(v: Float): Float = if (v.isFinite()) v else 0f

private fun defaultNumber(v: Float): String =
    if (v >= 100f || v % 1f == 0f) v.toInt().toString() else String.format(Locale.getDefault(), "%.1f", v)

/**
 * Bars, in the style of Apple Health: the value axis is always on the right with round values and light lines.
 * Tap or drag to select a bar (its label and value show in a bubble).
 * [segments] (optional) stacks each bar in parts, bottom first (for example the sleep stages).
 */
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
    segments: List<List<Float>>? = null,
    segmentColors: List<Color> = emptyList(),
) {
    val vals = remember(values) { values.map { clean(it).coerceAtLeast(0f) } }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(vals) {
        progress.snapTo(0f)
        progress.animateTo(1f, spatialSpring())
    }
    val content = LocalContentColor.current
    val track = content.copy(alpha = 0.08f)
    val grid = content.copy(alpha = 0.16f)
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
                        val plotW = size.width - AxisWidth.toPx()
                        if (vals.isNotEmpty() && plotW > 0) {
                            val i = (off.x / plotW * vals.size).toInt()
                            select(if (i in vals.indices) i else null)
                        }
                    }
                }
                .pointerInput(vals.size) {
                    var last = -1
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val plotW = size.width - AxisWidth.toPx()
                        if (vals.isNotEmpty() && plotW > 0) {
                            val i = (change.position.x / plotW * vals.size).toInt().coerceIn(0, vals.size - 1)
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
                val plotW = (size.width - AxisWidth.toPx()).coerceAtLeast(1f)
                val top = niceMax(vals.max())
                val slot = plotW / vals.size
                val gap = (slot * 0.18f).coerceAtMost(8.dp.toPx())
                val barW = (slot - gap).coerceAtLeast(1f)
                val radius = CornerRadius(barW / 2.5f)
                val sel = selected?.takeIf { it in vals.indices }

                // Light lines with round values on the right: 0, half, top
                for (g in 0..2) {
                    val y = topPad + plotH * (1f - g / 2f)
                    drawLine(grid, Offset(0f, y), Offset(plotW, y), strokeWidth = 1.dp.toPx())
                    val t = measurer.measure(yLabel(top * g / 2f), axisStyle)
                    drawText(t, topLeft = Offset(size.width - t.size.width, (y - t.size.height / 2f).coerceIn(0f, size.height - t.size.height)))
                }

                vals.forEachIndexed { i, v ->
                    val x = i * slot + gap / 2
                    drawRoundRect(track, Offset(x, topPad), Size(barW, plotH), radius)
                    val h = (v / top) * plotH * progress.value
                    if (h > 0.5f) {
                        val dim = if (sel == null || sel == i) 1f else 0.35f
                        val segs = segments?.getOrNull(i)
                        if (segs != null && segs.sum() > 0f && segmentColors.size >= segs.size) {
                            val p = Path().apply { addRoundRect(RoundRect(x, topPad + plotH - h, x + barW, topPad + plotH, radius)) }
                            clipPath(p) {
                                val total = segs.sum()
                                var yy = topPad + plotH
                                segs.forEachIndexed { k, sv ->
                                    if (sv > 0f) {
                                        val sh = h * sv / total
                                        yy -= sh
                                        drawRect(segmentColors[k].copy(alpha = segmentColors[k].alpha * dim), Offset(x, yy), Size(barW, sh))
                                    }
                                }
                            }
                        } else {
                            drawRoundRect(color.copy(alpha = color.alpha * dim), Offset(x, topPad + plotH - h), Size(barW, h), radius)
                        }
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
            Row(Modifier.fillMaxWidth().padding(end = AxisWidth), horizontalArrangement = Arrangement.SpaceBetween) {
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
    val grid = content.copy(alpha = 0.16f)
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
                    onTap = { off ->
                        val plotW = size.width - AxisWidth.toPx()
                        if (plotW > 0) update((off.x / plotW).coerceIn(0f, 1f))
                    },
                    onDoubleTap = { update(null) },
                )
            }
            .pointerInput(Unit) {
                var lastTick = -1f
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val plotW = size.width - AxisWidth.toPx()
                    if (plotW > 0) {
                        val f = (change.position.x / plotW).coerceIn(0f, 1f)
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
            val plotW = (size.width - AxisWidth.toPx()).coerceAtLeast(1f)
            val minY = y.min()
            val maxY = y.max()
            // Round values for the axis (like Apple Health): the curve always fits between the first and last line
            val step = niceStep((maxY - minY).coerceAtLeast(1f) / 3f)
            val lo = Math.floor((minY / step).toDouble()).toFloat() * step
            var hi = Math.ceil((maxY / step).toDouble()).toFloat() * step
            if (hi - lo < step) hi = lo + step
            fun px(v: Float) = v * plotW
            fun py(v: Float) = topPad + plotH - ((v - lo) / (hi - lo)) * plotH

            // Grid + value axis on the right, always visible
            var tick = lo
            var lastLabel = ""
            var guard = 0
            while (tick <= hi + step * 0.001f && guard++ < 8) {
                val yy = py(tick)
                drawLine(grid, Offset(0f, yy), Offset(plotW, yy), strokeWidth = 1.dp.toPx())
                val text = yLabel(tick)
                if (text != lastLabel) {
                    val t = measurer.measure(text, axisStyle)
                    drawText(t, topLeft = Offset(size.width - t.size.width, (yy - t.size.height / 2f).coerceIn(0f, size.height - t.size.height)))
                    lastLabel = text
                }
                tick += step
            }
            val xl = xLabel(0f)
            if (xl.isNotEmpty()) {
                val l = measurer.measure(xl, axisStyle)
                val r = measurer.measure(xLabel(1f), axisStyle)
                drawText(l, topLeft = Offset(0f, size.height - l.size.height))
                drawText(r, topLeft = Offset(plotW - r.size.width, size.height - r.size.height))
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
