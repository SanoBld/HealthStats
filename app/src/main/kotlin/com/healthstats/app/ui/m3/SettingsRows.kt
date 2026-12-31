package com.healthstats.app.ui.m3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthstats.app.core.M3Haptic
import com.healthstats.app.core.rememberHaptics
import com.healthstats.app.ui.theme.groupedShape
import com.healthstats.app.ui.theme.m3Clickable

/* Settings rows of LastStats: titled groups of connected cards, plain icon, title, summary, control. */

typealias SettingItem = @Composable () -> Unit

/** A titled group: each row is its own card, joined like a list. */
@Composable
fun SettingsGroup(title: String?, items: List<SettingItem>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                title,
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items.forEachIndexed { i, item ->
                Surface(Modifier.fillMaxWidth(), shape = groupedShape(i, items.size), color = MaterialTheme.colorScheme.surfaceContainer) { item() }
            }
        }
    }
}

/** Base row of every settings page. */
@Composable
fun SettingTile(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    tapHaptic: M3Haptic = M3Haptic.Light,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptics()
    val click = if (enabled && onClick != null) ({ haptic(tapHaptic); onClick() }) else null
    val base = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)
    val clickable = if (click != null) base.m3Clickable(onClick = click, shape = RoundedCornerShape(20.dp)) else base
    Row(clickable.heightIn(min = 72.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (danger) scheme.error else scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) scheme.error else scheme.onSurface)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.size(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun SettingSwitchRow(icon: ImageVector, title: String, value: Boolean, onChanged: (Boolean) -> Unit, subtitle: String? = null, modifier: Modifier = Modifier) {
    SettingTile(
        title, modifier, icon = icon, subtitle = subtitle,
        trailing = { ExpressiveSwitch(checked = value, onCheckedChange = onChanged) },
        onClick = { onChanged(!value) },
        tapHaptic = if (value) M3Haptic.ToggleOff else M3Haptic.ToggleOn,
    )
}

@Composable
fun SettingActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    SettingTile(
        title, modifier, icon = icon, subtitle = subtitle, onClick = onClick, enabled = enabled, danger = danger,
        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}

/** Pick one value in a bubble menu; the current one is shown in a tonal pill. */
@Composable
fun <T> SettingChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<Pair<T, String>>,
    value: T,
    onChanged: (T) -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == value }
    SettingTile(
        title, modifier, icon = icon, subtitle = subtitle, onClick = { open = true },
        trailing = {
            Box {
                val scheme = MaterialTheme.colorScheme
                Row(
                    Modifier.widthIn(max = 150.dp).clip(CircleShape).background(scheme.secondaryContainer).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        current?.second.orEmpty(), Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.UnfoldMore, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
                }
                M3BubbleMenu(
                    expanded = open,
                    onDismiss = { open = false },
                    options = options,
                    selected = current,
                    onSelect = { open = false; if (it.first != value) onChanged(it.first) },
                    label = { it.second },
                )
            }
        },
    )
}
