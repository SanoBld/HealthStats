package com.healthstats.app.ui.navigation

import android.net.Uri

object Routes {
    const val Onboarding = "onboarding"
    const val Home = "home"
    const val Activities = "activities"
    const val Charts = "charts"
    const val Settings = "settings"
    const val SettingsCat = "settings/{cat}"
    const val Sync = "sync"
    const val Metric = "metric/{kind}"
    const val Detail = "workout/{id}"
    const val Sport = "sport/{type}"

    fun settingsCat(cat: String) = "settings/$cat"

    fun metric(kind: String) = "metric/$kind"

    fun sport(type: Int) = "sport/$type"

    fun detail(id: String) = "workout/" + Uri.encode(id)
}
