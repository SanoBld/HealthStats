package com.healthstats.app.util

import com.healthstats.app.data.model.DayPoint
import com.healthstats.app.data.model.Metric
import java.text.NumberFormat
import java.util.Locale

private fun num(v: Double, decimals: Int): String =
    NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }.format(v)

/** French lab results give blood sugar in g/L. */
private fun gramsPerLitre() = Locale.getDefault().language == "fr"

/** The unit shown after a value of this metric (may be empty). */
fun unitOf(m: Metric): String = when {
    m == Metric.Sleep || m == Metric.ExerciseMinutes -> "" // written inside the value
    m == Metric.Glucose && gramsPerLitre() -> "g/L"
    else -> m.unit
}

/** The number alone, without its unit. */
fun fmtMetricNumber(m: Metric, v: Double): String = when {
    !v.isFinite() -> "—"
    m == Metric.Sleep -> fmtDuration((v * 3600).toLong())
    m == Metric.ExerciseMinutes -> fmtDuration((v * 60).toLong())
    m == Metric.Glucose && gramsPerLitre() -> num(v * 0.18016, 2)
    m == Metric.SkinTemp -> (if (v > 0) "+" else "") + num(v, m.decimals)
    else -> num(v, m.decimals)
}

fun fmtMetric(m: Metric, v: Double): String = (fmtMetricNumber(m, v) + " " + unitOf(m)).trim()

/** A day of this metric: blood pressure has two numbers. */
fun fmtPoint(m: Metric, p: DayPoint): String =
    if (m == Metric.BloodPressure && p.value2 > 0) "${num(p.value, 0)}/${num(p.value2, 0)} ${m.unit}"
    else fmtMetric(m, p.value)
