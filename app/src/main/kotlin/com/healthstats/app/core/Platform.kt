package com.healthstats.app.core

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Turned on or off by the "Haptic feedback" setting. */
val LocalHapticsEnabled = compositionLocalOf { true }

/** What a vibration says (same vocabulary as LastStats). */
enum class M3Haptic { Selection, Light, Medium, Heavy, ToggleOn, ToggleOff, Success, Error }

/** One place for vibration. It follows the "haptic feedback" setting. */
@Composable
fun rememberHaptics(): (M3Haptic) -> Unit {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) {
        { type: M3Haptic ->
            if (enabled) view.performHapticFeedback(
                when (type) {
                    M3Haptic.Selection -> HapticFeedbackConstants.CLOCK_TICK
                    M3Haptic.Light -> HapticFeedbackConstants.CONTEXT_CLICK
                    M3Haptic.Medium, M3Haptic.Heavy -> HapticFeedbackConstants.LONG_PRESS
                    M3Haptic.ToggleOn -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CONTEXT_CLICK
                    M3Haptic.ToggleOff -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
                    M3Haptic.Success -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
                    M3Haptic.Error -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
                }
            )
        }
    }
}

object PlatformCaps {
    val blur: Boolean = Build.VERSION.SDK_INT >= 31
}

fun JsonElement?.asObject(): JsonObject? = this as? JsonObject
fun JsonElement?.asArray(): JsonArray? = this as? JsonArray
fun JsonElement?.text(): String = (this as? JsonPrimitive)?.content.orEmpty()
suspend fun parseJsonAsync(text: String): JsonElement? = withContext(Dispatchers.Default) {
    try { Json.parseToJsonElement(text) } catch (e: Exception) { null }
}

/** Whether a screen of the app is in front; decorative loops stop otherwise. Set by MainActivity. */
object AppVisibility {
    val visible = kotlinx.coroutines.flow.MutableStateFlow(true)
}
