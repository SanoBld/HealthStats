package com.healthstats.app.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
import com.healthstats.app.data.model.trendOf
import com.healthstats.app.util.fmtMetric
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.goalStreak
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.ui.components.SectionTitle
import com.healthstats.app.ui.components.SummaryCard
import com.healthstats.app.ui.components.isWide
import com.healthstats.app.ui.components.springClick
import com.healthstats.app.ui.screens.browse.dayLabel
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtPoint
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

/** Daily exercise goal in minutes (the WHO advice is about 30 a day). */
const val EXERCISE_GOAL_MIN = 30

/** Daily active energy goal. */
const val KCAL_GOAL = 500

/** Three rings, one inside the other: steps, exercise minutes and energy of today. */
@Composable
fun RingsCard(settings: AppSettings, health: HealthState, today: LocalDate, modifier: Modifier = Modifier, onOpen: (Metric) -> Unit) {
    val stat = health.days.firstOrNull { it.epochDay == today.toEpochDay() }
    val zone = ZoneId.systemDefault()
    val minutes = remember(health.workouts, today) {
        health.workouts.filter { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == today }.sumOf { it.durationSec } / 60
    }
    val steps = stat?.steps ?: 0
    val kcal = stat?.kcal?.toInt() ?: 0
    val streak = remember(health.days, settings.stepGoal, today) { goalStreak(health.days, settings.stepGoal, today) }
    val parts = listOf(
        Triple(Metric.Steps, steps.toFloat() / settings.stepGoal.coerceAtLeast(1), "${fmtInt(steps)} / ${fmtInt(settings.stepGoal)}"),
        Triple(Metric.ExerciseMinutes, minutes.toFloat() / EXERCISE_GOAL_MIN, "$minutes / $EXERCISE_GOAL_MIN min"),
        Triple(Metric.Calories, kcal.toFloat() / KCAL_GOAL, "${fmtInt(kcal)} / $KCAL_GOAL kcal"),
    )
    val colors = listOf(Metric.Steps.color, Metric.Spo2.color, Metric.RestingHr.color)
    SummaryCard(
        label = stringResource(R.string.rings_title),
        icon = Icons.Rounded.LocalFireDepartment,
        accent = MaterialTheme.colorScheme.primary,
        modifier = modifier,
        stamp = if (streak >= 2) stringResource(R.string.streak, streak) else null,
        onClick = { onOpen(Metric.Steps) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Canvas(Modifier.size(128.dp)) {
                val w = 14.dp.toPx()
                parts.forEachIndexed { i, (_, progress, _) ->
                    val inset = w / 2 + i * (w + 3.dp.toPx())
                    val arc = Size(size.width - 2 * inset, size.height - 2 * inset)
                    drawArc(colors[i].copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                    val sweep = 360f * progress.coerceIn(0f, 1f)
                    if (sweep > 0f) drawArc(colors[i], -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEachIndexed { i, (metric, _, value) ->
                    Column {
                        Text(stringResource(metric.label), style = MaterialTheme.typography.labelMedium, color = colors[i])
                        Text(value, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

/** The metrics the person pinned (star on a metric page), as tiles. */
@Composable
fun FavoritesSection(settings: AppSettings, health: HealthState, modifier: Modifier = Modifier, onOpen: (Metric) -> Unit) {
    val items = remember(settings.favorites, health.days, health.metrics, health.workouts, settings.heightCm) {
        settings.favorites.split(',').mapNotNull { Metric.of(it) }.mapNotNull { m ->
            seriesOf(m, health.days, health.metrics, health.workouts, settings.heightCm).lastOrNull()?.let { m to it }
        }
    }
    if (items.isEmpty()) return
    val perRow = if (isWide()) 4 else 2
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.favorites))
        items.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (metric, point) ->
                    val shape = MaterialTheme.shapes.medium
                    Card(
                        Modifier.weight(1f).springClick(shape) { onOpen(metric) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = shape,
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(metric.icon, null, Modifier.size(18.dp), tint = metric.color)
                                Box(Modifier.weight(1f)) {
                                    Text(stringResource(metric.label), style = MaterialTheme.typography.labelMedium, color = metric.color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(fmtPoint(metric, point), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text(dayLabel(point.epochDay), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val TrendMetrics = listOf(
    Metric.Steps, Metric.ExerciseMinutes, Metric.Sleep, Metric.RestingHr, Metric.Hrv, Metric.Weight, Metric.Vo2,
)

/** What moved lately: the last 7 days against the 4 weeks before. Nothing is shown when nothing moved. */
@Composable
fun TrendsCard(health: HealthState, today: LocalDate, modifier: Modifier = Modifier, onOpen: (Metric) -> Unit) {
    val trends = remember(health.days, health.metrics, health.workouts, today) {
        TrendMetrics.mapNotNull { m ->
            trendOf(seriesOf(m, health.days, health.metrics, health.workouts), today)
                ?.takeIf { kotlin.math.abs(it.percent) >= 3 }
                ?.let { m to it }
        }
    }
    if (trends.isEmpty()) return
    Card(modifier.fillMaxWidth().testTag("trends"), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(vertical = 14.dp)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.trends_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.trends_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trends.forEach { (m, t) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(m) }.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(m.icon, null, tint = m.color)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(m.label), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.trend_from_to, fmtMetric(m, t.before), fmtMetric(m, t.recent)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text((if (t.percent > 0) "+" else "") + t.percent + " %", style = MaterialTheme.typography.titleMedium, color = m.color)
                }
            }
        }
    }
}
