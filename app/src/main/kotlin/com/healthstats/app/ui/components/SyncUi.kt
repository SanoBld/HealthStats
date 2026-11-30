package com.healthstats.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.ui.theme.CookieShape
import com.healthstats.app.ui.theme.spatialSpring

/**
 * The app's only loading logo: an official wavy circular progress ring (Material 3 Expressive) around
 * the official morphing-shapes loader, with the percentage. Small sizes show the ring and the number only.
 */
@Composable
fun CookieLoader(progress: Float?, modifier: Modifier = Modifier, size: Dp = 96.dp) {
    val shown by animateFloatAsState(progress ?: 0f, animationSpec = spatialSpring(), label = "progress")
    val pct = (shown.coerceIn(0f, 1f) * 100).toInt()
    val big = size >= 100.dp
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (progress != null) {
            CircularWavyProgressIndicator(progress = { shown.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize())
        } else {
            CircularWavyProgressIndicator(modifier = Modifier.fillMaxSize())
        }
        if (big) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LoadingIndicator(Modifier.size(size * 0.34f))
                if (progress != null) Text("$pct %", style = MaterialTheme.typography.titleMedium)
            }
        } else if (progress != null) {
            Text(
                "$pct",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** The app sets this to "open the sync details page"; tapping a loader calls it. */
val LocalOpenSync = androidx.compose.runtime.compositionLocalOf<() -> Unit> { {} }

/** Loader that fills the page, used only when the page has nothing to show yet. */
@Composable
fun FullLoader(progress: Float?, text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            val open = LocalOpenSync.current
            CookieLoader(progress, size = 140.dp, modifier = Modifier.clip(CircleShape).clickable { open() })
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Top bar action: small loader while syncing, refresh button otherwise. Hidden when the page shows [FullLoader]. */
@Composable
fun RowScope.SyncAction(health: HealthState, hidden: Boolean, onSync: () -> Unit) {
    if (hidden) return
    if (health.syncing) {
        val open = LocalOpenSync.current
        CookieLoader(health.progress, size = 44.dp, modifier = Modifier.padding(end = 8.dp).clip(CircleShape).clickable { open() })
    } else if (health.permitted) {
        IconButton(onClick = onSync) { Icon(Icons.Rounded.Refresh, stringResource(R.string.sync_now)) }
    }
}

/** What the sync is doing right now. */
@Composable
fun syncText(h: HealthState): String = when (h.loadingStage) {
    1 -> stringResource(R.string.sync_reading)
    2 -> stringResource(R.string.sync_daily)
    3 -> stringResource(R.string.sync_body)
    4 -> stringResource(R.string.sync_stats, h.statsDone, h.statsTotal)
    else -> ""
}
