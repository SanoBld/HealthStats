package com.healthstats.app.ui.m3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthstats.app.ui.theme.AppTooltip
import com.healthstats.app.ui.theme.M3Motion
import com.healthstats.app.ui.theme.m3Clickable

/**
 * The original bottom bar (Material 3 Expressive short navigation bar), refreshed: tinted container
 * with a thin top divider, pill indicator in the secondary container colour, and the icon of the
 * selected tab pops a little when chosen.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ClassicTabBar(selectedIndex: Int, showLabels: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column {
        androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant.copy(alpha = 0.35f))
        ShortNavigationBar(containerColor = scheme.surfaceContainer) {
            for (i in 0 until AppTab.NARROW_COUNT) {
                val tab = AppTab.entries[i]
                val selected = i == selectedIndex
                val pop by androidx.compose.animation.core.animateFloatAsState(
                    if (selected) 1f else 0f,
                    MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "tabPop",
                )
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(i) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.filled else tab.outlined,
                            contentDescription = tab.label,
                            modifier = Modifier.graphicsLayer {
                                val k = 1f + 0.12f * pop * (1f - pop) * 4f
                                scaleX = k
                                scaleY = k
                            },
                        )
                    },
                    label = if (showLabels) {
                        {
                            Text(
                                tab.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                autoSize = navLabelSize(12.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    } else {
                        null
                    },
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = scheme.onSecondaryContainer,
                        selectedTextColorTopIconPosition = scheme.onSurface,
                        selectedTextColorStartIconPosition = scheme.onSurface,
                        selectedIndicatorColor = scheme.secondaryContainer,
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/**
 * Material 3 Expressive floating toolbar used as the tab bar (as in Tomato): a vibrant pill that
 * floats above the bottom edge, one round toggle button per tab. The selected tab grows into a
 * filled pill that shows its name (when labels are on), the others stay icon only.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTabToolbar(selectedIndex: Int, showLabels: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            // Soft fade under the bar (clear at the top, the page colour at the bottom edge)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    // Only a fade: clear at the top, getting stronger down to the very bottom (no solid band)
                    0f to scheme.surface.copy(alpha = 0f), 0.5f to scheme.surface.copy(alpha = 0.3f),
                    0.8f to scheme.surface.copy(alpha = 0.6f), 1f to scheme.surface.copy(alpha = 0.85f),
                ),
            )
            .padding(top = 20.dp, bottom = bottomInset + 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Narrow phones: icons only, so the five tabs always fit.
        val roomForLabel = maxWidth >= 390.dp
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                toolbarContainerColor = scheme.primaryContainer,
                toolbarContentColor = scheme.onPrimaryContainer,
            ),
        ) {
            for (i in 0 until AppTab.NARROW_COUNT) {
                val tab = AppTab.entries[i]
                val selected = i == selectedIndex
                AppTooltip(tab.label) {
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { onSelect(i) },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                            checkedContainerColor = scheme.primary,
                            checkedContentColor = scheme.onPrimary,
                        ),
                        shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (selected) tab.filled else tab.outlined,
                                contentDescription = tab.label,
                            )
                            AnimatedVisibility(
                                visible = selected && showLabels && roomForLabel,
                                enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                                exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every entry is a full width pill: icon and label inside the same highlight, 52 dp high. */
@Composable
internal fun SideRail(
    selectedIndex: Int,
    collapsed: Boolean,
    railWidth: Dp,
    onSelected: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val labelAlpha by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = tween(200),
        label = "railLabel",
    )
    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (tab in AppTab.entries) {
            val selected = tab.ordinal == selectedIndex
            val container by animateColorAsState(
                targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
                animationSpec = tween(250, easing = M3Motion.EmphasizedDecelerate),
                label = "railPill",
            )
            val content = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            val entry: @Composable () -> Unit = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .m3Clickable(
                            onClick = { onSelected(tab.ordinal) },
                            shape = CircleShape,
                            role = Role.Tab,
                        )
                        .clip(CircleShape)
                        .background(container),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(16.dp))
                        Icon(
                            imageVector = if (selected) tab.filled else tab.outlined,
                            contentDescription = tab.label,
                            tint = content,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = tab.label,
                            color = content,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.width(maxOf(railWidth - 24.dp - 54.dp, 0.dp)).alpha(labelAlpha),
                        )
                    }
                }
            }
            if (collapsed) AppTooltip(tab.label, content = entry) else entry()
        }
    }
}

