package com.healthstats.app.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.aggregate.AggregationResult
import com.healthstats.app.data.model.DayStat
import com.healthstats.app.data.model.DayPoint
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.byDay
import com.healthstats.app.data.model.HcStatus
import com.healthstats.app.data.model.BodyMetrics
import com.healthstats.app.data.model.HrDay
import com.healthstats.app.data.model.SleepNight
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.data.model.RouteResult
import com.healthstats.app.data.model.TimedValue
import com.healthstats.app.data.model.Workout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.Period
import java.time.temporal.ChronoUnit
import java.time.ZoneId
import kotlin.reflect.KClass

/** The only place that talks to Health Connect. Returns plain app models. */
/** Daily totals read, and the days (epoch) that could not be read. */
class DailyRead(val days: List<DayStat>, val failed: List<LongRange>)

/** What [HealthConnectManager.metrics] read. A null part was not read: keep the saved one. */
class BodyRead(
    val sleep: List<SleepNight>?,
    val restingHr: List<TimedValue>?,
    val weight: List<TimedValue>?,
    val hrv: List<TimedValue>?,
    val spo2: List<TimedValue>?,
    val vo2: List<TimedValue>?,
    val hrDays: List<HrDay>?,
    val extra: Map<String, List<DayPoint>>,
)

class HealthConnectManager(private val ctx: Context) {

    private val client by lazy { HealthConnectClient.getOrCreate(ctx) }

    /** Runs [block]; returns null on any error. Cancellation (timeouts) still goes through. */
    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    fun status(): HcStatus = when (HealthConnectClient.getSdkStatus(ctx)) {
        HealthConnectClient.SDK_AVAILABLE -> HcStatus.Available
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcStatus.UpdateRequired
        else -> HcStatus.Unavailable
    }

    suspend fun allGranted(): Set<String> = client.permissionController.getGrantedPermissions()

    suspend fun granted(): Set<String> =
        client.permissionController.getGrantedPermissions().filter { it in HealthPermissions.ALL }.toSet()

    private fun range(s: Long, e: Long) =
        TimeRangeFilter.between(Instant.ofEpochMilli(s), Instant.ofEpochMilli(e))

    /** Without the history permission Health Connect only allows ~30 days back: stay inside to avoid errors. */
    private suspend fun clampStart(startMs: Long): Long {
        val hasHistory = safe { client.permissionController.getGrantedPermissions().contains(HealthPermissions.HISTORY) } ?: false
        return if (hasHistory) startMs else maxOf(startMs, System.currentTimeMillis() - 29L * 24 * 3600 * 1000)
    }

    private suspend fun <T : Record> firstOf(type: KClass<T>, fromMs: Long, toMs: Long, time: (T) -> Long): Long? = safe {
        client.readRecords(
            ReadRecordsRequest(type, range(fromMs, toMs), ascendingOrder = true, pageSize = 1)
        ).records.firstOrNull()?.let(time)
    }

    /** Date of the oldest data in Health Connect (steps, workouts, sleep, weight, heart rate). Falls back to one year ago. */
    suspend fun firstDataMs(): Long {
        val now = System.currentTimeMillis()
        val floor = clampStart(0L)
        val found = listOfNotNull(
            firstOf(StepsRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(ExerciseSessionRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(SleepSessionRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(WeightRecord::class, floor, now) { it.time.toEpochMilli() },
            firstOf(HeartRateRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(NutritionRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(HydrationRecord::class, floor, now) { it.startTime.toEpochMilli() },
            firstOf(BloodPressureRecord::class, floor, now) { it.time.toEpochMilli() },
            firstOf(BloodGlucoseRecord::class, floor, now) { it.time.toEpochMilli() },
            firstOf(MenstruationFlowRecord::class, floor, now) { it.time.toEpochMilli() },
        )
        return found.minOrNull() ?: (now - 365L * 86_400_000L)
    }

    // ---- Workouts ----

    /** All exercise sessions, without stats (fast). Stats come later with [stats]. */
    suspend fun sessions(startMs: Long, endMs: Long): List<Workout> {
        val from = clampStart(startMs)
        val out = ArrayList<Workout>()
        var token: String? = null
        do {
            val res = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = range(from, endMs),
                    pageSize = 500,
                    pageToken = token,
                )
            )
            for (r in res.records) {
                val route = r.exerciseRouteResult
                out.add(
                    Workout(
                        id = r.metadata.id,
                        type = r.exerciseType,
                        title = r.title ?: "",
                        notes = r.notes ?: "",
                        source = r.metadata.dataOrigin.packageName,
                        start = r.startTime.toEpochMilli(),
                        end = r.endTime.toEpochMilli(),
                        hasRoute = route is ExerciseRouteResult.Data || route is ExerciseRouteResult.ConsentRequired,
                    )
                )
            }
            token = res.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    private val statMetrics = setOf(
        DistanceRecord.DISTANCE_TOTAL,
        ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
        TotalCaloriesBurnedRecord.ENERGY_TOTAL,
        StepsRecord.COUNT_TOTAL,
        HeartRateRecord.BPM_AVG,
        HeartRateRecord.BPM_MAX,
        HeartRateRecord.BPM_MIN,
    )

    private suspend fun aggregate(w: Workout, origins: Set<DataOrigin>): AggregationResult? = safe {
        client.aggregate(
            AggregateRequest(
                metrics = statMetrics,
                timeRangeFilter = range(w.start, w.end),
                dataOriginFilter = origins,
            )
        )
    }

    private fun AggregationResult.hasNoData(): Boolean =
        (this[DistanceRecord.DISTANCE_TOTAL] == null) &&
            (this[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL] == null) &&
            (this[TotalCaloriesBurnedRecord.ENERGY_TOTAL] == null) &&
            (this[StepsRecord.COUNT_TOTAL] == null) &&
            (this[HeartRateRecord.BPM_AVG] == null)

    /** Distance, calories, steps and heart rate of one workout. Uses only the app that wrote the workout first. */
    suspend fun stats(w: Workout): Workout {
        var res = if (w.source.isNotEmpty()) aggregate(w, setOf(DataOrigin(w.source))) else null
        if (res == null || res.hasNoData()) res = aggregate(w, emptySet()) ?: res
        if (res == null) return w
        val active = res[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
        val total = res[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0
        return w.copy(
            distanceM = res[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0,
            kcal = if (active > 0) active else total,
            steps = (res[StepsRecord.COUNT_TOTAL] ?: 0L).toInt(),
            hrAvg = (res[HeartRateRecord.BPM_AVG] ?: 0L).toInt(),
            hrMax = (res[HeartRateRecord.BPM_MAX] ?: 0L).toInt(),
            hrMin = (res[HeartRateRecord.BPM_MIN] ?: 0L).toInt(),
            statsDone = true,
        )
    }

    // ---- GPS route ----

    fun pointsOf(route: ExerciseRoute): List<RoutePoint> = route.route.map {
        RoutePoint(it.latitude, it.longitude, it.altitude?.inMeters ?: Double.NaN, it.time.toEpochMilli())
    }

    /** Route of one session. If Android needs the user's approval, returns Consent (the screen then asks). */
    suspend fun route(sessionId: String): RouteResult {
        val rec = safe { client.readRecord(ExerciseSessionRecord::class, sessionId).record } ?: return RouteResult.None
        return when (val r = rec.exerciseRouteResult) {
            is ExerciseRouteResult.Data -> RouteResult.Data(pointsOf(r.exerciseRoute))
            is ExerciseRouteResult.ConsentRequired -> RouteResult.Consent(sessionId)
            else -> RouteResult.None
        }
    }

    // ---- Samples during a workout (heart rate, speed, power) ----

    /** Reads one kind of record over a time range. Uses the workout's app first, then all apps. */
    private suspend fun <T : Record> series(
        type: KClass<T>, startMs: Long, endMs: Long, source: String, extract: (T) -> List<TimedValue>,
    ): List<TimedValue> {
        suspend fun read(origins: Set<DataOrigin>): List<TimedValue> {
            val out = ArrayList<TimedValue>()
            var token: String? = null
            do {
                val res = client.readRecords(
                    ReadRecordsRequest(
                        recordType = type,
                        timeRangeFilter = range(startMs, endMs),
                        dataOriginFilter = origins,
                        pageSize = 1000,
                        pageToken = token,
                    )
                )
                for (rec in res.records) out.addAll(extract(rec))
                token = res.pageToken
            } while (!token.isNullOrEmpty())
            return out.sortedBy { it.time }
        }
        val first = if (source.isNotEmpty()) safe { read(setOf(DataOrigin(source))) } else null
        if (!first.isNullOrEmpty()) return first
        return safe { read(emptySet()) } ?: emptyList()
    }

    suspend fun heartRate(startMs: Long, endMs: Long, source: String): List<TimedValue> =
        series(HeartRateRecord::class, startMs, endMs, source) { r ->
            r.samples.map { TimedValue(it.time.toEpochMilli(), it.beatsPerMinute.toDouble()) }
        }

    /** Speed in km/h. */
    suspend fun speed(startMs: Long, endMs: Long, source: String): List<TimedValue> =
        series(SpeedRecord::class, startMs, endMs, source) { r ->
            r.samples.map { TimedValue(it.time.toEpochMilli(), it.speed.inMetersPerSecond * 3.6) }
        }

    /** Power in watts. */
    suspend fun power(startMs: Long, endMs: Long, source: String): List<TimedValue> =
        series(PowerRecord::class, startMs, endMs, source) { r ->
            r.samples.map { TimedValue(it.time.toEpochMilli(), it.power.inWatts) }
        }

    // ---- Daily totals ----

    /** Daily totals between two dates, read in chunks of 120 days. */
    suspend fun daily(startMs: Long, endMs: Long, onProgress: (Float) -> Unit = {}): DailyRead {
        val zone = ZoneId.systemDefault()
        val from = LocalDateTime.ofInstant(Instant.ofEpochMilli(clampStart(startMs)), zone).toLocalDate().atStartOfDay()
        val to = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMs), zone).toLocalDate().plusDays(1).atStartOfDay()
        val out = ArrayList<DayStat>()
        val failed = ArrayList<LongRange>()
        var a = from
        var done = 0
        val chunks = (ChronoUnit.DAYS.between(from, to) / 120 + 1).toInt()
        while (a.isBefore(to)) {
            val next = a.plusDays(120)
            val b = if (next.isBefore(to)) next else to
            val chunkStart = a
            val res = withTimeoutOrNull(25_000) {
                safe {
                    client.aggregateGroupByPeriod(
                        AggregateGroupByPeriodRequest(
                            metrics = setOf(
                                StepsRecord.COUNT_TOTAL,
                                DistanceRecord.DISTANCE_TOTAL,
                                ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                                TotalCaloriesBurnedRecord.ENERGY_TOTAL,
                            ),
                            timeRangeFilter = TimeRangeFilter.between(chunkStart, b),
                            timeRangeSlicer = Period.ofDays(1),
                        )
                    )
                }
            }
            if (res == null) failed.add(chunkStart.toLocalDate().toEpochDay() until b.toLocalDate().toEpochDay())
            res?.forEach {
                val active = it.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
                val total = it.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0
                out.add(
                    DayStat(
                        epochDay = it.startTime.toLocalDate().toEpochDay(),
                        steps = (it.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt(),
                        distanceM = it.result[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0,
                        kcal = if (active > 0) active else total,
                    )
                )
            }
            a = b
            done++
            onProgress((done.toFloat() / chunks).coerceAtMost(1f))
        }
        return DailyRead(out, failed)
    }

    // ---- Sleep, heart, body ----

    private suspend fun <T : Record> records(
        type: KClass<T>, fromMs: Long, toMs: Long, extract: (T) -> TimedValue?,
    ): List<TimedValue> {
        val out = ArrayList<TimedValue>()
        var token: String? = null
        do {
            val res = client.readRecords(
                ReadRecordsRequest(recordType = type, timeRangeFilter = range(fromMs, toMs), pageSize = 1000, pageToken = token)
            )
            for (r in res.records) extract(r)?.let { out.add(it) }
            token = res.pageToken
        } while (!token.isNullOrEmpty())
        return out.sortedBy { it.time }
    }

    private suspend fun sleepNights(fromMs: Long, toMs: Long): List<SleepNight> {
        val zone = ZoneId.systemDefault()
        val parts = ArrayList<SleepNight>()
        var token: String? = null
        do {
            val res = client.readRecords(
                ReadRecordsRequest(recordType = SleepSessionRecord::class, timeRangeFilter = range(fromMs, toMs), pageSize = 200, pageToken = token)
            )
            for (r in res.records) {
                var deep = 0L
                var rem = 0L
                var light = 0L
                var awake = 0L
                for (s in r.stages) {
                    val m = Duration.between(s.startTime, s.endTime).toMinutes()
                    when (s.stage) {
                        SleepSessionRecord.STAGE_TYPE_DEEP -> deep += m
                        SleepSessionRecord.STAGE_TYPE_REM -> rem += m
                        SleepSessionRecord.STAGE_TYPE_LIGHT -> light += m
                        1, 7 -> awake += m // awake, awake in bed
                        else -> {}
                    }
                }
                val total = Duration.between(r.startTime, r.endTime).toMinutes()
                val asleep = if (deep + rem + light > 0) deep + rem + light else (total - awake).coerceAtLeast(0)
                parts.add(SleepNight(r.endTime.toEpochMilli(), asleep, deep, rem, light, awake))
            }
            token = res.pageToken
        } while (!token.isNullOrEmpty())
        // One entry per wake-up day (a nap is added to that day)
        return parts.groupBy { Instant.ofEpochMilli(it.endMs).atZone(zone).toLocalDate() }
            .map { (_, l) ->
                SleepNight(
                    endMs = l.maxOf { it.endMs },
                    totalMin = l.sumOf { it.totalMin },
                    deepMin = l.sumOf { it.deepMin },
                    remMin = l.sumOf { it.remMin },
                    lightMin = l.sumOf { it.lightMin },
                    awakeMin = l.sumOf { it.awakeMin },
                )
            }
            .sortedBy { it.endMs }
    }

    /**
     * Sleep, heart and body since [sinceMs] (null = everything). Each part fails alone and is then null,
     * so that the caller keeps what it already had. Types without permission are not asked.
     */
    suspend fun metrics(granted: Set<String>, sinceMs: Long?): BodyRead {
        val now = System.currentTimeMillis()
        // Start at midnight: a day is always read whole, never half old / half new
        val zone = ZoneId.systemDefault()
        val first = sinceMs ?: firstDataMs()
        val start = clampStart(Instant.ofEpochMilli(first).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli())
        fun allowed(m: Metric) = HealthPermissions.of(m) in granted

        suspend fun <T> part(m: Metric, block: suspend () -> T): T? =
            if (!allowed(m)) null else withTimeoutOrNull(90_000) { safe { block() } }

        // A night that started before midnight still belongs to the day it ends
        val sleep = part(Metric.Sleep) { sleepNights(start - 86_400_000L, now).filter { it.endMs >= start } }
        val rhr = part(Metric.RestingHr) { records(RestingHeartRateRecord::class, start, now) { TimedValue(it.time.toEpochMilli(), it.beatsPerMinute.toDouble()) } }
        val weight = part(Metric.Weight) { records(WeightRecord::class, start, now) { TimedValue(it.time.toEpochMilli(), it.weight.inKilograms) } }
        val hrv = part(Metric.Hrv) { records(HeartRateVariabilityRmssdRecord::class, start, now) { TimedValue(it.time.toEpochMilli(), it.heartRateVariabilityMillis) } }
        val spo2 = part(Metric.Spo2) { records(OxygenSaturationRecord::class, start, now) { TimedValue(it.time.toEpochMilli(), it.percentage.value) } }
        val vo2 = part(Metric.Vo2) { records(Vo2MaxRecord::class, start, now) { TimedValue(it.time.toEpochMilli(), it.vo2MillilitersPerMinuteKilogram) } }
        val hrDays = if (!allowed(Metric.HeartRate)) null else heartDays(start, now)

        val extra = HashMap<String, List<DayPoint>>()
        for (r in RecordReaders) part(r.metric) { dayPoints(r, start, now) }?.let { extra[r.metric.id] = it }
        for (r in SumReaders) part(r.metric) { dayTotals(r, start, now) }?.let { extra[r.metric.id] = it }

        return BodyRead(sleep, rhr, weight, hrv, spo2, vo2, hrDays, extra)
    }

    /** Daily average / min / max heart rate, or null if a part could not be read. */
    private suspend fun heartDays(startMs: Long, endMs: Long): List<HrDay>? {
        val out = ArrayList<HrDay>()
        for ((a, b) in chunks(startMs, endMs)) {
            val res = withTimeoutOrNull(25_000) {
                safe {
                    client.aggregateGroupByPeriod(
                        AggregateGroupByPeriodRequest(
                            metrics = setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX),
                            timeRangeFilter = TimeRangeFilter.between(a, b),
                            timeRangeSlicer = Period.ofDays(1),
                        )
                    )
                }
            } ?: return null
            res.forEach { g ->
                val avg = g.result[HeartRateRecord.BPM_AVG] ?: return@forEach
                out.add(
                    HrDay(
                        g.startTime.toLocalDate().toEpochDay(), avg.toInt(),
                        (g.result[HeartRateRecord.BPM_MIN] ?: 0L).toInt(),
                        (g.result[HeartRateRecord.BPM_MAX] ?: 0L).toInt(),
                    )
                )
            }
        }
        return out
    }

    /** Whole days between two instants, cut in pieces of 120 days (Health Connect refuses very long requests). */
    private fun chunks(startMs: Long, endMs: Long): List<Pair<LocalDateTime, LocalDateTime>> {
        val zone = ZoneId.systemDefault()
        var a = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMs), zone).toLocalDate().atStartOfDay()
        val to = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMs), zone).toLocalDate().plusDays(1).atStartOfDay()
        val out = ArrayList<Pair<LocalDateTime, LocalDateTime>>()
        while (a.isBefore(to)) {
            val next = a.plusDays(120)
            val b = if (next.isBefore(to)) next else to
            out.add(a to b)
            a = b
        }
        return out
    }

    private suspend fun <T : Record> dayPoints(r: RecordReader<T>, fromMs: Long, toMs: Long): List<DayPoint> {
        val zone = ZoneId.systemDefault()
        val readings = ArrayList<Reading>()
        var token: String? = null
        do {
            val res = client.readRecords(
                ReadRecordsRequest(recordType = r.type, timeRangeFilter = range(fromMs, toMs), pageSize = 1000, pageToken = token)
            )
            for (rec in res.records) readings.addAll(r.extract(rec))
            token = res.pageToken
        } while (!token.isNullOrEmpty())
        val pressure = readings.groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate().toEpochDay() }
        return byDay(readings.map { TimedValue(it.time, it.value) }, r.metric.agg, zone).map { p ->
            val second = pressure[p.epochDay].orEmpty().map { it.value2 }
            if (r.metric == Metric.BloodPressure && second.isNotEmpty()) p.copy(value2 = second.average()) else p
        }
    }

    private suspend fun dayTotals(r: SumReader, fromMs: Long, toMs: Long): List<DayPoint> {
        val out = ArrayList<DayPoint>()
        for ((a, b) in chunks(fromMs, toMs)) {
            client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(r.aggregate),
                    timeRangeFilter = TimeRangeFilter.between(a, b),
                    timeRangeSlicer = Period.ofDays(1),
                )
            ).forEach { g ->
                val v = r.value(g.result) ?: return@forEach
                if (v > 0) out.add(DayPoint(g.startTime.toLocalDate().toEpochDay(), v))
            }
        }
        return out
    }

    // ---- Cadence during a workout ----

    suspend fun cadence(startMs: Long, endMs: Long, source: String, bike: Boolean): List<TimedValue> =
        if (bike) series(CyclingPedalingCadenceRecord::class, startMs, endMs, source) { cadenceOf(it) }
        else series(StepsCadenceRecord::class, startMs, endMs, source) { cadenceOf(it) }

    /** Last known height in cm, or 0. */
    suspend fun heightCm(): Int = safe {
        client.readRecords(
            ReadRecordsRequest(HeightRecord::class, TimeRangeFilter.before(Instant.now()), ascendingOrder = false, pageSize = 1)
        ).records.firstOrNull()?.height?.inMeters?.times(100.0)?.toInt()
    } ?: 0
}
