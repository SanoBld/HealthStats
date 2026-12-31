package com.healthstats.app.data.health

import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import com.healthstats.app.data.model.Metric
import kotlin.reflect.KClass

/**
 * Everything the app asks for. IMPORTANT: every permission here must also be in AndroidManifest.xml,
 * otherwise Android silently refuses to show the request (= no data, endless loading).
 * GPS routes are not in this list: Android asks for them one route at a time (see ExerciseRouteRequestContract).
 */
object HealthPermissions {
    const val HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"
    const val BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

    private fun read(type: KClass<out Record>) = HealthPermission.getReadPermission(type)

    val EXERCISE: String = read(ExerciseSessionRecord::class)
    val STEPS: String = read(StepsRecord::class)

    /** The record behind each metric (metrics computed by the app have none). */
    private val records: Map<Metric, KClass<out Record>> = mapOf(
        Metric.Steps to StepsRecord::class,
        Metric.Distance to DistanceRecord::class,
        Metric.Calories to ActiveCaloriesBurnedRecord::class,
        Metric.ExerciseMinutes to ExerciseSessionRecord::class,
        Metric.Floors to FloorsClimbedRecord::class,
        Metric.Elevation to ElevationGainedRecord::class,
        Metric.Wheelchair to WheelchairPushesRecord::class,
        Metric.Vo2 to Vo2MaxRecord::class,
        Metric.HeartRate to HeartRateRecord::class,
        Metric.RestingHr to RestingHeartRateRecord::class,
        Metric.Hrv to HeartRateVariabilityRmssdRecord::class,
        Metric.BloodPressure to BloodPressureRecord::class,
        Metric.Weight to WeightRecord::class,
        Metric.Height to HeightRecord::class,
        Metric.BodyFat to BodyFatRecord::class,
        Metric.LeanMass to LeanBodyMassRecord::class,
        Metric.BoneMass to BoneMassRecord::class,
        Metric.BodyWater to BodyWaterMassRecord::class,
        Metric.Bmr to BasalMetabolicRateRecord::class,
        Metric.Sleep to SleepSessionRecord::class,
        Metric.Spo2 to OxygenSaturationRecord::class,
        Metric.Respiratory to RespiratoryRateRecord::class,
        Metric.Glucose to BloodGlucoseRecord::class,
        Metric.BodyTemp to BodyTemperatureRecord::class,
        Metric.BasalTemp to BasalBodyTemperatureRecord::class,
        Metric.SkinTemp to SkinTemperatureRecord::class,
        Metric.Hydration to HydrationRecord::class,
        Metric.EnergyIn to NutritionRecord::class,
        Metric.Protein to NutritionRecord::class,
        Metric.Carbs to NutritionRecord::class,
        Metric.Fat to NutritionRecord::class,
        Metric.Sugar to NutritionRecord::class,
        Metric.Fiber to NutritionRecord::class,
        Metric.Caffeine to NutritionRecord::class,
        Metric.Sodium to NutritionRecord::class,
        Metric.Menstruation to MenstruationFlowRecord::class,
        Metric.Ovulation to OvulationTestRecord::class,
        Metric.CervicalMucus to CervicalMucusRecord::class,
        Metric.Spotting to IntermenstrualBleedingRecord::class,
        Metric.SexualActivity to SexualActivityRecord::class,
    )

    fun of(metric: Metric): String? = records[metric]?.let { read(it) }

    /** Data used only inside a workout page. */
    private val workoutExtras = listOf(
        read(SpeedRecord::class), read(PowerRecord::class),
        read(StepsCadenceRecord::class), read(CyclingPedalingCadenceRecord::class),
        read(TotalCaloriesBurnedRecord::class), read(MenstruationPeriodRecord::class),
    )

    val ALL: Set<String> = records.values.map { read(it) }.toSet() + workoutExtras + HISTORY

    /** Use with rememberLauncherForActivityResult: input = permissions to ask, output = permissions granted. */
    fun contract() = PermissionController.createRequestPermissionResultContract()
}
