package com.healthstats.app.data.health

import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.*
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.TimedValue
import kotlin.reflect.KClass

/** One reading with a possible second value (diastolic pressure). */
class Reading(val time: Long, val value: Double, val value2: Double = 0.0)

/** A metric read record by record, then grouped by day by the app. */
class RecordReader<T : Record>(val metric: Metric, val type: KClass<T>, val extract: (T) -> List<Reading>)

/**
 * A metric added up by Health Connect itself: several apps writing the same data (phone + watch)
 * are then not counted twice.
 */
class SumReader(val metric: Metric, val aggregate: AggregateMetric<Any>, val value: (AggregationResult) -> Double?)

private fun <T : Record> reader(metric: Metric, type: KClass<T>, extract: (T) -> List<Reading>) = RecordReader(metric, type, extract)

private fun one(time: java.time.Instant, value: Double, value2: Double = 0.0) = listOf(Reading(time.toEpochMilli(), value, value2))

val RecordReaders: List<RecordReader<*>> = listOf(
    reader(Metric.Height, HeightRecord::class) { one(it.time, it.height.inMeters * 100) },
    reader(Metric.BodyFat, BodyFatRecord::class) { one(it.time, it.percentage.value) },
    reader(Metric.LeanMass, LeanBodyMassRecord::class) { one(it.time, it.mass.inKilograms) },
    reader(Metric.BoneMass, BoneMassRecord::class) { one(it.time, it.mass.inKilograms) },
    reader(Metric.BodyWater, BodyWaterMassRecord::class) { one(it.time, it.mass.inKilograms) },
    reader(Metric.Bmr, BasalMetabolicRateRecord::class) { one(it.time, it.basalMetabolicRate.inKilocaloriesPerDay) },
    reader(Metric.BloodPressure, BloodPressureRecord::class) {
        one(it.time, it.systolic.inMillimetersOfMercury, it.diastolic.inMillimetersOfMercury)
    },
    reader(Metric.Respiratory, RespiratoryRateRecord::class) { one(it.time, it.rate) },
    reader(Metric.Glucose, BloodGlucoseRecord::class) { one(it.time, it.level.inMillimolesPerLiter) },
    reader(Metric.BodyTemp, BodyTemperatureRecord::class) { one(it.time, it.temperature.inCelsius) },
    reader(Metric.BasalTemp, BasalBodyTemperatureRecord::class) { one(it.time, it.temperature.inCelsius) },
    // Skin temperature is a difference from the person's own baseline
    reader(Metric.SkinTemp, SkinTemperatureRecord::class) { r -> r.deltas.map { Reading(it.time.toEpochMilli(), it.delta.inCelsius) } },
    reader(Metric.Menstruation, MenstruationFlowRecord::class) { one(it.time, 1.0) },
    reader(Metric.Ovulation, OvulationTestRecord::class) { one(it.time, 1.0) },
    reader(Metric.CervicalMucus, CervicalMucusRecord::class) { one(it.time, 1.0) },
    reader(Metric.Spotting, IntermenstrualBleedingRecord::class) { one(it.time, 1.0) },
    reader(Metric.SexualActivity, SexualActivityRecord::class) { one(it.time, 1.0) },
)

@Suppress("UNCHECKED_CAST")
private fun <T : Any> sum(metric: Metric, aggregate: AggregateMetric<T>, value: (T) -> Double) = SumReader(
    metric,
    aggregate as AggregateMetric<Any>,
) { result -> result[aggregate]?.let(value) }

val SumReaders: List<SumReader> = listOf(
    sum(Metric.Floors, FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL) { it },
    sum(Metric.Elevation, ElevationGainedRecord.ELEVATION_GAINED_TOTAL) { it.inMeters },
    sum(Metric.Wheelchair, WheelchairPushesRecord.COUNT_TOTAL) { it.toDouble() },
    sum(Metric.Hydration, HydrationRecord.VOLUME_TOTAL) { it.inLiters },
    sum(Metric.EnergyIn, NutritionRecord.ENERGY_TOTAL) { it.inKilocalories },
    sum(Metric.Protein, NutritionRecord.PROTEIN_TOTAL) { it.inGrams },
    sum(Metric.Carbs, NutritionRecord.TOTAL_CARBOHYDRATE_TOTAL) { it.inGrams },
    sum(Metric.Fat, NutritionRecord.TOTAL_FAT_TOTAL) { it.inGrams },
    sum(Metric.Sugar, NutritionRecord.SUGAR_TOTAL) { it.inGrams },
    sum(Metric.Fiber, NutritionRecord.DIETARY_FIBER_TOTAL) { it.inGrams },
    sum(Metric.Caffeine, NutritionRecord.CAFFEINE_TOTAL) { it.inMilligrams },
    sum(Metric.Sodium, NutritionRecord.SODIUM_TOTAL) { it.inMilligrams },
)

/** Speed, power or cadence samples of a workout. */
fun cadenceOf(r: StepsCadenceRecord) = r.samples.map { TimedValue(it.time.toEpochMilli(), it.rate) }
fun cadenceOf(r: CyclingPedalingCadenceRecord) = r.samples.map { TimedValue(it.time.toEpochMilli(), it.revolutionsPerMinute) }
