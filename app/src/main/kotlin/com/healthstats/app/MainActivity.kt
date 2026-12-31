package com.healthstats.app

import com.healthstats.app.ui.update.AutoUpdatePrompt
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.runtime.DisposableEffect
import com.healthstats.app.ui.components.LocalChartSmooth
import com.healthstats.app.ui.components.LocalChartThemed
import com.healthstats.app.core.LocalHapticsEnabled
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.healthstats.app.ui.navigation.AppNavHost
import com.healthstats.app.ui.theme.HealthStatsTheme
import com.healthstats.app.ui.theme.isDarkFor
import com.healthstats.app.viewmodel.AppViewModel

@OptIn(ExperimentalComposeUiApi::class)
class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels { AppViewModel.Factory }

    /** Tab asked by a launcher shortcut, until the screen has shown it. */
    private val requestedTab = mutableStateOf<Int?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readTab(intent)
    }

    private fun readTab(intent: Intent?) {
        // Shortcut extras arrive as text
        val tab = intent?.extras?.get("tab")?.toString()?.toIntOrNull()
        if (tab != null && tab in 0..3) requestedTab.value = tab
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readTab(intent)
        // The splash screen only waits for the settings file (a few ms), never for Health Connect
        splash.setKeepOnScreenCondition { vm.settings.value == null }

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings
            if (s != null) {
                HealthStatsTheme(mode = s.theme, dynamic = s.dynamicColor, pureBlack = s.pureBlack,
                    seed = ComposeColor(s.accentSeed), harmony = s.harmony,
                ) {
                    val dark = isDarkFor(s.theme)
                    DisposableEffect(dark) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { dark },
                            navigationBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { dark },
                        )
                        onDispose { }
                    }
                    CompositionLocalProvider(
                        LocalHapticsEnabled provides s.haptics,
                        LocalChartThemed provides s.chartThemed,
                        LocalChartSmooth provides s.chartSmooth,
                    ) { // testTag values are visible to device tests (UiAutomator)
                        Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                            AppNavHost(vm, s, requestedTab)
                            if (s.onboarded) AutoUpdatePrompt(s.autoUpdate, s.betaUpdates)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        com.healthstats.app.core.AppVisibility.visible.value = true
    }

    override fun onStop() {
        com.healthstats.app.core.AppVisibility.visible.value = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }
}
