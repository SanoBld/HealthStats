package com.healthstats.app

import com.healthstats.app.data.health.ActivityMerger
import com.healthstats.app.data.remote.UpdateService
import com.healthstats.app.data.model.Agg
import com.healthstats.app.data.model.BodyMetrics
import com.healthstats.app.data.model.DayPoint
import com.healthstats.app.data.model.DayStat
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.data.model.TimedValue
import com.healthstats.app.data.model.Workout
import com.healthstats.app.data.model.bmiSeries
import com.healthstats.app.data.model.byDay
import com.healthstats.app.data.model.goalStreak
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.data.model.trendOf
import com.healthstats.app.util.gpxOf
import com.healthstats.app.util.trimEnds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DataTest {
    private val zone = ZoneOffset.UTC
    private val day = 86_400_000L

    @Test
    fun readingsAreGroupedByDay() {
        val list = listOf(TimedValue(1_000, 10.0), TimedValue(2_000, 20.0), TimedValue(day + 1, 5.0))
        assertEquals(listOf(15.0, 5.0), byDay(list, Agg.Average, zone).map { it.value })
        assertEquals(listOf(30.0, 5.0), byDay(list, Agg.Sum, zone).map { it.value })
        assertEquals(listOf(20.0, 5.0), byDay(list, Agg.Last, zone).map { it.value })
        val first = byDay(list, Agg.Average, zone).first()
        assertEquals(10.0, first.min, 0.0)
        assertEquals(20.0, first.max, 0.0)
    }

    @Test
    fun bmiUsesTheHeightOfTheTime() {
        val bmi = bmiSeries(listOf(DayPoint(10, 70.0)), listOf(DayPoint(1, 175.0)), 0)
        assertEquals(22.86, bmi.single().value, 0.01)
        assertTrue(bmiSeries(listOf(DayPoint(10, 70.0)), emptyList(), 0).isEmpty())
    }

    @Test
    fun streakCountsDaysInARow() {
        val today = LocalDate.of(2026, 5, 10)
        fun d(back: Long, steps: Int) = DayStat(today.toEpochDay() - back, steps)
        // Today is not over: not reaching the goal yet does not break the streak
        assertEquals(2, goalStreak(listOf(d(3, 100), d(2, 9000), d(1, 9000), d(0, 10)), 8000, today))
        assertEquals(3, goalStreak(listOf(d(2, 9000), d(1, 9000), d(0, 9000)), 8000, today))
        assertEquals(0, goalStreak(listOf(d(3, 9000)), 8000, today))
    }

    @Test
    fun stepsSeriesSkipsEmptyDays() {
        val s = seriesOf(Metric.Steps, listOf(DayStat(1, 0), DayStat(2, 500)), BodyMetrics(), emptyList())
        assertEquals(listOf(2L), s.map { it.epochDay })
    }

    @Test
    fun hidingTheEndsOfARoute() {
        // About 111 m between two points
        val route = (0..9).map { RoutePoint(45.0 + it * 0.001, 5.0) }
        val cut = trimEnds(route, 200.0)
        assertEquals(45.002, cut.first().lat, 1e-9)
        assertEquals(45.007, cut.last().lat, 1e-9)
        assertTrue(trimEnds(route.take(3), 200.0).isEmpty())
    }

    @Test
    fun gpxEscapesTheName() {
        val gpx = gpxOf("Run <&>", listOf(RoutePoint(45.5, 5.5, 200.0, 1_000)))
        assertTrue(gpx.contains("<name>Run &lt;&amp;&gt;</name>"))
        assertTrue(gpx.contains("lat=\"45.5000000\""))
        assertTrue(gpx.contains("<ele>200.0</ele>"))
    }

    @Test
    fun twoRunsOfTheSameAppStayTwo() {
        val a = Workout("a", 56, source = "com.a", start = 0, end = 60_000)
        val b = Workout("b", 56, source = "com.b", start = 60_000, end = 120_000)
        val c = Workout("c", 56, source = "com.a", start = 120_000, end = 180_000)
        assertEquals(2, ActivityMerger.merge(listOf(a, b, c)).size)
    }

    @Test
    fun trendComparesTheLastWeekWithTheFourBefore() {
        val today = LocalDate.of(2026, 6, 30)
        val t = today.toEpochDay()
        val points = (35L downTo 0L).map { DayPoint(t - it, if (it in 1..7) 110.0 else if (it == 0L) 5.0 else 100.0) }
        assertEquals(10, trendOf(points, today)!!.percent)
        assertEquals(null, trendOf(points.takeLast(5), today))
    }

    @Test
    fun updatesCompareVersionsAndPickTheRightFile() {
        assertTrue(UpdateService.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateService.isNewer("2.0.0", "2.0.0-beta.1"))
        assertEquals(false, UpdateService.isNewer("1.0.0", "1.0.0"))
        val names = listOf("app-universal-release.apk", "app-arm64-v8a-release.apk")
        assertEquals(names[1], UpdateService.pickApk(names, listOf("arm64-v8a")))
        assertEquals(names[0], UpdateService.pickApk(names, listOf("x86_64")))
    }

    @Test
    fun releaseNotesReadAsPlainText() {
        val notes = "## HealthStats v2.0.0\n\n### Fixes\n- A **bug**\n\n### Android\n| File |\n"
        assertEquals("Fixes\n• A bug", UpdateService.readable(notes))
    }
}
