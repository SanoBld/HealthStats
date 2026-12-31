package com.healthstats.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.healthstats.app.core.M3Haptic
import com.healthstats.app.core.rememberHaptics
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.local.SettingsStore.Keys
import com.healthstats.app.data.model.Metric
import com.healthstats.app.ui.m3.AppTab
import com.healthstats.app.ui.m3.ClassicTabBar
import com.healthstats.app.ui.m3.DockedTabBar
import com.healthstats.app.ui.m3.ExpressiveTabToolbar
import com.healthstats.app.ui.m3.GluedTabBar
import com.healthstats.app.ui.m3.MinimalTabBar
import com.healthstats.app.ui.m3.NavStyle
import com.healthstats.app.ui.m3.PillTabBar
import com.healthstats.app.ui.m3.SideRail
import com.healthstats.app.ui.screens.activities.ActivitiesScreen
import com.healthstats.app.ui.screens.browse.BrowseScreen
import com.healthstats.app.ui.screens.charts.ChartsScreen
import com.healthstats.app.ui.screens.home.HomeScreen
import com.healthstats.app.ui.screens.settings.SettingsScreen
import com.healthstats.app.ui.theme.M3FadeThroughStack
import com.healthstats.app.viewmodel.AppViewModel

/**
 * The tabs, as in LastStats: a bottom bar on phones (several styles), a side rail on wide screens
 * (tablets and landscape). Each tab keeps its scroll position and filters.
 */
@Composable
fun MainScreen(
    vm: AppViewModel,
    settings: AppSettings,
    health: HealthState,
    onConnect: () -> Unit,
    requestedTab: MutableState<Int?>,
    onOpenWorkout: (String) -> Unit,
    onOpenMetric: (Metric) -> Unit,
    onOpenSport: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSettingsCat: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(requestedTab.value ?: 0) }
    LaunchedEffect(requestedTab.value) {
        requestedTab.value?.let { tab = it; requestedTab.value = null }
    }
    val holder = rememberSaveableStateHolder()
    val haptic = rememberHaptics()
    val select: (Int) -> Unit = { haptic(M3Haptic.Selection); tab = it }
    BackHandler(enabled = tab != 0) { tab = 0 }

    val page: @Composable (Int) -> Unit = { index ->
        holder.SaveableStateProvider(index) {
            when (AppTab.entries[index]) {
                AppTab.Summary -> HomeScreen(
                    settings = settings,
                    health = health,
                    onSync = { vm.sync() },
                    onConnect = onConnect,
                    onOpenWorkout = onOpenWorkout,
                    onOpenActivities = { tab = AppTab.Activities.ordinal },
                    onOpenMetric = onOpenMetric,
                    onOpenSettings = onOpenSettings,
                )
                AppTab.Activities -> ActivitiesScreen(settings, health, onOpenWorkout, onOpenSport, { vm.sync() })
                AppTab.Browse -> BrowseScreen(settings, health, onOpenMetric, onConnect)
                AppTab.Charts -> ChartsScreen(health, settings.sportColors, onOpenWorkout, onOpenSport, { vm.sync() }, settings.chartPeriod)
                AppTab.Settings -> SettingsScreen(settings, health, vm, onConnect, null, onOpenSettingsCat, null)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val wide = width >= 600.dp
        // Turning the phone while on the rail-only Settings tab brings back the first tab
        val shown = if (!wide && tab >= AppTab.NARROW_COUNT) 0 else tab
        if (wide) {
            Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
            ) {
                val collapsed = width < 840.dp
                val rail = if (collapsed) 80.dp else 220.dp
                Box(Modifier.width(rail).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    SideRail(selectedIndex = shown, collapsed = collapsed, railWidth = rail, onSelected = select)
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    M3FadeThroughStack(index = shown, count = AppTab.entries.size, modifier = Modifier.fillMaxSize()) { page(it) }
                }
            }
        } else {
            val style = NavStyle.resolve(settings.navStyle, false)
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    when (style) {
                        NavStyle.FLOATING -> ExpressiveTabToolbar(shown, settings.navLabels, select)
                        NavStyle.DOCKED -> DockedTabBar(shown, settings.navLabels, select)
                        NavStyle.PILL -> PillTabBar(shown, select)
                        NavStyle.GLUED -> GluedTabBar(shown, settings.navLabels, select)
                        NavStyle.MINIMAL -> MinimalTabBar(shown, settings.navLabels, select)
                        else -> ClassicTabBar(shown, settings.navLabels, select)
                    }
                },
            ) { inner ->
                Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                    M3FadeThroughStack(index = shown, count = AppTab.NARROW_COUNT, modifier = Modifier.fillMaxSize()) { page(it) }
                }
            }
        }
    }
}
