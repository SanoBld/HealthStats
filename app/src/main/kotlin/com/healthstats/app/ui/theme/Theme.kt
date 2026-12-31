package com.healthstats.app.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.staticCompositionLocalOf
import com.healthstats.app.data.local.ThemeMode

val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Colours change with the motion scheme's effects spring (same as LastStats). */
@Composable
private fun animatedScheme(target: ColorScheme, spec: FiniteAnimationSpec<Float>): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        from = lerpScheme(from, to, progress.value)
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
    }
    return lerpScheme(from, to, progress.value)
}

@Composable
fun HealthStatsTheme(
    mode: ThemeMode,
    dynamic: Boolean,
    pureBlack: Boolean = false,
    seed: Color = Color(0xFFC00040),
    harmony: String = "dynamic",
    content: @Composable () -> Unit,
) {
    val dark = isDarkFor(mode)
    val ctx = LocalContext.current
    val system = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else null
    val target = remember(dark, system?.primary, seed, harmony, pureBlack) {
        val base = if (system != null) buildSystemScheme(system, harmony, dark) else buildAppScheme(seed, dark, harmony)
        if (dark && pureBlack) applyOled(base, harmony) else base
    }
    val motion = remember { MotionScheme.expressive() }
    // "Remove animations" in Android settings: the app's decorative motion stops too
    val noAnims = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val animated = animatedScheme(target, motion.defaultEffectsSpec())
    MaterialExpressiveTheme(
        colorScheme = if (noAnims) target else animated,
        typography = AppTypography,
        shapes = AppShapes,
        motionScheme = motion,
    ) {
        CompositionLocalProvider(
            LocalIsDarkTheme provides dark,
            LocalReducedMotion provides noAnims,
            LocalNoAnimations provides noAnims,
            LocalIndication provides ripple(),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content)
        }
    }
}
