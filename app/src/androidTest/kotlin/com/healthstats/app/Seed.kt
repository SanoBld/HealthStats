package com.healthstats.app

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.*
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

/** Writes about six weeks of realistic data into the Health Connect of the test device. */
object Seed {
    private fun meta() = Metadata.autoRecorded(Device(type = Device.TYPE_WATCH))

    suspend fun write(context: Context) {
        val client = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = ZonedDateTime.now(zone).toLocalDate()
        val records = ArrayList<Record>()

        fun offset(i: Instant) = zone.rules.getOffset(i)

        for (back in 0..45) {
            val date = today.minusDays(back.toLong())
            fun at(h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()
            fun past(i: Instant) = i.isBefore(now)

            // Night ending this morning
            val bed = date.minusDays(1).atTime(23, (back * 7) % 50).atZone(zone).toInstant()
            val wake = at(6, 30 + back % 25)
            if (past(wake)) {
                fun stage(from: Long, to: Long, type: Int) = SleepSessionRecord.Stage(bed.plusSeconds(from * 60), bed.plusSeconds(to * 60), type)
                records += SleepSessionRecord(
                    startTime = bed, startZoneOffset = offset(bed), endTime = wake, endZoneOffset = offset(wake), metadata = meta(),
                    stages = listOf(
                        stage(0, 120, SleepSessionRecord.STAGE_TYPE_LIGHT), stage(120, 200, SleepSessionRecord.STAGE_TYPE_DEEP),
                        stage(200, 290, SleepSessionRecord.STAGE_TYPE_REM), stage(290, 300, SleepSessionRecord.STAGE_TYPE_AWAKE),
                        stage(300, 390, SleepSessionRecord.STAGE_TYPE_LIGHT),
                    ),
                )
            }
            val morning = at(7, 0)
            if (past(morning)) {
                records += RestingHeartRateRecord(morning, offset(morning), (56 + back % 6).toLong(), meta())
                records += HeartRateVariabilityRmssdRecord(morning, offset(morning), 45.0 + back % 12, meta())
                records += OxygenSaturationRecord(morning, offset(morning), Percentage(96.0 + back % 3), meta())
                records += RespiratoryRateRecord(morning, offset(morning), 14.0 + back % 3, meta())
                records += BloodPressureRecord(morning, offset(morning), meta(), Pressure.millimetersOfMercury(118.0 + back % 7), Pressure.millimetersOfMercury(76.0 + back % 4))
                records += BloodGlucoseRecord(morning, offset(morning), meta(), BloodGlucose.millimolesPerLiter(5.0 + (back % 5) * 0.1))
                records += BodyTemperatureRecord(morning, offset(morning), meta(), Temperature.celsius(36.6 + (back % 4) * 0.1))
                if (back % 3 == 0) {
                    records += WeightRecord(morning, offset(morning), Mass.kilograms(72.0 + back * 0.05), meta())
                    records += BodyFatRecord(morning, offset(morning), Percentage(17.5 + back * 0.02), meta())
                    records += Vo2MaxRecord(morning, offset(morning), meta(), 47.0 + (back % 4) * 0.3)
                }
            }
            // Steps, distance, energy over the day
            for (h in listOf(8, 12, 17)) {
                val s = at(h)
                val e = at(h, 45)
                if (!past(e)) continue
                val steps = 1800L + (back * 331 + h * 97) % 1900
                records += StepsRecord(s, offset(s), e, offset(e), steps, meta())
                records += DistanceRecord(s, offset(s), e, offset(e), Length.meters(steps * 0.74), meta())
                records += ActiveCaloriesBurnedRecord(s, offset(s), e, offset(e), Energy.kilocalories(steps * 0.04), meta())
                records += HeartRateRecord(s, offset(s), e, offset(e), (0..8).map { HeartRateRecord.Sample(s.plusSeconds(it * 300L), (70 + (it * 7 + back) % 35).toLong()) }, meta())
                records += FloorsClimbedRecord(s, offset(s), e, offset(e), (2 + back % 4).toDouble(), meta())
            }
            val lunch = at(12, 50)
            val lunchEnd = at(13, 20)
            if (past(lunchEnd)) {
                records += HydrationRecord(lunch, offset(lunch), lunchEnd, offset(lunchEnd), Volume.liters(0.5 + (back % 3) * 0.25), meta())
                records += NutritionRecord(
                    startTime = lunch, startZoneOffset = offset(lunch), endTime = lunchEnd, endZoneOffset = offset(lunchEnd), metadata = meta(),
                    energy = Energy.kilocalories(700.0 + back % 200), protein = Mass.grams(32.0), totalCarbohydrate = Mass.grams(80.0), totalFat = Mass.grams(22.0),
                )
            }
            if (back in 3..7 && past(morning)) records += MenstruationFlowRecord(morning, offset(morning), meta(), MenstruationFlowRecord.FLOW_MEDIUM)
        }

        // Workouts: a run with its GPS route every few days (a loop in Lyon), a ride and a strength session
        for (back in listOf(1, 4, 8, 12, 19, 26, 33)) {
            val start = today.minusDays(back.toLong()).atTime(18, 0).atZone(zone).toInstant()
            val end = start.plusSeconds(32 * 60)
            val points = (0..190).map { i ->
                val a = i / 190.0 * 2 * Math.PI
                ExerciseRoute.Location(
                    time = start.plusSeconds(i * 10L),
                    latitude = 45.7772 + 0.0068 * sin(a) + 0.0012 * sin(3 * a),
                    longitude = 4.8553 + 0.0100 * cos(a),
                    altitude = Length.meters(170.0 + 12 * sin(2 * a)),
                )
            }
            records += ExerciseSessionRecord(
                startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end), metadata = meta(),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, title = if (back == 1) "Footing au parc" else null,
                exerciseRoute = ExerciseRoute(points),
            )
            records += StepsRecord(start, offset(start), end, offset(end), 5200, meta())
            records += DistanceRecord(start, offset(start), end, offset(end), Length.meters(5200.0), meta())
            records += ActiveCaloriesBurnedRecord(start, offset(start), end, offset(end), Energy.kilocalories(390.0), meta())
            records += HeartRateRecord(start, offset(start), end, offset(end), (0..190).map { HeartRateRecord.Sample(start.plusSeconds(it * 10L), (125 + (35 * sin(it / 30.0)).toInt() + it % 5).toLong()) }, meta())
            records += SpeedRecord(start, offset(start), end, offset(end), (0..95).map { SpeedRecord.Sample(start.plusSeconds(it * 20L), Velocity.metersPerSecond(2.7 + 0.5 * sin(it / 9.0))) }, meta())
        }
        for (back in listOf(2, 9, 16)) {
            val start = today.minusDays(back.toLong()).atTime(19, 30).atZone(zone).toInstant()
            val end = start.plusSeconds(50 * 60)
            records += ExerciseSessionRecord(
                startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end), metadata = meta(),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            )
        }
        records.chunked(500).forEach { client.insertRecords(it) }
    }
}
