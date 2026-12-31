package com.healthstats.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.healthstats.app.data.local.SettingsStore.Keys
import com.healthstats.app.data.model.Metric
import com.healthstats.app.ui.screens.MainScreen
import com.healthstats.app.ui.theme.effectsSpring
import com.healthstats.app.ui.theme.spatialSpring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthPermissions
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.HcStatus
import com.healthstats.app.ui.screens.detail.WorkoutDetailScreen
import com.healthstats.app.ui.screens.onboarding.OnboardingScreen
import com.healthstats.app.ui.screens.settings.SettingsScreen
import com.healthstats.app.ui.screens.sport.SportScreen
import com.healthstats.app.ui.screens.sync.SyncDetailsScreen
import com.healthstats.app.ui.screens.metric.MetricDetailScreen
import com.healthstats.app.ui.components.LocalOpenSync
import androidx.compose.runtime.CompositionLocalProvider
import com.healthstats.app.ui.theme.NavMillis
import com.healthstats.app.util.openHealthConnect
import com.healthstats.app.util.openHealthConnectStore
import com.healthstats.app.viewmodel.AppViewModel

private enum class HcDialog { Denied, Update, Unavailable }

@Composable
fun AppNavHost(vm: AppViewModel, settings: AppSettings, requestedTab: MutableState<Int?>) {
    val nav = rememberNavController()
    com.healthstats.app.ui.components.LastCrashDialog()
    val health by vm.health.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var hcDialog by remember { mutableStateOf<HcDialog?>(null) }

    // One permission launcher for the whole app
    val launcher = rememberLauncherForActivityResult(HealthPermissions.contract()) { granted ->
        vm.onPermissions(granted)
        if (HealthPermissions.EXERCISE !in granted) hcDialog = HcDialog.Denied
    }
    val connect: () -> Unit = {
        vm.checkHealthConnect { status ->
            when (status) {
                HcStatus.Available -> launcher.launch(HealthPermissions.ALL)
                HcStatus.UpdateRequired -> hcDialog = HcDialog.Update
                HcStatus.Unavailable -> hcDialog = HcDialog.Unavailable
            }
        }
    }

    val start = remember { if (settings.onboarded) Routes.Main else Routes.Onboarding }

    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }
    // A launcher shortcut while a page is open: come back to the tabs first
    LaunchedEffect(requestedTab.value) {
        if (requestedTab.value != null && settings.onboarded) nav.popBackStack(Routes.Main, inclusive = false)
    }
    fun back() {
        // A double tap on "back" must not pop the main screen too (blank window)
        if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.popBackStack()
    }

    CompositionLocalProvider(LocalOpenSync provides { go(Routes.Sync) }) {
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { slideInHorizontally(tween(NavMillis)) { it / 5 } + fadeIn(tween(NavMillis)) + scaleIn(tween(NavMillis), 0.94f) },
            exitTransition = { fadeOut(tween(NavMillis / 2)) + scaleOut(tween(NavMillis), 0.96f) },
            popEnterTransition = { fadeIn(tween(NavMillis)) + scaleIn(tween(NavMillis), 0.96f) },
            popExitTransition = { slideOutHorizontally(tween(NavMillis)) { it / 5 } + fadeOut(tween(NavMillis / 2)) + scaleOut(tween(NavMillis), 0.94f) },
        ) {
            composable(Routes.Onboarding) {
                OnboardingScreen(
                    permitted = health.permitted,
                    onConnect = connect,
                    onFinish = { name, height, birth ->
                        vm.finishOnboarding(name, height, birth)
                        nav.navigate(Routes.Main) { popUpTo(Routes.Onboarding) { inclusive = true } }
                    },
                )
            }
            composable(Routes.Main) {
                MainScreen(
                    vm = vm,
                    settings = settings,
                    health = health,
                    onConnect = connect,
                    requestedTab = requestedTab,
                    onOpenWorkout = { go(Routes.detail(it)) },
                    onOpenMetric = { go(Routes.metric(it.id)) },
                    onOpenSport = { go(Routes.sport(it)) },
                    onOpenSettings = { go(Routes.Settings) },
                    onOpenSettingsCat = { go(Routes.settingsCat(it)) },
                )
            }
            composable(Routes.Settings) {
                SettingsScreen(settings, health, vm, connect, null, { go(Routes.settingsCat(it)) }, { back() })
            }
            composable(
                Routes.SettingsCat,
                arguments = listOf(navArgument("cat") { type = NavType.StringType }),
            ) { e -> SettingsScreen(settings, health, vm, connect, e.arguments?.getString("cat"), {}, { back() }) }
            composable(
                Routes.Metric,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { e ->
                val metric = Metric.of(e.arguments?.getString("id")) ?: Metric.Steps
                MetricDetailScreen(metric, health, settings, { vm.set(Keys.FAVORITES, it) }) { back() }
            }
            composable(Routes.Sync) {
                SyncDetailsScreen(
                    health = health,
                    onBack = { back() },
                    onSync = { vm.sync() },
                    onFullResync = { vm.fullResync() },
                    onCancel = { vm.cancelSync() },
                )
            }
            composable(
                Routes.Sport,
                arguments = listOf(navArgument("type") { type = NavType.IntType }),
            ) { e ->
                SportScreen(
                    type = e.arguments?.getInt("type") ?: 0,
                    settings = settings,
                    health = health,
                    onBack = { back() },
                    onOpenWorkout = { go(Routes.detail(it)) },
                )
            }
            composable(
                Routes.Detail,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { e ->
                val id = e.arguments?.getString("id")
                if (id != null) WorkoutDetailScreen(id, settings) { back() }
            }
        }
    }

    hcDialog?.let { d ->
        AlertDialog(
            onDismissRequest = { hcDialog = null },
            text = {
                Text(
                    stringResource(
                        when (d) {
                            HcDialog.Denied -> R.string.hc_denied
                            HcDialog.Update -> R.string.hc_update
                            HcDialog.Unavailable -> R.string.hc_unavailable
                        }
                    )
                )
            },
            confirmButton = {
                when (d) {
                    HcDialog.Denied -> TextButton(onClick = { hcDialog = null; openHealthConnect(ctx) }) { Text(stringResource(R.string.hc_open_settings)) }
                    HcDialog.Update -> TextButton(onClick = { hcDialog = null; openHealthConnectStore(ctx) }) { Text(stringResource(R.string.hc_open_store)) }
                    HcDialog.Unavailable -> TextButton(onClick = { hcDialog = null }) { Text(stringResource(R.string.ok)) }
                }
            },
            dismissButton = {
                if (d != HcDialog.Unavailable) TextButton(onClick = { hcDialog = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}
