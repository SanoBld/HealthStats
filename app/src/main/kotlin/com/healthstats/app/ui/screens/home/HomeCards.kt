package com.healthstats.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.BodyMetrics
import com.healthstats.app.data.model.DayStat
import com.healthstats.app.ui.components.BigValue
import com.healthstats.app.ui.components.ChartColors
import com.healthstats.app.ui.components.HighlightCard
import com.healthstats.app.ui.components.MiniBars
import com.healthstats.app.ui.components.MiniLine
import com.healthstats.app.ui.components.Ring
import com.healthstats.app.ui.components.SectionTitle
import com.healthstats.app.ui.components.StatColumn
import com.healthstats.app.ui.components.SummaryCard
import com.healthstats.app.ui.components.WavyProgress
import com.healthstats.app.ui.components.onAccent
import com.healthstats.app.util.fmtDate
import com.healthstats.app.util.fmtDistance
import com.healthstats.app.util.fmtDuration
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtKcal
import com.healthstats.app.util.fmtTime
import com.healthstats.app.util.sleepScoreOf
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The home summary, in the spirit of Apple Health (neutral cards, colored label, big numbers, tiny charts)
 * but painted with the Material You theme. Details (interactive charts, history) are one tap away.
 */

/** The time of a measure when it is from today, its date otherwise. */
private fun stampOf(ms: Long, today: LocalDate): String {
    val day = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    return if (day == today) fmtTime(ms) else fmtDate(ms)
}

private fun stampOfDay(epochDay: Long, today: LocalDate): String {
    val day = LocalDate.ofEpochDay(epochDay)
    return if (day == today) "" else fmtDate(day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
}

/** Steps of today (ring, distance, calories) and of the last 7 days (bars). */
@Composable
fun StepsCard(settings: AppSettings, days: List<DayStat>, today: LocalDate, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    val stat = days.firstOrNull { it.epochDay == today.toEpochDay() }
    val steps = stat?.steps ?: 0
    val week = remember(days, today) {
        (6 downTo 0).map { d -> (days.firstOrNull { it.epochDay == today.toEpochDay() - d }?.steps ?: 0).toFloat() }
    }
    val labels = remember(today) {
        (6 downTo 0).map { today.minusDays(it.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
    }
    val accent = ChartColors.steps()
    val goal = settings.stepGoal
    val progress = if (goal > 0) steps.toFloat() / goal else 0f
    SummaryCard(
        label = stringResource(R.string.home_steps_today),
        icon = Icons.Rounded.DirectionsRun,
        accent = accent,
        modifier = modifier,
        stamp = stringResource(R.string.home_stamp_today),
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BigValue(fmtInt(steps), stringResource(R.string.detail_steps).lowercase())
                Text(
                    stringResource(R.string.home_goal, fmtInt(goal)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (stat != null && stat.distanceM > 0) {
                        StatColumn(stringResource(R.string.detail_distance), fmtDistance(stat.distanceM), labelColor = accent)
                    }
                    if (stat != null && stat.kcal > 0) {
                        StatColumn(stringResource(R.string.detail_kcal), fmtKcal(stat.kcal), labelColor = accent)
                    }
                }
            }
            Ring(progress, accent, diameter = 76.dp, stroke = 10.dp) {
                val pct = if (progress.isFinite()) (progress.coerceIn(0f, 9.99f) * 100).toInt() else 0
                Text("$pct %", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (week.any { it > 0f }) {
            MiniBars(week, accent, Modifier.fillMaxWidth().height(48.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEach {
                    Text(
                        it,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Workout days of this week + totals. */
@Composable
fun WeekCard(workoutDays: Set<LocalDate>, count: Int, goal: Int, totalSec: Long, distanceM: Double, kcal: Double, today: LocalDate, modifier: Modifier = Modifier) {
    val monday = today.with(DayOfWeek.MONDAY)
    val accent = ChartColors.workouts()
    SummaryCard(
        label = stringResource(R.string.home_week),
        icon = Icons.Rounded.FitnessCenter,
        accent = accent,
        modifier = modifier,
        stamp = stringResource(R.string.home_week_goal, count, goal),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..6) {
                val d = monday.plusDays(i.toLong())
                val done = d in workoutDays
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(if (done) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Rounded.FitnessCenter, null, Modifier.size(18.dp), tint = onAccent(accent))
                    }
                    Text(
                        d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (d == today) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        WavyProgress(if (goal > 0) count.toFloat() / goal else 0f, color = accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            StatColumn(stringResource(R.string.detail_duration), fmtDuration(totalSec), labelColor = accent)
            if (distanceM > 0) StatColumn(stringResource(R.string.detail_distance), fmtDistance(distanceM), labelColor = accent)
            else if (kcal > 0) StatColumn(stringResource(R.string.detail_kcal), fmtKcal(kcal), labelColor = accent)
        }
    }
}

/** One line of the score: a colored dot, a name and the points. */
@Composable
private fun PointsLine(label: String, points: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        Text(points, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

/** Last night: score ring with its three parts, stages, and the last 7 nights. */
@Composable
fun SleepCard(m: BodyMetrics, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    if (m.sleep.isEmpty()) return
    val today = remember { LocalDate.now() }
    val last = m.sleep.last()
    val score = remember(m.sleep) { sleepScoreOf(m.sleep) }
    val week = remember(m.sleep) { m.sleep.takeLast(7).map { it.totalMin / 60f } }
    val sc = ChartColors.sleep()
    val accent = sc[0]
    val stages = listOf(
        Triple(stringResource(R.string.sleep_deep), last.deepMin, sc[0]),
        Triple(stringResource(R.string.sleep_rem), last.remMin, sc[1]),
        Triple(stringResource(R.string.sleep_light), last.lightMin, sc[2]),
        Triple(stringResource(R.string.sleep_awake), last.awakeMin, sc[3]),
    ).filter { it.second > 0 }
    SummaryCard(
        label = stringResource(if (score != null) R.string.sleep_score else R.string.sleep_title),
        icon = Icons.Rounded.Bedtime,
        accent = accent,
        modifier = modifier,
        stamp = stampOf(last.endMs, today),
        onClick = onOpen,
    ) {
        if (score != null) {
            val level = when {
                score.total >= 90 -> R.string.sleep_score_excellent
                score.total >= 75 -> R.string.sleep_score_good
                score.total >= 50 -> R.string.sleep_score_ok
                else -> R.string.sleep_score_low
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Ring(score.total / 100f, accent, diameter = 88.dp, stroke = 11.dp) {
                    Text(score.total.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(level), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        stringResource(R.string.sleep_asleep) + " " + fmtDuration(last.totalMin * 60),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PointsLine(stringResource(R.string.sleep_pts_duration), "${score.duration}/50", sc[0])
                    PointsLine(stringResource(R.string.sleep_pts_bedtime), "${score.bedtime}/30", sc[1])
                    PointsLine(stringResource(R.string.sleep_pts_interruptions), "${score.interruptions}/20", sc[2])
                }
            }
        } else {
            BigValue(fmtDuration(last.totalMin * 60))
        }
        if (stages.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                stages.forEach { (_, min, c) -> Box(Modifier.weight(min.toFloat()).fillMaxHeight().background(c)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                stages.forEach { (name, min, c) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text(fmtDuration(min * 60), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        if (week.size >= 2) MiniBars(week, accent, Modifier.fillMaxWidth().height(40.dp))
    }
}

/** Resting heart rate (or daily average): latest value + 30-day trend, and today's min / avg / max + HRV. */
@Composable
fun HeartCard(m: BodyMetrics, today: LocalDate, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    val rest = remember(m.restingHr) { m.restingHr.takeLast(30) }
    val days = remember(m.hrDays) { m.hrDays.takeLast(30) }
    val useRest = rest.size >= 2
    val ys = remember(rest, days) { if (useRest) rest.map { it.value.toFloat() } else days.map { it.avg.toFloat() } }
    if (ys.size < 2 && m.hrv.isEmpty() && m.hrDays.isEmpty()) return
    val accent = ChartColors.heart()
    val todayHr = m.hrDays.lastOrNull { it.epochDay == today.toEpochDay() }
    val latest = ys.lastOrNull()
    val stamp = if (useRest) rest.lastOrNull()?.let { stampOf(it.time, today) }
    else days.lastOrNull()?.let { stampOfDay(it.epochDay, today) }?.ifEmpty { null }
    val lAvg = stringResource(R.string.heart_today_avg)
    val lMin = stringResource(R.string.heart_today_min)
    val lMax = stringResource(R.string.heart_today_max)
    val lHrv = stringResource(R.string.hrv_title)
    val tiles = buildList {
        todayHr?.let {
            add(lAvg to "${it.avg}")
            if (it.min > 0) add(lMin to "${it.min}")
            if (it.max > 0) add(lMax to "${it.max}")
        }
        m.hrv.lastOrNull()?.let { add(lHrv to "${it.value.toInt()} ms") }
    }
    SummaryCard(
        label = stringResource(if (useRest) R.string.home_resting_hr else R.string.heart_avg_title),
        icon = Icons.Rounded.Favorite,
        accent = accent,
        modifier = modifier,
        stamp = stamp,
        onClick = onOpen,
    ) {
        if (latest != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigValue("${latest.toInt()}", "bpm", Modifier.weight(1f))
                if (ys.size >= 2) MiniLine(ys, accent, Modifier.width(120.dp).height(52.dp))
            }
        }
        if (tiles.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                tiles.take(4).forEach { (l, v) -> StatColumn(l, v) }
            }
        }
    }
}

/** Weight (latest + trend), VO2 max and oxygen. */
@Composable
fun BodyCard(m: BodyMetrics, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    val w = remember(m.weight) { m.weight.takeLast(60) }
    val vo2 = m.vo2.lastOrNull()
    val spo2 = m.spo2.lastOrNull()
    if (w.isEmpty() && vo2 == null && spo2 == null) return
    val today = remember { LocalDate.now() }
    val ys = remember(w) { w.map { it.value.toFloat() } }
    val accent = ChartColors.weight()
    val lVo2 = stringResource(R.string.vo2_title)
    val lSpo2 = stringResource(R.string.spo2_title)
    val tiles = buildList {
        vo2?.let { add(lVo2 to String.format(Locale.getDefault(), "%.1f", it.value)) }
        spo2?.let { add(lSpo2 to String.format(Locale.getDefault(), "%.0f %%", it.value)) }
    }
    SummaryCard(
        label = stringResource(R.string.body_title),
        icon = Icons.Rounded.MonitorWeight,
        accent = accent,
        modifier = modifier,
        stamp = w.lastOrNull()?.let { stampOf(it.time, today) },
        onClick = onOpen,
    ) {
        if (w.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigValue(String.format(Locale.getDefault(), "%.1f", w.last().value), "kg", Modifier.weight(1f))
                if (ys.size >= 2) MiniLine(ys, accent, Modifier.width(120.dp).height(52.dp))
            }
        }
        if (tiles.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                tiles.forEach { (l, v) -> StatColumn(l, v) }
            }
        }
    }
}

/**
 * "Highlights": a sentence for what stands out. Each one only appears when the data really differs
 * (bedtime by 10 min or more, resting heart rate by 2 bpm or more, steps by 10 % or more).
 */
@Composable
fun HighlightsSection(m: BodyMetrics, days: List<DayStat>, today: LocalDate, modifier: Modifier = Modifier) {
    val bed = remember(m.sleep) { sleepScoreOf(m.sleep)?.bedtimeShiftMin?.takeIf { abs(it) >= 10 } }
    val rhr = remember(m.restingHr) {
        val v = m.restingHr.takeLast(31).map { it.value }
        if (v.size < 8) null else (v.last() - v.dropLast(1).average()).roundToInt().takeIf { abs(it) >= 2 }
    }
    val steps = remember(days, today) {
        val yesterday = days.firstOrNull { it.epochDay == today.toEpochDay() - 1 }?.steps ?: 0
        val before = (2L..8L).map { d -> days.firstOrNull { it.epochDay == today.toEpochDay() - d }?.steps ?: 0 }.filter { it > 0 }
        if (yesterday <= 0 || before.size < 3) null
        else ((yesterday / before.average() - 1.0) * 100.0).roundToInt().takeIf { abs(it) >= 10 }
    }
    if (bed == null && rhr == null && steps == null) return

    val sleepAccent = ChartColors.sleep()[0]
    val heartAccent = ChartColors.heart()
    val stepsAccent = ChartColors.steps()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionTitle(stringResource(R.string.home_highlights))
        if (bed != null) {
            HighlightCard(
                stringResource(R.string.sleep_title), Icons.Rounded.Bedtime, sleepAccent,
                if (bed < 0) stringResource(R.string.hl_bed_earlier, -bed) else stringResource(R.string.hl_bed_later, bed),
            )
        }
        if (rhr != null) {
            HighlightCard(
                stringResource(R.string.heart_title), Icons.Rounded.Favorite, heartAccent,
                if (rhr < 0) stringResource(R.string.hl_rhr_lower, -rhr) else stringResource(R.string.hl_rhr_higher, rhr),
            )
        }
        if (steps != null) {
            HighlightCard(
                stringResource(R.string.detail_steps), Icons.Rounded.DirectionsRun, stepsAccent,
                if (steps > 0) stringResource(R.string.hl_steps_more, steps) else stringResource(R.string.hl_steps_less, -steps),
            )
        }
    }
}
