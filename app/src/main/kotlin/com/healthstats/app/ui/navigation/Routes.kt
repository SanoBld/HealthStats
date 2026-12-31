package com.healthstats.app.ui.navigation

import android.net.Uri

object Routes {
    const val Onboarding = "onboarding"
    const val Main = "main"
    const val Settings = "settings_page"
    const val SettingsCat = "settings/{cat}"
    const val Sync = "sync"
    const val Metric = "metric/{id}"
    const val Detail = "workout/{id}"
    const val Sport = "sport/{type}"

    fun settingsCat(cat: String) = "settings/$cat"

    fun metric(id: String) = "metric/$id"

    fun sport(type: Int) = "sport/$type"

    fun detail(id: String) = "workout/" + Uri.encode(id)
}
