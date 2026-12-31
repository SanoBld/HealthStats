package com.healthstats.app.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun dayOf(ms: Long, zone: ZoneId): Long = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()

/** Groups raw readings into one [DayPoint] per day, oldest first. */
fun byDay(list: List<TimedValue>, agg: Agg, zone: ZoneId = ZoneId.systemDefault()): List<DayPoint> =
    list.groupBy { dayOf(it.time, zone) }
        .map { (day, l) ->
            val values = l.map { it.value }
            val value = when (agg) {
                Agg.Sum -> values.sum()
                Agg.Average -> values.average()
                Agg.Last -> l.maxBy { it.time }.value
                Agg.Events -> l.size.toDouble()
            }
            DayPoint(day, value, values.min(), values.max(), l.size)
        }
        .sortedBy { it.epochDay }

/** Body mass index from the weights (kg) and the height (cm). */
fun bmiSeries(weights: List<DayPoint>, heights: List<DayPoint>, profileHeightCm: Int): List<DayPoint> {
    if (profileHeightCm <= 0 && heights.isEmpty()) return emptyList()
    return weights.mapNotNull { w ->
        val cm = heights.lastOrNull { it.epochDay <= w.epochDay }?.value
            ?: heights.firstOrNull()?.value
            ?: profileHeightCm.toDouble()
        if (cm < 50) null else {
            val bmi = w.value / ((cm / 100) * (cm / 100))
            DayPoint(w.epochDay, bmi)
        }
    }
}

/** Every day of one metric, wherever the app keeps it. Oldest first; days without data are absent. */
fun seriesOf(
    metric: Metric,
    days: List<DayStat>,
    body: BodyMetrics,
    workouts: List<Workout>,
    profileHeightCm: Int = 0,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DayPoint> = when (metric) {
    Metric.Steps -> days.filter { it.steps > 0 }.map { DayPoint(it.epochDay, it.steps.toDouble()) }
    Metric.Distance -> days.filter { it.distanceM > 0 }.map { DayPoint(it.epochDay, it.distanceM / 1000) }
    Metric.Calories -> days.filter { it.kcal > 0 }.map { DayPoint(it.epochDay, it.kcal) }
    Metric.ExerciseMinutes -> byDay(workouts.map { TimedValue(it.start, it.durationSec / 60.0) }, Agg.Sum, zone)
    Metric.Sleep -> byDay(body.sleep.map { TimedValue(it.endMs, it.totalMin / 60.0) }, Agg.Sum, zone)
    Metric.HeartRate -> body.hrDays.map { DayPoint(it.epochDay, it.avg.toDouble(), it.min.toDouble(), it.max.toDouble()) }
    Metric.RestingHr -> byDay(body.restingHr, Agg.Average, zone)
    Metric.Hrv -> byDay(body.hrv, Agg.Average, zone)
    Metric.Weight -> byDay(body.weight, Agg.Last, zone)
    Metric.Spo2 -> byDay(body.spo2, Agg.Average, zone)
    Metric.Vo2 -> byDay(body.vo2, Agg.Average, zone)
    Metric.Bmi -> bmiSeries(byDay(body.weight, Agg.Last, zone), body.extra[Metric.Height.id].orEmpty(), profileHeightCm)
    else -> body.extra[metric.id].orEmpty()
}

fun DayPoint.date(): LocalDate = LocalDate.ofEpochDay(epochDay)

/**
 * Days in a row, ending today (or yesterday: today is not over), where the goal was reached.
 */
fun goalStreak(days: List<DayStat>, goal: Int, today: LocalDate = LocalDate.now()): Int {
    if (goal <= 0) return 0
    val ok = days.filter { it.steps >= goal }.map { it.epochDay }.toHashSet()
    var d = today.toEpochDay()
    if (d !in ok) d--
    var n = 0
    while (d in ok) { n++; d-- }
    return n
}

/** Change of the last 7 full days compared with the 4 weeks before them. */
class Trend(val recent: Double, val before: Double) {
    val percent: Int get() = Math.round((recent / before - 1.0) * 100.0).toInt()
}

/** Null when there is not enough data on both sides to compare honestly. Today is left out: it is not over. */
fun trendOf(points: List<DayPoint>, today: LocalDate = LocalDate.now()): Trend? {
    val t = today.toEpochDay()
    val recent = points.filter { it.epochDay in (t - 7) until t }.map { it.value }
    val before = points.filter { it.epochDay in (t - 35) until (t - 7) }.map { it.value }
    if (recent.size < 3 || before.size < 7) return null
    val base = before.average()
    if (base <= 0) return null
    return Trend(recent.average(), base)
}
