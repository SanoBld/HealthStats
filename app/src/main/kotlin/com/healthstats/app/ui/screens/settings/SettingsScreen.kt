package com.healthstats.app.ui.screens.settings

import androidx.compose.material.icons.rounded.SystemUpdate
import com.healthstats.app.ui.update.UpdateSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.platform.testTag
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.ui.m3.NavStyle
import com.healthstats.app.ui.m3.SettingActionRow
import com.healthstats.app.ui.m3.SettingChoiceRow
import com.healthstats.app.ui.m3.SettingItem
import com.healthstats.app.ui.m3.SettingSwitchRow
import com.healthstats.app.ui.m3.SettingTile
import com.healthstats.app.ui.m3.SettingsGroup
import com.healthstats.app.ui.theme.ColorHarmonyKeys
import com.healthstats.app.widget.HealthWidget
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import com.healthstats.app.ui.components.DateField
import com.healthstats.app.ui.components.rememberHaptics
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.openHealthConnect
import com.healthstats.app.util.openLanguageSettings
import com.healthstats.app.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    val backgroundAccess = rememberLauncherForActivityResult(HealthPermissions.contract()) { granted ->
        if (HealthPermissions.BACKGROUND !in granted) vm.set(Keys.BACKGROUND_SYNC, false)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.set(Keys.GOAL_NOTIF, false)
    }

    AppScreen(
        if (category == null) stringResource(R.string.set_title) else stringResource(categoryTitle(category)),
        onBack = onBack,
    ) { inner ->
        Column(
            Modifier.padding(inner).imePadding().verticalScroll(rememberScrollState()).testTag("settings_list")
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (category == null) {
                SettingsGroup(
                    null,
                    Categories.map { (id, icon) ->
                        val row: SettingItem = {
                            SettingActionRow(icon, stringResource(categoryTitle(id)), { onOpenCategory(id) }, modifier = Modifier.testTag("cat_$id"))
                        }
                        row
                    },
                )
            }

            // ---------- Summary cards
            val hiddenSet = settings.homeHidden.split(',').filter { it.isNotEmpty() }.toSet()
            if (category == "home") SettingsGroup(
                stringResource(R.string.set_home),
                HomeCardIds.map { (id, label) ->
                    val row: SettingItem = {
                        SettingSwitchRow(Icons.Rounded.Dashboard, stringResource(label), id !in hiddenSet, { on ->
                            vm.set(Keys.HOME_HIDDEN, (if (on) hiddenSet - id else hiddenSet + id).joinToString(","))
                        })
                    }
                    row
                },
            )

            // ---------- Profile
            if (category == "profile") SettingsGroup(
                stringResource(R.string.set_profile),
                listOf<SettingItem>(
                    {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(30); vm.set(Keys.NAME, name.trim()) },
                            label = { Text(stringResource(R.string.set_name)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("name_field"),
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
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    },
                    { DateField(stringResource(R.string.set_birth), settings.birthDate, { vm.set(Keys.BIRTH, it) }, Modifier.padding(4.dp)) },
                ),
            )

            // ---------- Goals
            if (category == "goals") {
                SettingsGroup(
                    stringResource(R.string.set_goals),
                    listOf<SettingItem>(
                        {
                            Column(Modifier.padding(16.dp)) {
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
                            Column(Modifier.padding(16.dp)) {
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
            }

            // ---------- Look
            if (category == "appearance") {
                SettingsGroup(
                    stringResource(R.string.set_appearance),
                    listOf<SettingItem>(
                        {
                            SettingChoiceRow(
                                Icons.Rounded.DarkMode, stringResource(R.string.set_theme),
                                listOf(
                                    ThemeMode.System to stringResource(R.string.theme_system),
                                    ThemeMode.Light to stringResource(R.string.theme_light),
                                    ThemeMode.Dark to stringResource(R.string.theme_dark),
                                ),
                                settings.theme, { vm.set(Keys.THEME, it.ordinal) },
                            )
                        },
                        { SettingSwitchRow(Icons.Rounded.Contrast, stringResource(R.string.set_pure_black), settings.pureBlack, { vm.set(Keys.PURE_BLACK, it) }, stringResource(R.string.set_pure_black_sub)) },
                        {
                            SettingChoiceRow(
                                Icons.Rounded.SpaceBar, stringResource(R.string.set_nav_style),
                                listOf(
                                    NavStyle.CLASSIC to stringResource(R.string.nav_classic),
                                    NavStyle.FLOATING to stringResource(R.string.nav_floating),
                                    NavStyle.GLUED to stringResource(R.string.nav_glued),
                                    NavStyle.DOCKED to stringResource(R.string.nav_docked),
                                    NavStyle.PILL to stringResource(R.string.nav_pill),
                                    NavStyle.MINIMAL to stringResource(R.string.nav_minimal),
                                ),
                                settings.navStyle, { vm.set(Keys.NAV_STYLE, it) },
                            )
                        },
                        { SettingSwitchRow(Icons.Rounded.Abc, stringResource(R.string.set_nav_labels), settings.navLabels, { vm.set(Keys.NAV_LABELS, it) }) },
                        { SettingSwitchRow(Icons.Rounded.Palette, stringResource(R.string.set_sport_colors), settings.sportColors, { vm.set(Keys.SPORT_COLORS, it) }, stringResource(R.string.set_sport_colors_sub)) },
                    ),
                )
                SettingsGroup(
                    stringResource(R.string.set_colors),
                    buildList<SettingItem> {
                        if (canWallpaper) {
                            add { SettingSwitchRow(Icons.Rounded.Wallpaper, stringResource(R.string.set_dynamic), settings.dynamicColor, { vm.set(Keys.DYNAMIC, it) }, stringResource(R.string.set_dynamic_sub)) }
                        }
                        if (!canWallpaper || !settings.dynamicColor) {
                            add {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(stringResource(R.string.set_accent), style = MaterialTheme.typography.bodyLarge)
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
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                )
                            }
                        }
                        add {
                            SettingChoiceRow(
                                Icons.Rounded.ColorLens, stringResource(R.string.set_palette),
                                ColorHarmonyKeys.map { it to stringResource(harmonyLabel(it)) },
                                settings.harmony, { vm.set(Keys.HARMONY, it) },
                            )
                        }
                    },
                )
            }

            // ---------- Charts
            if (category == "charts") SettingsGroup(
                stringResource(R.string.set_charts),
                listOf<SettingItem>(
                    { SettingSwitchRow(Icons.Rounded.Palette, stringResource(R.string.set_chart_themed), settings.chartThemed, { vm.set(Keys.CHART_THEMED, it) }, stringResource(R.string.set_chart_themed_sub)) },
                    { SettingSwitchRow(Icons.Rounded.Timeline, stringResource(R.string.set_chart_smooth), settings.chartSmooth, { vm.set(Keys.CHART_SMOOTH, it) }, stringResource(R.string.set_chart_smooth_sub)) },
                    {
                        SettingChoiceRow(
                            Icons.Rounded.DateRange, stringResource(R.string.set_chart_period),
                            listOf(
                                7 to stringResource(R.string.charts_7d), 30 to stringResource(R.string.charts_30d),
                                90 to stringResource(R.string.charts_90d), 365 to stringResource(R.string.charts_1y),
                                0 to stringResource(R.string.act_all),
                            ),
                            settings.chartPeriod, { vm.set(Keys.CHART_PERIOD, it) },
                        )
                    },
                ),
            )

            // ---------- Touch and language
            if (category == "general") SettingsGroup(
                stringResource(R.string.set_general),
                listOf<SettingItem>(
                    { SettingSwitchRow(Icons.Rounded.TouchApp, stringResource(R.string.set_haptics), settings.haptics, { vm.set(Keys.HAPTICS, it) }, stringResource(R.string.set_haptics_sub)) },
                    { SettingActionRow(Icons.Rounded.Language, stringResource(R.string.set_language), { openLanguageSettings(ctx) }, stringResource(R.string.set_language_sub)) },
                ),
            )

            // ---------- Android: background sync, notification, widget
            if (category == "android") {
                SettingsGroup(
                    stringResource(R.string.set_android),
                    listOf<SettingItem>(
                        {
                            SettingSwitchRow(
                                Icons.Rounded.CloudSync, stringResource(R.string.set_background), settings.backgroundSync,
                                { on ->
                                    vm.set(Keys.BACKGROUND_SYNC, on)
                                    if (on) backgroundAccess.launch(setOf(HealthPermissions.BACKGROUND))
                                },
                                stringResource(R.string.set_background_sub),
                            )
                        },
                        {
                            SettingSwitchRow(
                                Icons.Rounded.Notifications, stringResource(R.string.set_goal_notif), settings.goalNotifications,
                                { on ->
                                    vm.set(Keys.GOAL_NOTIF, on)
                                    if (on && Build.VERSION.SDK_INT >= 33) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                },
                                stringResource(R.string.set_goal_notif_sub),
                            )
                        },
                        {
                            SettingActionRow(
                                Icons.Rounded.Widgets, stringResource(R.string.set_widget), { pinWidget(ctx) },
                                stringResource(R.string.set_widget_sub),
                            )
                        },
                    ),
                )
            }

            // ---------- Data and sync
            if (category == "data") SettingsGroup(
                stringResource(R.string.set_data),
                buildList<SettingItem> {
                    if (health.permitted) add { SettingActionRow(Icons.Rounded.Sync, stringResource(R.string.sync_now), { vm.sync() }, enabled = !health.syncing) }
                    if (health.permitted) add { SettingActionRow(Icons.Rounded.Refresh, stringResource(R.string.set_full_resync), { vm.fullResync() }, enabled = !health.syncing) }
                    add { SettingActionRow(Icons.Rounded.HealthAndSafety, stringResource(R.string.hc_allow), { onConnect() }) }
                    add { SettingActionRow(Icons.Rounded.OpenInNew, stringResource(R.string.set_open_hc), { openHealthConnect(ctx) }) }
                    add { SettingActionRow(Icons.Rounded.DeleteOutline, stringResource(R.string.set_clear_cache), { confirmClear = true }, danger = true) }
                },
            )

            // ---------- Health Connect access check: every kind of data the app can read
            if (category == "data") SettingsGroup(
                stringResource(R.string.set_diag),
                buildList<SettingItem> {
                    add { Text(stringResource(R.string.diag_sub), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Metric.entries.forEach { metric ->
                        val perm = HealthPermissions.of(metric) ?: return@forEach
                        add {
                            val ok = perm in health.granted
                            val count = seriesOf(metric, health.days, health.metrics, health.workouts).size
                            SettingTile(
                                stringResource(metric.label),
                                icon = metric.icon,
                                subtitle = when {
                                    !ok -> stringResource(R.string.diag_denied)
                                    count == 0 -> stringResource(R.string.diag_none)
                                    else -> stringResource(R.string.diag_found, count)
                                },
                                trailing = {
                                    Icon(
                                        if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, Modifier.size(22.dp),
                                        tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                },
                            )
                        }
                    }
                },
            )

            // ---------- Intervals.icu
            if (category == "intervals") SettingsGroup(
                stringResource(R.string.set_intervals),
                listOf<SettingItem>(
                    { Text(stringResource(R.string.set_intervals_sub), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    {
                        OutlinedTextField(
                            value = intervalsId,
                            onValueChange = { intervalsId = it.trim().take(20); testState = 0; vm.set(Keys.INTERVALS_ID, intervalsId) },
                            label = { Text(stringResource(R.string.set_intervals_id)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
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
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    },
                    {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

            if (category == "updates") UpdateSettings(
                settings.autoUpdate, settings.betaUpdates,
                { vm.set(Keys.AUTO_UPDATE, it) }, { vm.set(Keys.BETA_UPDATES, it) },
            )

            // ---------- About
            if (category == "about") SettingsGroup(
                stringResource(R.string.set_about),
                buildList<SettingItem> {
                    add { Text(stringResource(R.string.set_version, BuildConfig.VERSION_NAME), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
                    val crashFile = java.io.File(ctx.filesDir, "last_crash.txt")
                    if (crashFile.exists()) {
                        add {
                            var crash by remember { mutableStateOf(runCatching { crashFile.readText() }.getOrNull()) }
                            crash?.let { text ->
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    "rings" to R.string.rings_title, "favorites" to R.string.favorites, "trends" to R.string.trends_title,
    "steps" to R.string.hs_steps, "week" to R.string.hs_week, "sleep" to R.string.hs_sleep,
    "heart" to R.string.hs_heart, "body" to R.string.hs_body, "highlights" to R.string.hs_highlights, "recent" to R.string.hs_recent,
)

private val Categories: List<Pair<String, ImageVector>> = listOf(
    "profile" to Icons.Rounded.Person, "goals" to Icons.Rounded.Flag, "home" to Icons.Rounded.Home,
    "appearance" to Icons.Rounded.Palette, "charts" to Icons.Rounded.BarChart, "general" to Icons.Rounded.TouchApp,
    "android" to Icons.Rounded.PhoneAndroid, "data" to Icons.Rounded.Sync, "intervals" to Icons.Rounded.Cloud, "updates" to Icons.Rounded.SystemUpdate, "about" to Icons.Rounded.Info,
)

private fun categoryTitle(id: String): Int = when (id) {
    "updates" -> R.string.set_updates
    "profile" -> R.string.set_profile
    "goals" -> R.string.set_goals
    "home" -> R.string.set_home
    "appearance" -> R.string.set_appearance
    "charts" -> R.string.set_charts
    "general" -> R.string.set_general
    "android" -> R.string.set_android
    "data" -> R.string.set_data
    "intervals" -> R.string.set_intervals
    else -> R.string.set_about
}

private fun harmonyLabel(key: String): Int = when (key) {
    "mono" -> R.string.harmony_mono
    "tinted" -> R.string.harmony_tinted
    "vivid" -> R.string.harmony_vivid
    "soft" -> R.string.harmony_soft
    "classic" -> R.string.harmony_classic
    "expressive" -> R.string.harmony_expressive
    "content" -> R.string.harmony_content
    "rainbow" -> R.string.harmony_rainbow
    "fruit" -> R.string.harmony_fruit
    "gray" -> R.string.harmony_gray
    else -> R.string.harmony_dynamic
}

private fun pinWidget(ctx: android.content.Context) {
    val manager = android.appwidget.AppWidgetManager.getInstance(ctx)
    if (manager.isRequestPinAppWidgetSupported) {
        manager.requestPinAppWidget(android.content.ComponentName(ctx, HealthWidget::class.java), null, null)
    } else {
        Toast.makeText(ctx, R.string.widget_manual, Toast.LENGTH_LONG).show()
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
