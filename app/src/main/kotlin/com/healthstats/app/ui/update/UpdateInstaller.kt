package com.healthstats.app.ui.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Downloads a release APK into the cache and hands it to the system installer. */
object UpdateInstaller {

    /** Returns the complete, checked file. Throws when the download fails or the file is not this app. */
    suspend fun download(context: Context, url: String, version: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "HealthStats-${version.filter { it.isLetterOrDigit() || it in ".-" }}.apk")
            // Older downloads are of no use any more
            dir.listFiles()?.filter { it != target }?.forEach { it.delete() }
            if (target.exists() && isThisApp(context, target)) return@withContext target
            val part = File(dir, target.name + ".part")
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", "HealthStats")
                check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
                val total = connection.contentLengthLong
                var done = 0L
                connection.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
                check(total <= 0 || done == total) { "incomplete" }
            } finally {
                connection.disconnect()
            }
            check(part.renameTo(target)) { "rename" }
            check(isThisApp(context, target)) { "not this app" }
            target
        }

    private fun isThisApp(context: Context, apk: File): Boolean =
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.packageName == context.packageName

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** The system shows its own confirmation; Android refuses a file signed with another key. */
    fun install(context: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}
