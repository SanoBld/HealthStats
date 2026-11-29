package com.healthstats.app

import android.app.Application
import com.healthstats.app.data.AppContainer
import org.osmdroid.config.Configuration
import java.io.File

class HealthStatsApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Save the last crash in a file: Settings > About shows it, so the bug can be found
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(filesDir, "last_crash.txt").writeText("${java.util.Date()} · thread ${thread.name}\n" + android.util.Log.getStackTraceString(error))
            } catch (e: Exception) {
                // nothing more to do
            }
            previous?.uncaughtException(thread, error)
        }
        // OpenStreetMap needs a user agent, and the map cache goes in the app cache folder (no storage permission)
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        File(cacheDir, "osmdroid/tiles").mkdirs()
    }
}
