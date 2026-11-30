package com.healthstats.app.data.model

import androidx.annotation.StringRes
import com.healthstats.app.R

/** What the charts screen can draw. */
enum class ChartMetric(@StringRes val label: Int) {
    Steps(R.string.charts_steps),
    Kcal(R.string.charts_kcal),
    Distance(R.string.charts_distance),
    Workouts(R.string.charts_workouts),
    Heart(R.string.charts_hr),
}

/** What the detail page (opened from a Home card) can show. */
enum class DetailKind(@StringRes val label: Int) {
    Steps(R.string.charts_steps),
    Sleep(R.string.sleep_title),
    RestingHr(R.string.home_resting_hr),
    Hrv(R.string.hrv_title),
    Weight(R.string.weight_title),
    Spo2(R.string.spo2_title),
    Vo2(R.string.vo2_title),
}
