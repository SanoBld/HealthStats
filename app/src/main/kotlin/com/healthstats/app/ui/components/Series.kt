package com.healthstats.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * A whole period cut in bars, like Apple Health: the bars always cover the full period (empty ones stay empty),
 * so changing the period always changes the chart. Up to 31 days: one bar per day; up to ~6 months: one per week;
 * longer: one per month. [values] is the average of the days that have data.
 */
class BucketSeries(
    val values: List<Float>,
    val labels: List<String>,
    val starts: List<LocalDate>,
    val ends: List<LocalDate>,
    val segments: List<List<Float>>?,
    val hasData: List<Boolean>,
)

private fun early(a: LocalDate, b: LocalDate): LocalDate = if (a.isBefore(b)) a else b

fun bucketize(
    points: List<Pair<LocalDate, Float>>,
    start: LocalDate,
    end: LocalDate,
    segmentsByDay: Map<LocalDate, List<Float>>? = null,
): BucketSeries {
    val loc = Locale.getDefault()
    val days = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1)
    val byDay = points.associate { it.first to it.second }
    // bucket boundaries
    val starts = ArrayList<LocalDate>()
    val ends = ArrayList<LocalDate>()
    val monthly = days > 200
    if (days <= 31) {
        var d = start
        while (!d.isAfter(end)) { starts.add(d); ends.add(d); d = d.plusDays(1) }
    } else if (!monthly) {
        var d = start
        while (!d.isAfter(end)) { starts.add(d); ends.add(early(d.plusDays(6), end)); d = d.plusDays(7) }
    } else {
        var d = start
        while (!d.isAfter(end)) {
            val last = d.withDayOfMonth(d.lengthOfMonth())
            starts.add(d); ends.add(early(last, end)); d = last.plusDays(1)
        }
    }
    val values = ArrayList<Float>()
    val has = ArrayList<Boolean>()
    val segs = if (segmentsByDay != null) ArrayList<List<Float>>() else null
    for (i in starts.indices) {
        var sum = 0f; var n = 0
        val segSum = FloatArray(4); var segN = 0
        var d = starts[i]
        while (!d.isAfter(ends[i])) {
            byDay[d]?.let { if (it > 0f) { sum += it; n++ } }
            segmentsByDay?.get(d)?.let { s -> if (s.sum() > 0f) { for (k in s.indices.take(4)) segSum[k] += s[k]; segN++ } }
            d = d.plusDays(1)
        }
        values.add(if (n > 0) sum / n else 0f)
        has.add(n > 0)
        segs?.add(if (segN > 0) segSum.map { it / segN } else emptyList())
    }
    val dayFmt = DateTimeFormatter.ofPattern("d MMM", loc)
    val monthFmt = DateTimeFormatter.ofPattern("MMM yy", loc)
    val labels = starts.map { if (monthly) monthFmt.format(it) else dayFmt.format(it) }
    return BucketSeries(values, labels, starts, ends, segs, has)
}

/** "24 – 30 nov. 2026", or one date when the bar is one day. */
fun rangeText(a: LocalDate, b: LocalDate): String {
    val loc = Locale.getDefault()
    val full = DateTimeFormatter.ofPattern("d MMM yyyy", loc)
    if (a == b) return full.format(a)
    val short = DateTimeFormatter.ofPattern("d MMM", loc)
    return if (a.year == b.year) short.format(a) + " – " + full.format(b) else full.format(a) + " – " + full.format(b)
}

/** Apple Health style header over a chart: small caps label, big value, date range. */
@Composable
fun ChartHeader(label: String, value: String, range: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = LocalContentColor.current.copy(alpha = 0.7f))
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(range, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.7f))
    }
}
