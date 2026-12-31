package com.healthstats.app.ui.screens.metric

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.Agg
import com.healthstats.app.data.model.Category
import com.healthstats.app.data.model.DayPoint
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.date
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.ui.components.AppScreen
import com.healthstats.app.ui.components.BarChart
import com.healthstats.app.ui.components.ChartColors
import com.healthstats.app.ui.components.ChartHeader
import com.healthstats.app.ui.components.EmptyState
import com.healthstats.app.ui.components.ExplainedCard
import com.healthstats.app.ui.components.LineChart
import com.healthstats.app.ui.components.PeriodPicker
import com.healthstats.app.ui.components.TileGrid
import com.healthstats.app.ui.components.bucketize
import com.healthstats.app.ui.components.rangeOf
import com.healthstats.app.ui.components.rangeText
import com.healthstats.app.ui.theme.groupedShape
import com.healthstats.app.util.fmtDuration
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtMetric
import com.healthstats.app.util.fmtMetricNumber
import com.healthstats.app.util.fmtPoint
import com.healthstats.app.util.fmtTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private fun explanationOf(m: Metric): Int = when (m) {
    Metric.Steps -> R.string.home_steps_expl
    Metric.Sleep -> R.string.sleep_expl
    Metric.RestingHr, Metric.HeartRate, Metric.Hrv -> R.string.heart_expl
    Metric.BloodPressure -> R.string.expl_pressure
    Metric.Glucose -> R.string.expl_glucose
    Metric.Bmi -> R.string.expl_bmi
    else -> when (m.category) {
        Category.Body -> R.string.body_expl
        Category.Nutrition -> R.string.expl_nutrition
        Category.Cycle -> R.string.expl_cycle
        Category.Vitals -> R.string.expl_vitals
        else -> R.string.expl_activity
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(metric: Metric, point: DayPoint, health: HealthState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val m = health.metrics
    val sc = ChartColors.sleep()
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()) }
    val date = point.date()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(dayFmt.format(date).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineSmall)
            val night = if (metric == Metric.Sleep) {
                m.sleep.lastOrNull { Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() == date }
            } else null
            when {
                night != null -> {
                    val bedMs = night.endMs - (night.totalMin + night.awakeMin) * 60_000L
                    TileGrid(
                        listOf(
                            stringResource(R.string.md_total) to fmtDuration(night.totalMin * 60),
                            stringResource(R.string.md_bed) to fmtTime(bedMs),
                            stringResource(R.string.md_wake) to fmtTime(night.endMs),
                        )
                    )
                    val stages = listOf(
                        stringResource(R.string.sleep_deep) to night.deepMin,
                        stringResource(R.string.sleep_rem) to night.remMin,
                        stringResource(R.string.sleep_light) to night.lightMin,
                        stringResource(R.string.sleep_awake) to night.awakeMin,
                    )
                    if (stages.sumOf { it.second } > 0) {
                        Row(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            stages.forEachIndexed { k, (_, min) ->
                                if (min > 0) Box(Modifier.weight(min.toFloat()).fillMaxHeight().background(sc[k]))
                            }
                        }
                        TileGrid(stages.filter { it.second > 0 }.map { it.first to fmtDuration(it.second * 60) })
                    }
                }
                metric.agg == Agg.Average && metric != Metric.BloodPressure && point.count >= 1 && point.max > point.min -> TileGrid(
                    listOf(
                        stringResource(R.string.charts_avg) to fmtMetric(metric, point.value),
                        stringResource(R.string.md_min) to fmtMetric(metric, point.min),
                        stringResource(R.string.md_max) to fmtMetric(metric, point.max),
                    )
                )
                else -> TileGrid(listOf(stringResource(metric.label) to fmtPoint(metric, point)))
            }
        }
    }
}

/** One measurement over time: interactive chart, period (with custom dates), numbers and the list of days. */
@Composable
fun MetricDetailScreen(
    metric: Metric,
    health: HealthState,
    settings: AppSettings,
    onFavorites: (String) -> Unit,
    onBack: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val m = health.metrics
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // One value per day, oldest first
    val all: List<DayPoint> = remember(metric, health.days, m, health.workouts, settings.heightCm) {
        seriesOf(metric, health.days, m, health.workouts, settings.heightCm)
    }
    val points = remember(all) { all.map { it.date() to it.value.toFloat() } }
    var period by rememberSaveable { mutableIntStateOf(settings.chartPeriod) }
    var customStart by rememberSaveable { mutableLongStateOf(0L) }
    var customEnd by rememberSaveable { mutableLongStateOf(0L) }
    val custom = if (customStart != 0L) customStart to customEnd else null
    val range = remember(period, customStart, customEnd) { rangeOf(period, custom) }
    val shown = remember(all, range) {
        val from = range.first
        all.filter { (from == null || !it.date().isBefore(from)) && !it.date().isAfter(range.second) }
    }
    var detail by remember(metric) { mutableStateOf<DayPoint?>(null) }
    var selected by remember(range, metric) { mutableStateOf<Int?>(null) }
    var cursor by remember(range, metric) { mutableStateOf<Float?>(null) }
    val dayFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }
    val shortFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
    val color = ChartColors.accent(metric.color)
    val sc = ChartColors.sleep()
    val name = stringResource(metric.label)
    val favorites = remember(settings.favorites) { settings.favorites.split(',').filter { it.isNotEmpty() } }
    val pinned = metric.id in favorites
    val bars = metric.agg == Agg.Sum || metric.agg == Agg.Events

    detail?.let { DaySheet(metric, it, health) { detail = null } }

    AppScreen(
        name,
        onBack = onBack,
        actionCount = 1,
        actions = {
            FilledTonalIconToggleButton(
                checked = pinned,
                onCheckedChange = { on -> onFavorites((if (on) favorites + metric.id else favorites - metric.id).joinToString(",")) },
                modifier = Modifier.testTag("favorite"),
            ) {
                Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarOutline, stringResource(R.string.pin_to_summary))
            }
        },
    ) { inner ->
        LazyColumn(
            Modifier.padding(inner),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item { PeriodPicker(period, { period = it }, custom, { customStart = it.first; customEnd = it.second }, Modifier.padding(bottom = 11.dp)) }

            if (shown.isEmpty()) {
                item { EmptyState(metric.icon, stringResource(if (all.isEmpty()) R.string.metric_never else R.string.charts_empty)) }
                return@LazyColumn
            }

            item {
                // The chart always covers the whole period (empty days stay empty), like Apple Health
                val first = range.first ?: shown.first().date()
                val last = range.second
                val avgLabel = stringResource(R.string.charts_avg)
                ExplainedCard(title = name, explanation = stringResource(explanationOf(metric)), modifier = Modifier.padding(bottom = 11.dp)) {
                    if (bars) {
                        val segByDay: Map<LocalDate, List<Float>>? = if (metric == Metric.Sleep) {
                            m.sleep.associate {
                                Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() to
                                    listOf(it.deepMin / 60f, it.remMin / 60f, it.lightMin / 60f)
                            }
                        } else null
                        val bs = remember(points, first, last, metric, m.sleep) { bucketize(points, first, last, segByDay) }
                        val sel = selected?.takeIf { it in bs.values.indices }
                        val nz = bs.values.filter { it > 0f }
                        Column {
                            ChartHeader(
                                if (sel != null) name else stringResource(R.string.daily_average),
                                fmtMetric(metric, (if (sel != null) bs.values[sel] else if (nz.isEmpty()) 0f else nz.average().toFloat()).toDouble()),
                                if (sel != null) rangeText(bs.starts[sel], bs.ends[sel]) else rangeText(first, last),
                            )
                            BarChart(
                                bs.values, bs.labels, color, selected, { selected = it }, height = 220.dp,
                                yLabel = { fmtMetricNumber(metric, it.toDouble()) },
                                segments = bs.segments,
                                segmentColors = if (metric == Metric.Sleep) listOf(sc[0], sc[1], sc[2]) else emptyList(),
                            )
                        }
                    } else {
                        // Position of each point = its date inside the whole period
                        val span = ChronoUnit.DAYS.between(first, last).coerceAtLeast(1L).toFloat()
                        val xsAll = shown.map { ChronoUnit.DAYS.between(first, it.date()) / span }
                        val ysAll = shown.map { it.value.toFloat() }
                        val (xs, ys) = if (ysAll.size > 200) {
                            val n = 200
                            val gs = ysAll.size.toDouble() / n
                            (0 until n).map { i ->
                                val f = (i * gs).toInt(); val t = ((i + 1) * gs).toInt().coerceIn(f + 1, ysAll.size)
                                xsAll.subList(f, t).average().toFloat() to ysAll.subList(f, t).average().toFloat()
                            }.let { l -> l.map { it.first } to l.map { it.second } }
                        } else xsAll to ysAll
                        val idx = cursor?.let { c -> xs.indices.minByOrNull { abs(xs[it] - c) } }
                        Column {
                            ChartHeader(
                                if (idx != null) name else avgLabel,
                                fmtMetric(metric, (if (idx != null) ys[idx] else ysAll.average().toFloat()).toDouble()),
                                if (idx != null) dayFmt.format(first.plusDays((xs[idx] * span).roundToLong())) else rangeText(first, last),
                            )
                            if (ys.size >= 2) {
                                LineChart(
                                    xs, ys, color, cursor, { cursor = it }, height = 220.dp,
                                    yLabel = { fmtMetricNumber(metric, it.toDouble()) },
                                    xLabel = { f -> shortFmt.format(first.plusDays((f * span).roundToLong())) },
                                )
                            } else {
                                Text(dayFmt.format(shown.first().date()), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            item {
                val v = shown.map { it.value }
                TileGrid(
                    buildList {
                        add(stringResource(R.string.md_latest) to fmtPoint(metric, shown.last()))
                        add(stringResource(R.string.charts_avg) to fmtMetric(metric, v.average()))
                        add(stringResource(R.string.md_min) to fmtMetric(metric, shown.minOf { it.min }))
                        add(stringResource(R.string.md_max) to fmtMetric(metric, shown.maxOf { it.max }))
                        if (bars) add(stringResource(R.string.md_total) to fmtMetric(metric, v.sum()))
                        add(stringResource(R.string.md_days) to fmtInt(shown.size))
                    },
                    Modifier.padding(bottom = 11.dp),
                )
            }

            item { Text(stringResource(R.string.md_entries), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp)) }
            val rows = shown.asReversed().take(90)
            itemsIndexed(rows, key = { _, r -> r.epochDay }) { i, point ->
                val shape = groupedShape(i, rows.size)
                Surface(
                    onClick = { detail = point },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = shape,
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dayFmt.format(point.date()), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(fmtPoint(metric, point), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
