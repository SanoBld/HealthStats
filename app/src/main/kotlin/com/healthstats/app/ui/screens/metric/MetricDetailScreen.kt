package com.healthstats.app.ui.screens.metric

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.DetailKind
import com.healthstats.app.data.model.SleepNight
import com.healthstats.app.data.model.TimedValue
import com.healthstats.app.ui.components.AppScreen
import com.healthstats.app.ui.components.BarChart
import com.healthstats.app.ui.components.ChartHeader
import com.healthstats.app.ui.components.bucketize
import com.healthstats.app.ui.components.rangeText
import com.healthstats.app.ui.components.ChartColors
import com.healthstats.app.ui.components.EmptyState
import com.healthstats.app.ui.components.ExplainedCard
import com.healthstats.app.ui.components.LineChart
import com.healthstats.app.ui.components.PeriodPicker
import com.healthstats.app.ui.components.TileGrid
import com.healthstats.app.ui.components.rangeOf
import com.healthstats.app.ui.theme.groupedShape
import com.healthstats.app.util.fmtDuration
import com.healthstats.app.util.fmtDistance
import com.healthstats.app.util.fmtKcal
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private fun fmtValue(kind: DetailKind, v: Float): String = when (kind) {
    DetailKind.Steps -> fmtInt(v.toInt())
    DetailKind.Sleep -> fmtDuration((v * 3600).toLong())
    DetailKind.RestingHr -> "${v.roundToInt()} bpm"
    DetailKind.Hrv -> "${v.roundToInt()} ms"
    DetailKind.Weight -> String.format(Locale.getDefault(), "%.1f kg", v)
    DetailKind.Spo2 -> String.format(Locale.getDefault(), "%.0f %%", v)
    DetailKind.Vo2 -> String.format(Locale.getDefault(), "%.1f", v)
}

/** Averages a long list down to [n] values so the chart stays readable. */
private fun <T> shrink(items: List<T>, n: Int, value: (T) -> Float): List<Float> {
    if (items.size <= n) return items.map(value)
    val size = items.size.toDouble() / n
    return (0 until n).map { i ->
        val from = (i * size).toInt()
        val to = ((i + 1) * size).toInt().coerceIn(from + 1, items.size)
        items.subList(from, to).map(value).average().toFloat()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(kind: DetailKind, date: LocalDate, health: HealthState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val m = health.metrics
    val sc = ChartColors.sleep()
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()) }
    fun onDay(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate() == date
    val lTotal = stringResource(R.string.md_total)
    val lBed = stringResource(R.string.md_bed)
    val lWake = stringResource(R.string.md_wake)
    val lAvg = stringResource(R.string.charts_avg)
    val lMin = stringResource(R.string.md_min)
    val lMax = stringResource(R.string.md_max)
    val lReadings = stringResource(R.string.md_readings)
    val lDeep = stringResource(R.string.sleep_deep)
    val lRem = stringResource(R.string.sleep_rem)
    val lLight = stringResource(R.string.sleep_light)
    val lAwake = stringResource(R.string.sleep_awake)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(dayFmt.format(date).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineSmall)
            when (kind) {
                DetailKind.Sleep -> {
                    val night = m.sleep.firstOrNull { onDay(it.endMs) }
                    if (night != null) {
                        val bedMs = night.endMs - (night.totalMin + night.awakeMin) * 60_000L
                        TileGrid(listOf(lTotal to fmtDuration(night.totalMin * 60), lBed to fmtTime(bedMs), lWake to fmtTime(night.endMs)))
                        val stages = listOf(lDeep to night.deepMin, lRem to night.remMin, lLight to night.lightMin, lAwake to night.awakeMin)
                        if (stages.sumOf { it.second } > 0) {
                            Row(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                stages.forEachIndexed { k, (_, min) ->
                                    if (min > 0) Box(Modifier.weight(min.toFloat()).fillMaxHeight().background(sc[k]))
                                }
                            }
                            TileGrid(stages.filter { it.second > 0 }.map { it.first to fmtDuration(it.second * 60) })
                        }
                    }
                }
                DetailKind.Steps -> {
                    val day = health.days.firstOrNull { it.epochDay == date.toEpochDay() }
                    if (day != null) {
                        TileGrid(buildList {
                            add(stringResource(R.string.detail_steps) to fmtInt(day.steps))
                            if (day.distanceM > 0) add(stringResource(R.string.detail_distance) to fmtDistance(day.distanceM))
                            if (day.kcal > 0) add(stringResource(R.string.detail_kcal) to fmtKcal(day.kcal))
                        })
                    }
                }
                else -> {
                    val list = when (kind) {
                        DetailKind.RestingHr -> m.restingHr
                        DetailKind.Hrv -> m.hrv
                        DetailKind.Weight -> m.weight
                        DetailKind.Spo2 -> m.spo2
                        else -> m.vo2
                    }.filter { onDay(it.time) }.map { it.value.toFloat() }
                    if (list.isNotEmpty()) {
                        TileGrid(listOf(
                            lAvg to fmtValue(kind, list.average().toFloat()),
                            lMin to fmtValue(kind, list.min()),
                            lMax to fmtValue(kind, list.max()),
                            lReadings to list.size.toString(),
                        ))
                    }
                }
            }
        }
    }
}

/** One measurement over time: interactive chart, period (with custom dates), numbers and the list of values. */
@Composable
fun MetricDetailScreen(kind: DetailKind, health: HealthState, settings: AppSettings, onBack: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val m = health.metrics
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // One value per day, oldest first
    val points: List<Pair<LocalDate, Float>> = remember(kind, health.days, m) {
        fun daily(list: List<TimedValue>) = list
            .groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
            .map { (d, l) -> d to l.map { it.value }.average().toFloat() }
            .sortedBy { it.first }
        when (kind) {
            DetailKind.Steps -> health.days.map { LocalDate.ofEpochDay(it.epochDay) to it.steps.toFloat() }.filter { it.second > 0 }
            DetailKind.Sleep -> m.sleep.map { Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() to it.totalMin / 60f }
            DetailKind.RestingHr -> daily(m.restingHr)
            DetailKind.Hrv -> daily(m.hrv)
            DetailKind.Weight -> daily(m.weight)
            DetailKind.Spo2 -> daily(m.spo2)
            DetailKind.Vo2 -> daily(m.vo2)
        }
    }
    var period by rememberSaveable { mutableIntStateOf(settings.chartPeriod) }
    var customStart by rememberSaveable { mutableLongStateOf(0L) }
    var customEnd by rememberSaveable { mutableLongStateOf(0L) }
    val custom = if (customStart != 0L) customStart to customEnd else null
    val range = remember(period, customStart, customEnd) { rangeOf(period, custom) }
    val shown = remember(points, range) {
        val from = range.first
        points.filter { (d, _) -> (from == null || !d.isBefore(from)) && !d.isAfter(range.second) }
    }
    var detail by remember(kind) { mutableStateOf<LocalDate?>(null) }
    var selected by remember(range, kind) { mutableStateOf<Int?>(null) }
    var cursor by remember(range, kind) { mutableStateOf<Float?>(null) }
    val dayFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }
    val shortFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }

    val color = ChartColors.accent(
        when (kind) {
            DetailKind.Steps -> Color(0xFFFF9500)
            DetailKind.Sleep -> Color(0xFF5E5CE6)
            DetailKind.RestingHr -> Color(0xFFFF3B30)
            DetailKind.Hrv -> Color(0xFFFF9500)
            DetailKind.Weight -> Color(0xFF64D2FF)
            DetailKind.Spo2 -> Color(0xFF64D2FF)
            DetailKind.Vo2 -> Color(0xFF34C759)
        }
    )
    val explanation = stringResource(
        when (kind) {
            DetailKind.Steps -> R.string.home_steps_expl
            DetailKind.Sleep -> R.string.sleep_expl
            DetailKind.RestingHr -> R.string.heart_expl
            else -> R.string.body_expl
        }
    )
    val sc = ChartColors.sleep()
    val lLatest = stringResource(R.string.md_latest)
    val lAvg = stringResource(R.string.charts_avg)
    val lMin = stringResource(R.string.md_min)
    val lMax = stringResource(R.string.md_max)
    val lDeep = stringResource(R.string.sleep_deep)
    val lRem = stringResource(R.string.sleep_rem)
    val lLight = stringResource(R.string.sleep_light)
    val lAwake = stringResource(R.string.sleep_awake)

    detail?.let { day -> DaySheet(kind, day, health) { detail = null } }

    AppScreen(stringResource(kind.label), onBack = onBack) { inner ->
        LazyColumn(
            Modifier.padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { PeriodPicker(period, { period = it }, custom, { customStart = it.first; customEnd = it.second }) }

            if (shown.isEmpty()) {
                item { EmptyState(Icons.Rounded.BarChart, stringResource(R.string.charts_empty)) }
                return@LazyColumn
            }

            item {
                // The chart always covers the whole period (empty days stay empty), like Apple Health
                val first = range.first ?: shown.first().first
                val last = range.second
                val avgLabel = stringResource(R.string.charts_avg)
                ExplainedCard(title = stringResource(kind.label), explanation = explanation) {
                    if (kind == DetailKind.Steps || kind == DetailKind.Sleep) {
                        val segByDay: Map<LocalDate, List<Float>>? = if (kind == DetailKind.Sleep) {
                            m.sleep.associate {
                                Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() to
                                    listOf(it.deepMin / 60f, it.remMin / 60f, it.lightMin / 60f)
                            }
                        } else null
                        val bs = remember(shown, first, last, kind, m.sleep) { bucketize(points, first, last, segByDay) }
                        val sel = selected?.takeIf { it in bs.values.indices }
                        val nz = bs.values.filter { it > 0f }
                        ChartHeader(
                            if (sel != null) stringResource(kind.label) else avgLabel,
                            fmtValue(kind, if (sel != null) bs.values[sel] else (if (nz.isEmpty()) 0f else nz.average().toFloat())),
                            if (sel != null) rangeText(bs.starts[sel], bs.ends[sel]) else rangeText(first, last),
                        )
                        val sleepColors = if (kind == DetailKind.Sleep) listOf(sc[0], sc[1], sc[2]) else emptyList()
                        BarChart(
                            bs.values, bs.labels, color, selected, { selected = it }, height = 220.dp,
                            yLabel = { fmtValue(kind, it) },
                            segments = bs.segments, segmentColors = sleepColors,
                        )
                    } else {
                        // Position of each point = its date inside the whole period
                        val span = (ChronoUnit.DAYS.between(first, last)).coerceAtLeast(1L).toFloat()
                        val xsAll = shown.map { ChronoUnit.DAYS.between(first, it.first) / span }
                        val ysAll = shown.map { it.second }
                        val (xs, ys) = if (ysAll.size > 200) {
                            val n = 200
                            val gs = ysAll.size.toDouble() / n
                            (0 until n).map { i ->
                                val f = (i * gs).toInt(); val t = ((i + 1) * gs).toInt().coerceIn(f + 1, ysAll.size)
                                xsAll.subList(f, t).average().toFloat() to ysAll.subList(f, t).average().toFloat()
                            }.let { l -> l.map { it.first } to l.map { it.second } }
                        } else xsAll to ysAll
                        val idx = cursor?.let { c -> xs.indices.minByOrNull { Math.abs(xs[it] - c) } }
                        ChartHeader(
                            if (idx != null) stringResource(kind.label) else avgLabel,
                            fmtValue(kind, if (idx != null) ys[idx] else ysAll.average().toFloat()),
                            if (idx != null) dayFmt.format(first.plusDays(Math.round(xs[idx] * span).toLong())) else rangeText(first, last),
                        )
                        if (ys.size >= 2) {
                            LineChart(
                                xs, ys, color, cursor, { cursor = it }, height = 220.dp,
                                yLabel = { fmtValue(kind, it) },
                                xLabel = { f -> shortFmt.format(first.plusDays(Math.round(f * span).toLong())) },
                            )
                        } else {
                            Text(fmtValue(kind, ys.first()) + " · " + dayFmt.format(shown.first().first), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item {
                val v = shown.map { it.second }
                TileGrid(
                    listOf(
                        lLatest to fmtValue(kind, v.last()),
                        lAvg to fmtValue(kind, v.average().toFloat()),
                        lMin to fmtValue(kind, v.min()),
                        lMax to fmtValue(kind, v.max()),
                    )
                )
            }

            item { Text(stringResource(R.string.md_entries), style = MaterialTheme.typography.titleMedium) }
            val rows = shown.asReversed().take(60)
            val nightsByDay: Map<LocalDate, SleepNight> =
                if (kind == DetailKind.Sleep) m.sleep.associateBy { Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() } else emptyMap()
            itemsIndexed(rows, key = { _, r -> r.first.toEpochDay() }) { i, (date, value) ->
                val shape = groupedShape(i, rows.size)
                val night = nightsByDay[date]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    onClick = { detail = date },
                    shape = shape,
                ) {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dayFmt.format(date), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(fmtValue(kind, value), style = MaterialTheme.typography.titleMedium)
                        }
                        if (night != null) {
                            val bedMs = night.endMs - (night.totalMin + night.awakeMin) * 60_000L
                            Text(
                                fmtTime(bedMs) + " → " + fmtTime(night.endMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val parts = listOf(night.deepMin, night.remMin, night.lightMin, night.awakeMin)
                            if (parts.sum() > 0) {
                                Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    parts.forEachIndexed { k, min ->
                                        if (min > 0) Box(Modifier.weight(min.toFloat()).fillMaxHeight().background(sc[k]))
                                    }
                                }
                                Text(
                                    listOf(lDeep to night.deepMin, lRem to night.remMin, lLight to night.lightMin, lAwake to night.awakeMin)
                                        .filter { it.second > 0 }
                                        .joinToString("  ·  ") { "${it.first} ${fmtDuration(it.second * 60)}" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
