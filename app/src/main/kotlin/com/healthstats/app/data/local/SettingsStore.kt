package com.healthstats.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val onboarded: Boolean = false,
    val name: String = "",
    val heightCm: Int = 0,
    val birthDate: String = "", // yyyy-MM-dd or empty
    val stepGoal: Int = 8000,
    val weeklyGoal: Int = 4,
    val theme: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val sportColors: Boolean = true,
    val pureBlack: Boolean = false, // dark theme with real black (AMOLED)
    val haptics: Boolean = true,
    val accentSeed: Int = 0xFFC00040.toInt(), // accent color used when wallpaper colors are off
    val paletteStyle: Int = 0,                // index of the palette style
    val contrast: Int = 0,                    // 0 standard, 1 medium, 2 high
    val chartThemed: Boolean = false,         // charts use the app colors (only shades differ)
    val chartSmooth: Boolean = true,          // smooth curves, no sharp spikes
    val chartPeriod: Int = 30,                // default period of the charts (0 = all)
    val homeHidden: String = "", // ids of hidden home cards, comma separated
    val intervalsId: String = "0",
    val intervalsKey: String = "",
)

class SettingsStore(private val ctx: Context) {

    object Keys {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val NAME = stringPreferencesKey("name")
        val HEIGHT = intPreferencesKey("height_cm")
        val BIRTH = stringPreferencesKey("birth_date")
        val STEP_GOAL = intPreferencesKey("step_goal")
        val WEEKLY_GOAL = intPreferencesKey("weekly_goal")
        val THEME = intPreferencesKey("theme")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val SPORT_COLORS = booleanPreferencesKey("sport_colors")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val HAPTICS = booleanPreferencesKey("haptics")
        val ACCENT = intPreferencesKey("accent_seed")
        val PALETTE = intPreferencesKey("palette_style")
        val CONTRAST = intPreferencesKey("contrast")
        val CHART_THEMED = booleanPreferencesKey("chart_themed")
        val CHART_SMOOTH = booleanPreferencesKey("chart_smooth")
        val CHART_PERIOD = intPreferencesKey("chart_period")
        val HOME_HIDDEN = stringPreferencesKey("home_hidden")
        val INTERVALS_ID = stringPreferencesKey("intervals_id")
        val INTERVALS_KEY = stringPreferencesKey("intervals_key")
    }

    val flow: Flow<AppSettings> = ctx.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            val d = AppSettings()
            AppSettings(
                onboarded = p[Keys.ONBOARDED] ?: d.onboarded,
                name = p[Keys.NAME] ?: d.name,
                heightCm = p[Keys.HEIGHT] ?: d.heightCm,
                birthDate = p[Keys.BIRTH] ?: d.birthDate,
                stepGoal = p[Keys.STEP_GOAL] ?: d.stepGoal,
                weeklyGoal = p[Keys.WEEKLY_GOAL] ?: d.weeklyGoal,
                theme = ThemeMode.entries.getOrElse(p[Keys.THEME] ?: 0) { ThemeMode.System },
                dynamicColor = p[Keys.DYNAMIC] ?: d.dynamicColor,
                sportColors = p[Keys.SPORT_COLORS] ?: d.sportColors,
                pureBlack = p[Keys.PURE_BLACK] ?: d.pureBlack,
                haptics = p[Keys.HAPTICS] ?: d.haptics,
                accentSeed = p[Keys.ACCENT] ?: d.accentSeed,
                paletteStyle = p[Keys.PALETTE] ?: d.paletteStyle,
                contrast = p[Keys.CONTRAST] ?: d.contrast,
                chartThemed = p[Keys.CHART_THEMED] ?: d.chartThemed,
                chartSmooth = p[Keys.CHART_SMOOTH] ?: d.chartSmooth,
                chartPeriod = p[Keys.CHART_PERIOD] ?: d.chartPeriod,
                homeHidden = p[Keys.HOME_HIDDEN] ?: d.homeHidden,
                intervalsId = p[Keys.INTERVALS_ID] ?: d.intervalsId,
                intervalsKey = p[Keys.INTERVALS_KEY] ?: d.intervalsKey,
            )
        }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        ctx.dataStore.edit { it[key] = value }
    }
}
