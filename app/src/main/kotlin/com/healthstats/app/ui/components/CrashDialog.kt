package com.healthstats.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.healthstats.app.R
import java.io.File

/** After a crash, the next start shows what happened, so it can be copied and sent. */
@Composable
fun LastCrashDialog() {
    val ctx = LocalContext.current
    val file = remember { File(ctx.filesDir, "last_crash.txt") }
    var text by remember { mutableStateOf(try { if (file.exists()) file.readText().take(3500) else null } catch (e: Exception) { null }) }
    val t = text ?: return
    if (t.isBlank()) return
    AlertDialog(
        onDismissRequest = { },
        title = { Text(stringResource(R.string.set_crash)) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Text(t, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("crash", t))
            }) { Text(stringResource(R.string.set_crash_copy)) }
        },
        dismissButton = {
            TextButton(onClick = {
                try { file.delete() } catch (e: Exception) { /* ignore */ }
                text = null
            }) { Text(stringResource(R.string.set_crash_clear)) }
        },
    )
}
