package com.healthstats.app.data.model

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.healthstats.app.R
import kotlinx.serialization.Serializable

/** Families of the Browse page, in the order they are shown. */
enum class Category(@StringRes val label: Int, val icon: ImageVector, val color: Color) {
    Activity(R.string.cat_activity, Icons.Rounded.LocalFireDepartment, Color(0xFFFF6D00)),
    Heart(R.string.cat_heart, Icons.Rounded.Favorite, Color(0xFFFF2D55)),
    Body(R.string.cat_body, Icons.Rounded.AccessibilityNew, Color(0xFFAF52DE)),
    Sleep(R.string.cat_sleep, Icons.Rounded.Bedtime, Color(0xFF5E5CE6)),
    Vitals(R.string.cat_vitals, Icons.Rounded.MonitorHeart, Color(0xFF00ACC1)),
    Nutrition(R.string.cat_nutrition, Icons.Rounded.Restaurant, Color(0xFF34C759)),
    Cycle(R.string.cat_cycle, Icons.Rounded.WaterDrop, Color(0xFFE91E63)),
}

/** How the values of one day are summed up, and how the chart draws them. */
enum class Agg { Sum, Average, Last, Events }

/**
 * Every kind of data the app can show. [id] is saved in the cache and in the favorites: never rename one.
 * Values are stored in one base unit ([unit]); [decimals] is for display only.
 */
enum class Metric(
    val id: String,
    val category: Category,
    @StringRes val label: Int,
    val unit: String,
    val agg: Agg,
    val icon: ImageVector,
    val decimals: Int = 0,
) {
    Steps("steps", Category.Activity, R.string.m_steps, "", Agg.Sum, Icons.Rounded.DirectionsWalk),
    Distance("distance", Category.Activity, R.string.m_distance, "km", Agg.Sum, Icons.Rounded.Route, 2),
    Calories("kcal", Category.Activity, R.string.m_kcal, "kcal", Agg.Sum, Icons.Rounded.LocalFireDepartment),
    ExerciseMinutes("exercise_min", Category.Activity, R.string.m_exercise_min, "min", Agg.Sum, Icons.Rounded.Timer),
    Floors("floors", Category.Activity, R.string.m_floors, "", Agg.Sum, Icons.Rounded.Stairs),
    Elevation("elevation", Category.Activity, R.string.m_elevation, "m", Agg.Sum, Icons.Rounded.Terrain),
    Wheelchair("wheelchair", Category.Activity, R.string.m_wheelchair, "", Agg.Sum, Icons.Rounded.Accessible),
    Vo2("vo2", Category.Activity, R.string.m_vo2, "ml/kg/min", Agg.Average, Icons.Rounded.Speed, 1),

    HeartRate("heart_rate", Category.Heart, R.string.m_heart_rate, "bpm", Agg.Average, Icons.Rounded.Favorite),
    RestingHr("resting_hr", Category.Heart, R.string.m_resting_hr, "bpm", Agg.Average, Icons.Rounded.MonitorHeart),
    Hrv("hrv", Category.Heart, R.string.m_hrv, "ms", Agg.Average, Icons.Rounded.Timeline),
    BloodPressure("blood_pressure", Category.Heart, R.string.m_blood_pressure, "mmHg", Agg.Average, Icons.Rounded.Bloodtype),

    Weight("weight", Category.Body, R.string.m_weight, "kg", Agg.Last, Icons.Rounded.MonitorWeight, 1),
    Bmi("bmi", Category.Body, R.string.m_bmi, "", Agg.Last, Icons.Rounded.Calculate, 1),
    Height("height", Category.Body, R.string.m_height, "cm", Agg.Last, Icons.Rounded.Height),
    BodyFat("body_fat", Category.Body, R.string.m_body_fat, "%", Agg.Last, Icons.Rounded.Percent, 1),
    LeanMass("lean_mass", Category.Body, R.string.m_lean_mass, "kg", Agg.Last, Icons.Rounded.FitnessCenter, 1),
    BoneMass("bone_mass", Category.Body, R.string.m_bone_mass, "kg", Agg.Last, Icons.Rounded.AccessibilityNew, 1),
    BodyWater("body_water", Category.Body, R.string.m_body_water, "kg", Agg.Last, Icons.Rounded.Water, 1),
    Bmr("bmr", Category.Body, R.string.m_bmr, "kcal", Agg.Last, Icons.Rounded.Bolt),

    Sleep("sleep", Category.Sleep, R.string.m_sleep, "h", Agg.Sum, Icons.Rounded.Bedtime),

    Spo2("spo2", Category.Vitals, R.string.m_spo2, "%", Agg.Average, Icons.Rounded.Air),
    Respiratory("respiratory", Category.Vitals, R.string.m_respiratory, "/min", Agg.Average, Icons.Rounded.Air, 1),
    Glucose("glucose", Category.Vitals, R.string.m_glucose, "mmol/L", Agg.Average, Icons.Rounded.Opacity, 1),
    BodyTemp("body_temp", Category.Vitals, R.string.m_body_temp, "°C", Agg.Average, Icons.Rounded.Thermostat, 1),
    BasalTemp("basal_temp", Category.Vitals, R.string.m_basal_temp, "°C", Agg.Average, Icons.Rounded.DeviceThermostat, 2),
    SkinTemp("skin_temp", Category.Vitals, R.string.m_skin_temp, "°C", Agg.Average, Icons.Rounded.Thermostat, 2),

    Hydration("hydration", Category.Nutrition, R.string.m_hydration, "L", Agg.Sum, Icons.Rounded.LocalDrink, 2),
    EnergyIn("energy_in", Category.Nutrition, R.string.m_energy_in, "kcal", Agg.Sum, Icons.Rounded.Restaurant),
    Protein("protein", Category.Nutrition, R.string.m_protein, "g", Agg.Sum, Icons.Rounded.Egg),
    Carbs("carbs", Category.Nutrition, R.string.m_carbs, "g", Agg.Sum, Icons.Rounded.BakeryDining),
    Fat("fat", Category.Nutrition, R.string.m_fat, "g", Agg.Sum, Icons.Rounded.Opacity),
    Sugar("sugar", Category.Nutrition, R.string.m_sugar, "g", Agg.Sum, Icons.Rounded.Cookie),
    Fiber("fiber", Category.Nutrition, R.string.m_fiber, "g", Agg.Sum, Icons.Rounded.Grass),
    Caffeine("caffeine", Category.Nutrition, R.string.m_caffeine, "mg", Agg.Sum, Icons.Rounded.Coffee),
    Sodium("sodium", Category.Nutrition, R.string.m_sodium, "mg", Agg.Sum, Icons.Rounded.Grain),

    Menstruation("menstruation", Category.Cycle, R.string.m_menstruation, "", Agg.Events, Icons.Rounded.WaterDrop),
    Ovulation("ovulation", Category.Cycle, R.string.m_ovulation, "", Agg.Events, Icons.Rounded.Egg),
    CervicalMucus("cervical_mucus", Category.Cycle, R.string.m_cervical_mucus, "", Agg.Events, Icons.Rounded.Water),
    Spotting("spotting", Category.Cycle, R.string.m_spotting, "", Agg.Events, Icons.Rounded.Opacity),
    SexualActivity("sexual_activity", Category.Cycle, R.string.m_sexual_activity, "", Agg.Events, Icons.Rounded.FavoriteBorder);

    val color: Color get() = category.color

    companion object {
        private val byId = entries.associateBy { it.id }
        fun of(id: String?): Metric? = byId[id]
    }
}

/**
 * One day of one metric. [value] is what the day is worth (sum, average or last reading, see [Agg]);
 * [min] / [max] are the extremes of the day, [value2] the diastolic pressure.
 */
@Serializable
data class DayPoint(
    val epochDay: Long,
    val value: Double,
    val min: Double = value,
    val max: Double = value,
    val count: Int = 1,
    val value2: Double = 0.0,
)
