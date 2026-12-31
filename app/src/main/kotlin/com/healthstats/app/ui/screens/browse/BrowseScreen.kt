package com.healthstats.app.ui.screens.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthPermissions
import com.healthstats.app.data.health.HealthState
import com.healthstats.app.data.local.AppSettings
import com.healthstats.app.data.model.Category
import com.healthstats.app.data.model.DayPoint
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.ui.components.AppScreen
import com.healthstats.app.ui.components.EmptyState
import com.healthstats.app.ui.m3.M3SearchField
import com.healthstats.app.ui.theme.groupedShape
import com.healthstats.app.ui.theme.m3Clickable
import com.healthstats.app.util.fmtDate
import com.healthstats.app.util.fmtPoint
import java.time.LocalDate
import java.time.ZoneId

/** "Today", "Yesterday" or the date of a day. */
@Composable
fun dayLabel(epochDay: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (epochDay) {
        today -> stringResource(R.string.home_stamp_today)
        today - 1 -> stringResource(R.string.yesterday)
        else -> fmtDate(LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
}

private class Row_(val metric: Metric, val last: DayPoint?, val name: String, val allowed: Boolean)

/**
 * Every kind of data, by family (the "Browse" page of Apple Health). Data that exists comes first;
 * the rest stays listed, with why it is empty, so nothing is silently missing.
 */
@Composable
fun BrowseScreen(
    settings: AppSettings,
    health: HealthState,
    onOpenMetric: (Metric) -> Unit,
    onConnect: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showEmpty by rememberSaveable { mutableStateOf(false) }
    val ctx = LocalContext.current
    val names = remember(ctx.resources.configuration) { Metric.entries.associateWith { ctx.getString(it.label) } }
    val rows = remember(health.days, health.metrics, health.workouts, health.granted, settings.heightCm, names) {
        Metric.entries.map { m ->
            val perm = HealthPermissions.of(m)
            Row_(
                m,
                seriesOf(m, health.days, health.metrics, health.workouts, settings.heightCm).lastOrNull(),
                names.getValue(m),
                perm == null || perm in health.granted,
            )
        }
    }
    val q = query.trim()
    val shown = rows.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
    val withData = shown.filter { it.last != null }
    // A search also looks into the empty ones: typing a name must always find it
    val empty = shown.filter { it.last == null }

    AppScreen(stringResource(R.string.nav_browse)) { inner ->
        LazyColumn(
            Modifier.padding(inner).testTag("browse_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "search") {
                M3SearchField(stringResource(R.string.browse_search), { query = it }, initial = query, padding = PaddingValues(bottom = 8.dp))
            }
            Category.entries.forEach { cat ->
                val list = withData.filter { it.metric.category == cat }
                if (list.isNotEmpty()) {
                    item(key = "h_${cat.name}") { CategoryHeader(cat) }
                    itemsIndexed(list, key = { _, r -> r.metric.id }) { i, r ->
                        MetricRow(r.metric, r.name, fmtPoint(r.metric, r.last!!), dayLabel(r.last.epochDay), i, list.size) { onOpenMetric(r.metric) }
                    }
                }
            }
            if (empty.isNotEmpty()) {
                if (q.isEmpty()) item(key = "toggle_empty") {
                    TextButton(onClick = { showEmpty = !showEmpty }, modifier = Modifier.padding(top = 8.dp).testTag("toggle_empty")) {
                        Text(stringResource(if (showEmpty) R.string.browse_hide_empty else R.string.browse_show_empty, empty.size))
                    }
                }
                if (showEmpty || q.isNotEmpty()) {
                    itemsIndexed(empty, key = { _, r -> "e_" + r.metric.id }) { i, r ->
                        val why = stringResource(if (r.allowed) R.string.browse_no_data else R.string.browse_not_allowed)
                        MetricRow(r.metric, r.name, "", why, i, empty.size) {
                            if (r.allowed) onOpenMetric(r.metric) else onConnect()
                        }
                    }
                }
            }
            if (shown.isEmpty()) item { EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.browse_nothing)) }
        }
    }
}

@Composable
private fun CategoryHeader(cat: Category) {
    Row(
        Modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(cat.icon, null, tint = cat.color)
        Text(stringResource(cat.label), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun MetricRow(metric: Metric, name: String, value: String, sub: String, index: Int, count: Int, onClick: () -> Unit) {
    val shape = groupedShape(index, count)
    Surface(
        Modifier.fillMaxWidth().m3Clickable(onClick = onClick, shape = shape).testTag("metric_" + metric.id),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(metric.color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(metric.icon, null, Modifier.size(22.dp), tint = if (value.isEmpty()) Color.Gray else metric.color)
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleMedium)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
