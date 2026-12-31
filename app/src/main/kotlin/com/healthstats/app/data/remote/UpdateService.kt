package com.healthstats.app.data.remote

import android.os.Build
import com.healthstats.app.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val RELEASES_API = "https://api.github.com/repos/SanoBld/HealthStats/releases"

/** One published version. [apkUrl] is null when the release has no file for this phone. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val isBeta: Boolean = false,
    val date: String = "", // yyyy-MM-dd
)

/** Looks for new versions in the GitHub releases of the project, as LastStats does. */
object UpdateService {
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** A build made by the CI for a branch, not a release. */
    val isDevBuild: Boolean get() = currentVersion.contains("-dev")

    private fun parts(v: String): List<Int> = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    /** A final version also replaces a beta with the same numbers. */
    fun isNewer(latest: String, current: String): Boolean {
        val l = parts(latest)
        val c = parts(current)
        for (i in 0 until 3) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return '-' in current && '-' !in latest
    }

    /** The file built for this processor, else the universal one. Names come from release.yml. */
    fun pickApk(names: List<String>, abis: List<String>): String? =
        (abis + "universal").firstNotNullOfOrNull { abi -> names.firstOrNull { it == "app-$abi-release.apk" } }

    /** The changelog as plain text: no markdown signs, no table of files. */
    fun readable(notes: String): String = notes.lineSequence()
        .takeWhile { it.trim() != "### Android" }
        .map { it.trimEnd() }
        .filterNot { it.startsWith("## ") || it.startsWith("|") || it.startsWith("**Full Changelog**") }
        .joinToString("\n") { it.removePrefix("### ").replace(Regex("^- "), "• ").replace("**", "").replace("`", "") }
        .trim()

    /** The newest release, or null when none is published yet. Throws when GitHub cannot be reached. */
    suspend fun latest(betas: Boolean): UpdateInfo? =
        releases().filter { betas || !it.isBeta }.reduceOrNull { best, next -> if (isNewer(next.version, best.version)) next else best }

    /** Published versions, betas included, newest first. */
    suspend fun releases(): List<UpdateInfo> = withContext(Dispatchers.IO) {
        val connection = URL("$RELEASES_API?per_page=50").openConnection() as HttpURLConnection
        val body = try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "HealthStats")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        Json.parseToJsonElement(body).jsonArray.map { it.jsonObject }
            .filter { !it.flag("draft") }
            .map { release ->
                val assets = release["assets"]?.jsonArray?.map { it.jsonObject }.orEmpty()
                val name = pickApk(assets.map { it.text("name") }, Build.SUPPORTED_ABIS.toList())
                UpdateInfo(
                    version = release.text("tag_name").removePrefix("v"),
                    notes = release.text("body"),
                    pageUrl = release.text("html_url"),
                    apkUrl = assets.firstOrNull { it.text("name") == name }?.text("browser_download_url"),
                    isBeta = release.flag("prerelease"),
                    date = release.text("published_at").take(10),
                )
            }
    }

    private fun JsonObject.text(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.flag(key: String): Boolean = this[key]?.jsonPrimitive?.booleanOrNull == true
}
