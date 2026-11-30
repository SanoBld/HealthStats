package com.healthstats.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.util.fmtDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

const val PERIOD_CUSTOM = -1

/** Start (null = since the beginning) and end of a period. [custom] = start/end as epoch days. */
fun rangeOf(period: Int, custom: Pair<Long, Long>?, today: LocalDate = LocalDate.now()): Pair<LocalDate?, LocalDate> = when {
    period > 0 -> today.minusDays(period - 1L) to today
    period == 0 -> null to today
    custom != null -> LocalDate.ofEpochDay(custom.first) to LocalDate.ofEpochDay(custom.second)
    else -> today.minusDays(29) to today
}

/** Period buttons (7 days ... all) plus "Custom", which opens a date range picker. */
@Composable
fun PeriodPicker(
    period: Int,
    onPeriod: (Int) -> Unit,
    custom: Pair<Long, Long>?,
    onCustom: (Pair<Long, Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialog by remember { mutableStateOf(false) }
    val options = listOf(
        7 to stringResource(R.string.charts_7d),
        30 to stringResource(R.string.charts_30d),
        90 to stringResource(R.string.charts_90d),
        365 to stringResource(R.string.charts_1y),
        0 to stringResource(R.string.act_all),
        PERIOD_CUSTOM to stringResource(R.string.period_custom),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ConnectedButtonGroup(options, period, { if (it == PERIOD_CUSTOM) dialog = true else onPeriod(it) })
        if (period == PERIOD_CUSTOM && custom != null) {
            val zone = ZoneId.systemDefault()
            fun ms(day: Long) = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()
            Text(
                fmtDate(ms(custom.first)) + " → " + fmtDate(ms(custom.second)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (dialog) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { dialog = false },
            confirmButton = {
                Button(onClick = {
                    val s = state.selectedStartDateMillis
                    val e = state.selectedEndDateMillis
                    if (s != null) {
                        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        val a = day(s)
                        val b = if (e != null) day(e) else a
                        onCustom(minOf(a, b) to maxOf(a, b))
                        onPeriod(PERIOD_CUSTOM)
                    }
                    dialog = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DateRangePicker(state = state, modifier = Modifier.height(520.dp)) }
    }
}
