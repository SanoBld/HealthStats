package com.healthstats.app.ui.update

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.ExperimentalComposeUiApi
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import com.healthstats.app.data.remote.UpdateInfo
import com.healthstats.app.data.remote.UpdateService
import com.healthstats.app.ui.m3.SettingActionRow
import com.healthstats.app.ui.m3.SettingItem
import com.healthstats.app.ui.m3.SettingSwitchRow
import com.healthstats.app.ui.m3.SettingTile
import com.healthstats.app.ui.m3.SettingsGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The automatic check runs once per start of the app, not at every rotation. */
private var checkedThisRun = false

/** At start: offers the new version when there is one. Silent when offline. */
@Composable
fun AutoUpdatePrompt(enabled: Boolean, betas: Boolean) {
    var version by rememberSaveable { mutableStateOf("") }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    LaunchedEffect(enabled) {
        if (!enabled || UpdateService.isDevBuild || (checkedThisRun && version.isEmpty())) return@LaunchedEffect
        checkedThisRun = true
        update = try {
            UpdateService.latest(betas)?.takeIf { UpdateService.isNewer(it.version, UpdateService.currentVersion) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        version = update?.version.orEmpty()
    }
    update?.let { UpdateSheet(it) { update = null; version = "" } }
}

private enum class CheckState { Idle, Checking, UpToDate, None, Failed }

/** The "Updates" page of the settings. */
@Composable
fun UpdateSettings(auto: Boolean, betas: Boolean, onAuto: (Boolean) -> Unit, onBetas: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(CheckState.Idle) }
    var found by remember { mutableStateOf<UpdateInfo?>(null) }
    var shown by remember { mutableStateOf(false) }

    val status = when (state) {
        CheckState.Idle -> found?.let { stringResource(R.string.up_available, it.version) }
            ?: stringResource(R.string.set_version, UpdateService.currentVersion)
        CheckState.Checking -> stringResource(R.string.up_checking)
        CheckState.UpToDate -> stringResource(R.string.up_latest, UpdateService.currentVersion)
        CheckState.None -> stringResource(R.string.up_none)
        CheckState.Failed -> stringResource(R.string.up_check_failed)
    }
    SettingsGroup(
        stringResource(R.string.set_updates),
        listOf<SettingItem>(
            {
                SettingActionRow(
                    Icons.Rounded.SystemUpdate, stringResource(R.string.up_check),
                    {
                        if (state != CheckState.Checking) scope.launch {
                            state = CheckState.Checking
                            found = null
                            state = try {
                                val latest = UpdateService.latest(betas)
                                when {
                                    latest == null -> CheckState.None
                                    // A development build can always go to the published version
                                    UpdateService.isDevBuild || UpdateService.isNewer(latest.version, UpdateService.currentVersion) -> {
                                        found = latest
                                        shown = true
                                        CheckState.Idle
                                    }
                                    else -> CheckState.UpToDate
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                CheckState.Failed
                            }
                        }
                    },
                    status,
                    modifier = Modifier.testTag("check_update"),
                )
            },
            { SettingSwitchRow(Icons.Rounded.SystemUpdate, stringResource(R.string.up_auto), auto, onAuto, stringResource(R.string.up_auto_sub)) },
            { SettingSwitchRow(Icons.Rounded.Science, stringResource(R.string.up_betas), betas, onBetas, stringResource(R.string.up_betas_sub)) },
        ),
    )
    VersionHistory()
    found?.takeIf { shown }?.let { UpdateSheet(it) { shown = false } }
}

/** Every published version with its changelog, as in LastStats: tap one to read it all. */
@Composable
private fun VersionHistory() {
    var releases by remember { mutableStateOf<List<UpdateInfo>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try {
            releases = UpdateService.releases()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val list = releases
    val rows: List<SettingItem> = when {
        failed -> listOf<SettingItem>({ SettingTile(stringResource(R.string.up_check_failed), icon = Icons.Rounded.History) })
        list == null -> listOf<SettingItem>({ SettingTile(stringResource(R.string.up_checking), icon = Icons.Rounded.History) })
        list.isEmpty() -> listOf<SettingItem>({ SettingTile(stringResource(R.string.up_none), icon = Icons.Rounded.History) })
        else -> list.map { release ->
            val row: SettingItem = {
                val tags = listOfNotNull(
                    release.date.ifEmpty { null },
                    if (release.isBeta) "BETA" else null,
                    if (release.version == UpdateService.currentVersion) stringResource(R.string.up_installed) else null,
                ).joinToString(" · ")
                val notes = UpdateService.readable(release.notes)
                SettingTile(
                    "v${release.version}",
                    icon = Icons.Rounded.History,
                    subtitle = if (open == release.version && notes.isNotEmpty()) "$tags\n\n$notes" else tags,
                    onClick = { open = if (open == release.version) "" else release.version },
                )
            }
            row
        }
    }
    SettingsGroup(stringResource(R.string.up_history), rows)
}

private enum class Phase { Offer, Downloading, Permission, Failed }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun UpdateSheet(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(Phase.Offer) }
    var progress by remember { mutableFloatStateOf(0f) }
    val scheme = MaterialTheme.colorScheme

    fun openPage() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl))) }
        onDismiss()
    }

    fun install() {
        val url = info.apkUrl ?: return openPage()
        if (phase == Phase.Downloading) return
        phase = Phase.Downloading
        progress = 0f
        scope.launch {
            phase = try {
                val apk = UpdateInstaller.download(context, url, info.version) { progress = it }
                when {
                    !UpdateInstaller.canInstall(context) -> Phase.Permission
                    UpdateInstaller.install(context, apk) -> Phase.Offer
                    else -> Phase.Failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Phase.Failed
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp, 8.dp, 24.dp, 24.dp).semantics { testTagsAsResourceId = true }.testTag("update_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = scheme.primary, modifier = Modifier.height(40.dp))
            Text(stringResource(R.string.up_available, info.version), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            val body = when (phase) {
                Phase.Permission -> stringResource(R.string.up_permission)
                Phase.Failed -> stringResource(R.string.up_failed)
                else -> UpdateService.readable(info.notes).take(1500)
            }
            if (body.isNotEmpty()) Text(
                body,
                Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            if (phase == Phase.Downloading) {
                LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
            } else {
                if (phase == Phase.Permission) {
                    Button(onClick = { UpdateInstaller.openInstallSettings(context) }, Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(R.string.up_allow))
                    }
                }
                Button(onClick = { install() }, Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(if (info.apkUrl == null) R.string.up_open_page else R.string.up_install))
                }
                if (phase == Phase.Failed) TextButton(onClick = { openPage() }) { Text(stringResource(R.string.up_open_page)) }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.up_later)) }
        }
    }
}
