package com.healthstats.app.ui.screens.settings

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.healthstats.app.BuildConfig
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthPermissions
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.local.SettingsStore.Keys
import com.healthstats.app.data.local.ThemeMode
import com.healthstats.app.ui.components.AppScreen
import com.healthstats.app.ui.components.BigPillButton
import com.healthstats.app.ui.components.ConnectedButtonGroup
import com.healthstats.app.ui.components.DateField
import com.healthstats.app.ui.components.ExpressiveSwitch
import com.healthstats.app.ui.components.SyncAction
import com.healthstats.app.ui.components.rememberHaptics
import com.healthstats.app.ui.theme.groupedShape
import com.healthstats.app.ui.theme.strongTitleMedium
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.openHealthConnect
import com.healthstats.app.util.openLanguageSettings
import com.healthstats.app.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private typealias Item = @Composable () -> Unit

/** A titled group of settings: every row is its own rounded card, joined like a list (Material 3 Expressive). */
@Composable
private fun Group(title: String, icon: ImageVector, items: List<Item>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            Text(title, style = MaterialTheme.typography.strongTitleMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items.forEachIndexed { i, item ->
                Surface(Modifier.fillMaxWidth(), shape = groupedShape(i, items.size), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) { item() }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ExpressiveSwitch(checked, onChange)
    }
}

@Composable
private fun ChoiceRow(title: String, content: Item) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Column(
        Modifier.fillMaxWidth().then(if (enabled) Modifier.clickable { haptics.tick(); onClick() } else Modifier),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    health: HealthState,
    vm: AppViewModel,
    onConnect: () -> Unit,
    category: String? = null,
    onOpenCategory: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(settings.name) }
    var height by remember { mutableStateOf(if (settings.heightCm > 0) settings.heightCm.toString() else "") }
    var stepGoal by remember { mutableFloatStateOf(settings.stepGoal.toFloat()) }
    var weekly by remember { mutableFloatStateOf(settings.weeklyGoal.toFloat()) }
    var intervalsId by remember { mutableStateOf(settings.intervalsId) }
    var intervalsKey by remember { mutableStateOf(settings.intervalsKey) }
    var testState by remember { mutableIntStateOf(0) } // 0 idle, 1 testing, 2 ok, 3 failed
    var confirmClear by remember { mutableStateOf(false) }
    val clearedMsg = stringResource(R.string.set_clear_done)
    val canWallpaper = Build.VERSION.SDK_INT >= 31

    AppScreen(
        if (category == null) stringResource(R.string.set_title) else stringResource(categoryTitle(category)),
        onBack = if (category == null) null else onBack,
        actions = { SyncAction(health, false) { vm.sync() } },
    ) { inner ->
        Column(
            Modifier.padding(inner).imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            if (category == null) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Categories.forEachIndexed { i, (id, icon) ->
                        CategoryRow(stringResource(categoryTitle(id)), icon, i, Categories.size) { onOpenCategory(id) }
                    }
                }
            }

            // ---------- Home cards
            val hiddenSet = settings.homeHidden.split(',').filter { it.isNotEmpty() }.toSet()
            if (category == "home") Group(
                stringResource(R.string.set_home), Icons.Rounded.Home,
                HomeCardIds.map { (id, label) ->
                    val row: Item = {
                        ToggleRow(stringResource(label), null, id !in hiddenSet) { on ->
                            vm.set(Keys.HOME_HIDDEN, (if (on) hiddenSet - id else hiddenSet + id).joinToString(","))
                        }
                    }
                    row
                },
            )

            // ---------- Profile
            if (category == "profile") Group(
                stringResource(R.string.set_profile), Icons.Rounded.Person,
                listOf<Item>(
                    {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(30); vm.set(Keys.NAME, name.trim()) },
                            label = { Text(stringResource(R.string.set_name)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    {
                        OutlinedTextField(
                            value = height,
                            onValueChange = { v -> height = v.filter { it.isDigit() }.take(3); vm.set(Keys.HEIGHT, height.toIntOrNull() ?: 0) },
                            label = { Text(stringResource(R.string.set_height)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    { DateField(stringResource(R.string.set_birth), settings.birthDate, { vm.set(Keys.BIRTH, it) }) },
                ),
            )

            // ---------- Goals
            if (category == "goals") Group(
                stringResource(R.string.set_goals), Icons.Rounded.Flag,
                listOf<Item>(
                    {
                        Column {
                            Text(stringResource(R.string.set_steps_goal, fmtInt(stepGoal.roundToInt())), style = MaterialTheme.typography.bodyLarge)
                            Slider(
                                value = stepGoal,
                                onValueChange = { stepGoal = it },
                                onValueChangeFinished = { vm.set(Keys.STEP_GOAL, stepGoal.roundToInt()) },
                                valueRange = 2000f..30000f,
                                steps = 55,
                            )
                        }
                    },
                    {
                        Column {
                            Text(stringResource(R.string.set_week_goal, weekly.roundToInt()), style = MaterialTheme.typography.bodyLarge)
                            Slider(
                                value = weekly,
                                onValueChange = { weekly = it },
                                onValueChangeFinished = { vm.set(Keys.WEEKLY_GOAL, weekly.roundToInt()) },
                                valueRange = 1f..14f,
                                steps = 12,
                            )
                        }
                    },
                ),
            )

            // ---------- Look
            if (category == "appearance") Group(
                stringResource(R.string.set_appearance), Icons.Rounded.Palette,
                listOf<Item>(
                    {
                        ChoiceRow(stringResource(R.string.set_theme)) {
                            ConnectedButtonGroup(
                                listOf(
                                    ThemeMode.System to stringResource(R.string.theme_system),
                                    ThemeMode.Light to stringResource(R.string.theme_light),
                                    ThemeMode.Dark to stringResource(R.string.theme_dark),
                                ),
                                settings.theme,
                                { vm.set(Keys.THEME, it.ordinal) },
                            )
                        }
                    },
                    { ToggleRow(stringResource(R.string.set_pure_black), stringResource(R.string.set_pure_black_sub), settings.pureBlack) { vm.set(Keys.PURE_BLACK, it) } },
                    { ToggleRow(stringResource(R.string.set_sport_colors), stringResource(R.string.set_sport_colors_sub), settings.sportColors) { vm.set(Keys.SPORT_COLORS, it) } },
                ),
            )

            // ---------- Colors
            if (category == "appearance") Group(
                stringResource(R.string.set_colors), Icons.Rounded.ColorLens,
                buildList<Item> {
                    if (canWallpaper) {
                        add { ToggleRow(stringResource(R.string.set_dynamic), stringResource(R.string.set_dynamic_sub), settings.dynamicColor) { vm.set(Keys.DYNAMIC, it) } }
                    }
                    if (canWallpaper && settings.dynamicColor) {
                        add { Text(stringResource(R.string.set_accent_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        add {
                            ChoiceRow(stringResource(R.string.set_accent)) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AccentPresets.forEach { c -> Swatch(Color(c), settings.accentSeed == c) { vm.set(Keys.ACCENT, c) } }
                                }
                            }
                        }
                        add {
                            var hex by remember { mutableStateOf(String.format("%06X", settings.accentSeed and 0xFFFFFF)) }
                            LaunchedEffect(settings.accentSeed) { hex = String.format("%06X", settings.accentSeed and 0xFFFFFF) }
                            OutlinedTextField(
                                value = hex,
                                onValueChange = { v ->
                                    hex = v.filter { it.isDigitOrHex() }.take(6).uppercase()
                                    if (hex.length == 6) vm.set(Keys.ACCENT, (0xFF000000L or hex.toLong(16)).toInt())
                                },
                                label = { Text(stringResource(R.string.set_accent_hex)) },
                                prefix = { Text("#") },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        add {
                            ChoiceRow(stringResource(R.string.set_palette)) {
                                ConnectedButtonGroup(
                                    listOf(
                                        0 to stringResource(R.string.pal_tonal), 1 to stringResource(R.string.pal_neutral),
                                        2 to stringResource(R.string.pal_vibrant), 3 to stringResource(R.string.pal_expressive),
                                        4 to stringResource(R.string.pal_rainbow), 5 to stringResource(R.string.pal_fruit),
                                        6 to stringResource(R.string.pal_mono), 7 to stringResource(R.string.pal_content),
                                    ),
                                    settings.paletteStyle,
                                    { vm.set(Keys.PALETTE, it) },
                                )
                            }
                        }
                        add {
                            ChoiceRow(stringResource(R.string.set_contrast)) {
                                ConnectedButtonGroup(
                                    listOf(
                                        0 to stringResource(R.string.contrast_standard),
                                        1 to stringResource(R.string.contrast_medium),
                                        2 to stringResource(R.string.contrast_high),
                                    ),
                                    settings.contrast,
                                    { vm.set(Keys.CONTRAST, it) },
                                )
                            }
                        }
                    }
                },
            )

            // ---------- Charts
            if (category == "charts") Group(
                stringResource(R.string.set_charts), Icons.Rounded.BarChart,
                listOf<Item>(
                    { ToggleRow(stringResource(R.string.set_chart_themed), stringResource(R.string.set_chart_themed_sub), settings.chartThemed) { vm.set(Keys.CHART_THEMED, it) } },
                    { ToggleRow(stringResource(R.string.set_chart_smooth), stringResource(R.string.set_chart_smooth_sub), settings.chartSmooth) { vm.set(Keys.CHART_SMOOTH, it) } },
                    {
                        ChoiceRow(stringResource(R.string.set_chart_period)) {
                            ConnectedButtonGroup(
                                listOf(
                                    7 to stringResource(R.string.charts_7d), 30 to stringResource(R.string.charts_30d),
                                    90 to stringResource(R.string.charts_90d), 365 to stringResource(R.string.charts_1y),
                                    0 to stringResource(R.string.act_all),
                                ),
                                settings.chartPeriod,
                                { vm.set(Keys.CHART_PERIOD, it) },
                            )
                        }
                    },
                ),
            )

            // ---------- Touch and language
            if (category == "general") Group(
                stringResource(R.string.set_language), Icons.Rounded.TouchApp,
                listOf<Item>(
                    { ToggleRow(stringResource(R.string.set_haptics), stringResource(R.string.set_haptics_sub), settings.haptics) { vm.set(Keys.HAPTICS, it) } },
                    { ActionRow(stringResource(R.string.set_language), stringResource(R.string.set_language_sub)) { openLanguageSettings(ctx) } },
                ),
            )

            // ---------- Data and sync
            if (category == "data") Group(
                stringResource(R.string.set_data), Icons.Rounded.Sync,
                buildList<Item> {
                    if (health.permitted) add { BigPillButton(stringResource(R.string.sync_now), { vm.sync() }, enabled = !health.syncing) }
                    if (health.permitted) add { ActionRow(stringResource(R.string.set_full_resync), enabled = !health.syncing) { vm.fullResync() } }
                    add { ActionRow(stringResource(R.string.hc_allow)) { onConnect() } }
                    add { ActionRow(stringResource(R.string.set_open_hc)) { openHealthConnect(ctx) } }
                    add { ActionRow(stringResource(R.string.set_clear_cache)) { confirmClear = true } }
                },
            )

            // ---------- Health Connect access check
            val perms = HealthPermissions.NAMED.toMap()
            val metrics = health.metrics
            val rows = listOf(
                Triple(R.string.dt_exercise, "exercise", health.workouts.size),
                Triple(R.string.dt_steps, "steps", health.days.count { it.steps > 0 }),
                Triple(R.string.dt_heart_rate, "heart_rate", metrics.hrDays.size),
                Triple(R.string.dt_distance, "distance", health.days.count { it.distanceM > 0 }),
                Triple(R.string.dt_kcal, "kcal", health.days.count { it.kcal > 0 }),
                Triple(R.string.dt_sleep, "sleep", metrics.sleep.size),
                Triple(R.string.dt_weight, "weight", metrics.weight.size),
                Triple(R.string.dt_height, "height", -1),
                Triple(R.string.dt_resting, "resting", metrics.restingHr.size),
                Triple(R.string.dt_hrv, "hrv", metrics.hrv.size),
                Triple(R.string.dt_spo2, "spo2", metrics.spo2.size),
                Triple(R.string.dt_vo2, "vo2", metrics.vo2.size),
                Triple(R.string.dt_speed, "speed", -1),
                Triple(R.string.dt_power, "power", -1),
                Triple(R.string.dt_history, "history", -1),
            )
            if (category == "data") Group(
                stringResource(R.string.set_diag), Icons.Rounded.HealthAndSafety,
                buildList<Item> {
                    add { Text(stringResource(R.string.diag_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    rows.forEach { (label, key, count) ->
                        add {
                            val ok = perms[key] in health.granted
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(
                                    if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, Modifier.size(22.dp),
                                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                )
                                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    when {
                                        !ok -> stringResource(R.string.diag_denied)
                                        count < 0 -> stringResource(R.string.diag_ok)
                                        count == 0 -> stringResource(R.string.diag_none)
                                        else -> stringResource(R.string.diag_found, count)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (rows.any { perms[it.second] !in health.granted }) add { BigPillButton(stringResource(R.string.hc_allow), onConnect) }
                },
            )

            // ---------- Intervals.icu
            if (category == "intervals") Group(
                stringResource(R.string.set_intervals), Icons.Rounded.Cloud,
                listOf<Item>(
                    { Text(stringResource(R.string.set_intervals_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    {
                        OutlinedTextField(
                            value = intervalsId,
                            onValueChange = { intervalsId = it.trim().take(20); testState = 0; vm.set(Keys.INTERVALS_ID, intervalsId) },
                            label = { Text(stringResource(R.string.set_intervals_id)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    {
                        OutlinedTextField(
                            value = intervalsKey,
                            onValueChange = { intervalsKey = it.trim(); testState = 0; vm.set(Keys.INTERVALS_KEY, intervalsKey) },
                            label = { Text(stringResource(R.string.set_intervals_key)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            BigPillButton(
                                stringResource(R.string.set_intervals_test),
                                {
                                    testState = 1
                                    scope.launch { testState = if (vm.testIntervals(intervalsId, intervalsKey)) 2 else 3 }
                                },
                                enabled = intervalsKey.isNotEmpty() && testState != 1,
                                tonal = true,
                            )
                            when (testState) {
                                1 -> Text("…", style = MaterialTheme.typography.titleMedium)
                                2 -> Text(stringResource(R.string.set_intervals_ok), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                                3 -> Text(stringResource(R.string.set_intervals_fail), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    },
                ),
            )

            // ---------- About
            if (category == "about") Group(
                stringResource(R.string.set_about), Icons.Rounded.Info,
                buildList<Item> {
                    add { Text(stringResource(R.string.set_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyLarge) }
                    val crashFile = java.io.File(ctx.filesDir, "last_crash.txt")
                    if (crashFile.exists()) {
                        add {
                            var crash by remember { mutableStateOf<String?>(crashFile.readText()) }
                            crash?.let { text ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.set_crash), style = MaterialTheme.typography.titleSmall)
                                    Text(stringResource(R.string.set_crash_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    SelectionContainer {
                                        Text(text.take(2500), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", text))
                                        }) { Text(stringResource(R.string.set_crash_copy)) }
                                        TextButton(onClick = { crashFile.delete(); crash = null }) { Text(stringResource(R.string.set_crash_clear)) }
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.set_clear_title)) },
            text = { Text(stringResource(R.string.set_clear_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    vm.clearCache()
                    Toast.makeText(ctx, clearedMsg, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.set_clear_cache)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private val HomeCardIds = listOf(
    "steps" to R.string.hs_steps, "week" to R.string.hs_week, "sleep" to R.string.hs_sleep,
    "heart" to R.string.hs_heart, "body" to R.string.hs_body, "highlights" to R.string.hs_highlights, "recent" to R.string.hs_recent,
)

private val Categories: List<Pair<String, ImageVector>> = listOf(
    "profile" to Icons.Rounded.Person, "goals" to Icons.Rounded.Flag, "home" to Icons.Rounded.Home,
    "appearance" to Icons.Rounded.Palette, "charts" to Icons.Rounded.BarChart, "general" to Icons.Rounded.TouchApp,
    "data" to Icons.Rounded.Sync, "intervals" to Icons.Rounded.Cloud, "about" to Icons.Rounded.Info,
)

private fun categoryTitle(id: String): Int = when (id) {
    "profile" -> R.string.set_profile
    "goals" -> R.string.set_goals
    "home" -> R.string.set_home
    "appearance" -> R.string.set_appearance
    "charts" -> R.string.set_charts
    "general" -> R.string.set_general
    "data" -> R.string.set_data
    "intervals" -> R.string.set_intervals
    else -> R.string.set_about
}

/** One line of the settings menu: icon, title, arrow. */
@Composable
private fun CategoryRow(title: String, icon: ImageVector, index: Int, count: Int, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Surface(
        Modifier.fillMaxWidth().clickable { haptics.tick(); onClick() },
        shape = groupedShape(index, count),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun Char.isDigitOrHex(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

/** Accent colors offered as round swatches (ARGB). */
private val AccentPresets: List<Int> = listOf(
    0xFFC00040, 0xFFE91E63, 0xFF9C27B0, 0xFF6750A4, 0xFF3F51B5, 0xFF1E88E5, 0xFF00ACC1,
    0xFF009688, 0xFF43A047, 0xFF7CB342, 0xFFFBC02D, 0xFFFB8C00, 0xFFF4511E, 0xFF795548, 0xFF607D8B,
).map { it.toInt() }

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(color)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .clickable { haptics.tick(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White)
    }
}
