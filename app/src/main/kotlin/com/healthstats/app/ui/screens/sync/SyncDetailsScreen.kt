package com.healthstats.app.ui.screens.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.health.SyncLogLine
import com.healthstats.app.ui.components.AppScreen
import com.healthstats.app.ui.components.BigPillButton
import com.healthstats.app.ui.components.CookieLoader
import com.healthstats.app.ui.components.ErrorCard
import com.healthstats.app.ui.components.syncText
import com.healthstats.app.util.fmtDateTime
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtTimeSec

private enum class StepState { Done, Current, Pending }

/** What the sync is doing right now: steps, how much was found, and a journal of what happened. */
@Composable
fun SyncDetailsScreen(
    health: HealthState,
    onBack: () -> Unit,
    onSync: () -> Unit,
    onFullResync: () -> Unit,
    onCancel: () -> Unit,
) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val m = health.metrics
    val finished = !health.syncing && health.lastSync > 0

    fun stateOf(step: Int): StepState = when {
        finished -> StepState.Done
        health.syncing && health.loadingStage > step -> StepState.Done
        health.syncing && health.loadingStage == step -> StepState.Current
        else -> StepState.Pending
    }

    val steps = listOf(
        Triple(R.string.sync_step1, 1, fmtInt(health.workouts.size)),
        Triple(R.string.sync_step2, 2, fmtInt(health.days.size)),
        Triple(
            R.string.sync_step3, 3,
            listOf(m.sleep.size, m.restingHr.size, m.weight.size, m.hrv.size, m.spo2.size, m.vo2.size, m.hrDays.size).sum().let { fmtInt(it) },
        ),
        Triple(R.string.sync_step4, 4, if (health.statsTotal > 0) "${health.statsDone} / ${health.statsTotal}" else "—"),
    )
    val label = syncText(health)

    AppScreen(stringResource(R.string.sync_page_title), onBack = onBack) { inner ->
        LazyColumn(
            Modifier.padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (health.syncing) {
                        CookieLoader(health.progress, size = 170.dp)
                        Text(label, style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.sync_up_to_date), style = MaterialTheme.typography.titleLarge)
                        if (health.lastSync > 0) {
                            Text(
                                stringResource(R.string.last_sync, fmtDateTime(health.lastSync)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            health.error?.let { e ->
                item {
                    ErrorCard(
                        if (e.timeout) stringResource(R.string.err_timeout) else stringResource(R.string.err_other, e.detail),
                        onRetry = onSync,
                    )
                }
            }

            item {
                Text(
                    if (health.syncIncremental && health.syncSince > 0) stringResource(R.string.sync_mode_incremental, fmtDateTime(health.syncSince))
                    else stringResource(R.string.sync_mode_full),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.sync_steps), style = MaterialTheme.typography.titleLarge)
                        steps.forEach { (res, step, count) ->
                            val st = stateOf(step)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Icon(
                                    when (st) {
                                        StepState.Done -> Icons.Rounded.CheckCircle
                                        StepState.Current -> Icons.Rounded.PlayCircle
                                        StepState.Pending -> Icons.Rounded.RadioButtonUnchecked
                                    },
                                    null,
                                    Modifier.size(26.dp),
                                    tint = if (st == StepState.Pending) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                )
                                Text(stringResource(res), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Text(count, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (health.syncing) {
                        BigPillButton(stringResource(R.string.sync_stop), onCancel, tonal = true)
                    } else if (health.permitted) {
                        BigPillButton(stringResource(R.string.sync_now), onSync)
                        TextButton(onClick = onFullResync) { Text(stringResource(R.string.set_full_resync)) }
                    }
                }
            }

            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.sync_log), style = MaterialTheme.typography.titleLarge)
                        if (health.syncLog.isEmpty()) {
                            Text(stringResource(R.string.sync_log_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        health.syncLog.forEach { l ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(fmtTimeSec(l.time), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(logText(l), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun logText(l: SyncLogLine): String = when (l.code) {
    SyncLogLine.START_FULL -> stringResource(R.string.log_start_full)
    SyncLogLine.START_INCREMENTAL -> stringResource(R.string.log_start_incremental)
    SyncLogLine.WORKOUTS -> stringResource(R.string.log_workouts, l.a)
    SyncLogLine.DAYS -> stringResource(R.string.log_days, l.a)
    SyncLogLine.METRICS -> stringResource(R.string.log_metrics, l.a, l.b)
    SyncLogLine.STATS -> stringResource(R.string.log_stats, l.b)
    SyncLogLine.DONE -> stringResource(R.string.log_done)
    SyncLogLine.ERROR -> stringResource(R.string.log_error, l.text)
    SyncLogLine.CANCELLED -> stringResource(R.string.log_cancelled)
    else -> ""
}
