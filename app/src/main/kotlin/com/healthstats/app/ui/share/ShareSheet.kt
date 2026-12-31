package com.healthstats.app.ui.share

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.ExperimentalComposeUiApi
import com.healthstats.app.data.model.Metric
import com.healthstats.app.data.model.seriesOf
import com.healthstats.app.util.fmtMetric
import com.healthstats.app.data.health.HealthState
import java.time.LocalDate
import java.time.ZoneId
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.data.model.Workout
import com.healthstats.app.util.elevationOf
import com.healthstats.app.util.fmtDate
import com.healthstats.app.util.fmtDistance
import com.healthstats.app.util.fmtDuration
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtKcal
import com.healthstats.app.util.fmtPace
import com.healthstats.app.util.fmtSpeed
import com.healthstats.app.util.fmtTime
import com.healthstats.app.util.gpxOf
import com.healthstats.app.util.thin
import com.healthstats.app.util.trimEnds
import kotlinx.coroutines.launch

private const val HIDDEN_METERS = 200.0

private val FootTypes = setOf(56, 57, 79, 37)

/** One value the person can show or hide on the picture. */
private class Choice(val key: String, val label: String, val value: String)

/** Picture of one workout. */
@Composable
fun ShareSheet(workout: Workout, route: List<RoutePoint>, onDismiss: () -> Unit) {
    val lDistance = stringResource(R.string.detail_distance)
    val lDuration = stringResource(R.string.detail_duration)
    val lPace = stringResource(R.string.detail_pace)
    val lSpeed = stringResource(R.string.detail_speed)
    val lKcal = stringResource(R.string.detail_kcal)
    val lSteps = stringResource(R.string.detail_steps)
    val lHr = stringResource(R.string.detail_hr_avg)
    val lMax = stringResource(R.string.detail_hr_max)
    val lGain = stringResource(R.string.detail_gain)
    val elevation = remember(route) { elevationOf(route) }
    val choices = buildList {
        if (workout.distanceM > 0) add(Choice("distance", lDistance, fmtDistance(workout.distanceM)))
        add(Choice("duration", lDuration, fmtDuration(workout.durationSec)))
        if (workout.type in FootTypes) workout.paceMinKm?.let { add(Choice("pace", lPace, fmtPace(it))) }
        else workout.speedKmh?.let { add(Choice("pace", lSpeed, fmtSpeed(it))) }
        elevation?.let { add(Choice("elevation", lGain, "+${it.first.toInt()} m")) }
        if (workout.kcal > 0) add(Choice("kcal", lKcal, fmtKcal(workout.kcal)))
        if (workout.hrAvg > 0) add(Choice("hr", lHr, "${workout.hrAvg} bpm"))
        if (workout.hrMax > 0) add(Choice("hrmax", lMax, "${workout.hrMax} bpm"))
        if (workout.steps > 0) add(Choice("steps", lSteps, fmtInt(workout.steps)))
    }
    val sportName = workout.sport.name
    val title = workout.title.ifEmpty { sportName }
    PictureSheet(
        R.string.share_title, title, workout.start, fmtDate(workout.start) + " · " + fmtTime(workout.start),
        choices, listOf("title", "date", "distance", "duration", "pace"), route, onDismiss,
    )
}

/** Picture of one day: rings values, sleep, heart. Sleep and heart stay off until asked for. */
@Composable
fun DayShareSheet(health: HealthState, day: LocalDate, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    fun valueOf(m: Metric) = seriesOf(m, health.days, health.metrics, health.workouts, zone = zone)
        .lastOrNull { it.epochDay == day.toEpochDay() }?.value
    val choices = mutableListOf<Choice>()
    listOf(
        "steps" to Metric.Steps, "distance" to Metric.Distance, "duration" to Metric.ExerciseMinutes,
        "kcal" to Metric.Calories, "sleep" to Metric.Sleep, "hr" to Metric.RestingHr,
    ).forEach { (key, m) ->
        valueOf(m)?.let { choices.add(Choice(key, stringResource(m.label), fmtMetric(m, it))) }
    }
    val millis = day.atStartOfDay(zone).toInstant().toEpochMilli()
    PictureSheet(
        R.string.share_day, stringResource(R.string.share_day_name), millis, fmtDate(millis),
        choices, listOf("title", "date", "steps", "distance", "duration"), emptyList(), onDismiss,
    )
}

/**
 * Prepare a picture: format (story, post), background (map, colour, own photo, sticker),
 * which data appears. Health data is off until asked for.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun PictureSheet(
    heading: Int,
    title: String,
    key: Long,
    subtitle: String,
    choices: List<Choice>,
    initial: List<String>,
    route: List<RoutePoint>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasRoute = route.size >= 2
    var format by rememberSaveable { mutableStateOf(ShareFormat.Story) }
    var background by rememberSaveable { mutableStateOf(if (hasRoute) ShareBackground.Map else ShareBackground.Color) }
    var chosen by rememberSaveable { mutableStateOf(initial) }
    var hideEnds by rememberSaveable { mutableStateOf(false) }
    var showRoute by rememberSaveable { mutableStateOf(true) }
    var photoUri by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    var photo by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var result by remember { mutableStateOf<ShareResult?>(null) }
    var rendering by remember { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoUri = uri
            background = ShareBackground.Photo
        } else if (photoUri == null) {
            background = if (hasRoute) ShareBackground.Map else ShareBackground.Color
        }
    }
    LaunchedEffect(photoUri) { photo = photoUri?.let { loadPhoto(context, it) } }

    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val shownRoute = remember(route, hideEnds, showRoute) {
        if (!showRoute) emptyList()
        else thin(if (hideEnds) trimEnds(route, HIDDEN_METERS) else route, 2000)
            .filter { it.lat.isFinite() && it.lng.isFinite() && kotlin.math.abs(it.lat) <= 85.0 && kotlin.math.abs(it.lng) <= 180.0 }
    }

    // Redrawn at each change; the previous drawing is cancelled
    LaunchedEffect(format, background, chosen, shownRoute, photo, accent, retry, key, choices.map { it.value }) {
        rendering = true
        result = try {
            renderShare(
                context,
                ShareSpec(
                    format, background, accent,
                    title = if ("title" in chosen) title else "",
                    subtitle = if ("date" in chosen) subtitle else "",
                    stats = choices.filter { it.key in chosen }.map { ShareStat(it.label, it.value) },
                    route = shownRoute,
                    photo = photo,
                ),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
        rendering = false
    }

    fun toggle(key: String) {
        chosen = if (key in chosen) chosen - key else chosen + key
    }

    fun withPicture(action: suspend (android.graphics.Bitmap) -> Boolean) {
        val bitmap = result?.bitmap ?: return
        if (busy) return
        busy = true
        scope.launch {
            val ok = try { action(bitmap) } catch (e: Exception) { false }
            if (!ok) Toast.makeText(context, R.string.share_failed, Toast.LENGTH_LONG).show()
            busy = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).semantics { testTagsAsResourceId = true }.testTag("share_sheet").padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(heading), style = MaterialTheme.typography.headlineSmall)
            // Smaller on a phone held sideways, so the choices stay in reach
            val previewHeight = minOf(380, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 55 / 100)
            Box(Modifier.fillMaxWidth().height(previewHeight.dp), contentAlignment = Alignment.Center) {
                result?.let {
                    Image(
                        it.bitmap.asImageBitmap(),
                        stringResource(R.string.share_preview),
                        Modifier.fillMaxSize().testTag("share_preview")
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit,
                    )
                }
                if (rendering) CircularProgressIndicator()
            }
            if (result?.mapMissing == true && !rendering) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.share_map_missing), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
                }
            }

            Label(R.string.share_format)
            Chips {
                listOf(ShareFormat.Story to R.string.share_story, ShareFormat.Portrait to R.string.share_portrait, ShareFormat.Square to R.string.share_square).forEach { (f, l) ->
                    FilterChip(format == f, { format = f }, { Text(stringResource(l)) }, Modifier.testTag("format_${f.name}"))
                }
            }
            Label(R.string.share_background)
            Chips {
                val options = buildList {
                    if (hasRoute) { add(ShareBackground.Map to R.string.share_bg_map); add(ShareBackground.DarkMap to R.string.share_bg_dark_map) }
                    add(ShareBackground.Color to R.string.share_bg_color)
                    add(ShareBackground.Photo to R.string.share_bg_photo)
                    add(ShareBackground.Sticker to R.string.share_bg_sticker)
                }
                options.forEach { (b, l) ->
                    FilterChip(
                        background == b,
                        {
                            if (b == ShareBackground.Photo && (photoUri == null || background == b)) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            background = b
                        },
                        { Text(stringResource(l)) },
                        Modifier.testTag("bg_${b.name}"),
                    )
                }
            }
            Label(R.string.share_data)
            Chips {
                FilterChip("title" in chosen, { toggle("title") }, { Text(stringResource(R.string.share_show_title)) })
                FilterChip("date" in chosen, { toggle("date") }, { Text(stringResource(R.string.share_show_date)) })
                choices.forEach { c -> FilterChip(c.key in chosen, { toggle(c.key) }, { Text(c.label) }, Modifier.testTag("data_${c.key}")) }
            }
            if (hasRoute) {
                Label(R.string.share_route)
                Chips {
                    FilterChip(showRoute, { showRoute = !showRoute }, { Text(stringResource(R.string.share_show_route)) })
                    FilterChip(hideEnds, { hideEnds = !hideEnds }, { Text(stringResource(R.string.share_hide_ends)) }, Modifier.testTag("hide_ends"), enabled = showRoute)
                }
            }

            val ready = result != null && !rendering && !busy
            val instagram = remember { isInstalled(context, INSTAGRAM) }
            if (instagram) {
                Button(
                    onClick = { withPicture { sendFile(context, writePicture(context, it), "image/png", INSTAGRAM) } },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.share_instagram)) }
            }
            Button(
                onClick = { withPicture { sendFile(context, writePicture(context, it), "image/png") } },
                enabled = ready,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("share_send"),
            ) { Text(stringResource(R.string.share_send)) }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                FilledTonalButton(
                    onClick = {
                        withPicture {
                            val ok = saveToGallery(context, it)
                            if (ok) Toast.makeText(context, R.string.share_saved, Toast.LENGTH_SHORT).show()
                            ok
                        }
                    },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("share_save"),
                ) { Text(stringResource(R.string.share_save)) }
            }
            if (hasRoute) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val points = if (hideEnds) trimEnds(route, HIDDEN_METERS) else route
                            val ok = try {
                                sendFile(context, writeGpx(context, gpxOf(title, points)), "application/gpx+xml")
                            } catch (e: Exception) { false }
                            if (!ok) Toast.makeText(context, R.string.share_failed, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.share_gpx)) }
            }
        }
    }
}

@Composable
private fun Label(id: Int) = Text(stringResource(id), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
