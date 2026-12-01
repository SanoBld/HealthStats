package com.healthstats.app.util

import com.healthstats.app.data.model.SleepNight
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Estimated sleep score, shaped like Apple's: duration out of 50, bedtime out of 30, interruptions out of 20.
 * It is an estimate computed on the phone, not a medical measure.
 */
class SleepScore(
    val total: Int,
    val duration: Int,
    val bedtime: Int,
    val interruptions: Int,
    /** Minutes later (+) or earlier (−) than the average bedtime of the previous nights. */
    val bedtimeShiftMin: Int,
)

/** Duration that earns all 50 points: 7 h 30. */
private const val GOAL_MIN = 450.0

/** Bedtime within this many minutes of the average earns all 30 points. */
private const val BEDTIME_TOLERANCE_MIN = 30.0

/** Bedtime in minutes counted from 12:00, so a bedtime around midnight does not wrap to the next day. */
private fun bedtimeKey(n: SleepNight): Double {
    val startMs = n.endMs - (n.totalMin + n.awakeMin) * 60_000L
    val t = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault()).toLocalTime()
    val min = t.hour * 60 + t.minute
    return ((min - 720 + 1440) % 1440).toDouble()
}

/**
 * Score of the night at [index]. Null when it cannot be estimated honestly: the sleep app wrote no stages
 * (so interruptions are unknown) or there are fewer than 3 earlier nights to compare the bedtime with.
 */
fun sleepScoreOf(nights: List<SleepNight>, index: Int = nights.lastIndex): SleepScore? {
    val n = nights.getOrNull(index) ?: return null
    if (n.totalMin <= 0 || n.deepMin + n.remMin + n.lightMin <= 0) return null
    val before = nights.subList(maxOf(0, index - 7), index).filter { it.totalMin > 0 }
    if (before.size < 3) return null

    val shift = bedtimeKey(n) - before.map { bedtimeKey(it) }.average()
    val duration = (50.0 * minOf(1.0, n.totalMin / GOAL_MIN)).roundToInt()
    val bedtime = (30.0 - maxOf(0.0, abs(shift) - BEDTIME_TOLERANCE_MIN) / 3.0).coerceIn(0.0, 30.0).roundToInt()
    val interruptions = (20.0 - n.awakeMin / 4.0).coerceIn(0.0, 20.0).roundToInt()
    return SleepScore(duration + bedtime + interruptions, duration, bedtime, interruptions, shift.roundToInt())
}
