package com.healthstats.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.healthstats.app.HealthStatsApp
import com.healthstats.app.MainActivity
import com.healthstats.app.R
import com.healthstats.app.data.health.HealthPermissions
import com.healthstats.app.data.local.SettingsStore.Keys
import com.healthstats.app.util.fmtInt
import com.healthstats.app.widget.HealthWidget
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Runs from time to time while the app is closed: new data, widget, step goal notification. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as HealthStatsApp
        val c = app.container
        return try {
            c.repository.init()
            c.repository.refreshStatus()
            // Without this permission Health Connect refuses every read while the app is closed
            if (HealthPermissions.BACKGROUND in c.repository.grantedNow()) {
                c.repository.syncAndWait()
            }
            HealthWidget.update(app)
            notifyGoal(app)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success() // the next run tries again
        }
    }

    private suspend fun notifyGoal(app: HealthStatsApp) {
        val c = app.container
        val settings = c.settings.flow.first()
        if (!settings.goalNotifications) return
        val today = LocalDate.now()
        val steps = c.repository.state.value.days.lastOrNull { it.epochDay == today.toEpochDay() }?.steps ?: 0
        if (steps < settings.stepGoal || settings.goalNotifiedDay == today.toString()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.set_goal_notif), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(app, 1, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            1,
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_goal)
                .setContentTitle(app.getString(R.string.notif_goal_title))
                .setContentText(app.getString(R.string.notif_goal_text, fmtInt(steps)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        c.settings.set(Keys.GOAL_NOTIFIED_DAY, today.toString())
    }

    companion object {
        private const val CHANNEL = "goal"
        private const val NAME = "health-sync"

        /** Plans or cancels the periodic run, according to the settings. */
        fun schedule(context: Context, enabled: Boolean) {
            try {
                val manager = WorkManager.getInstance(context)
                if (enabled) {
                    manager.enqueueUniquePeriodicWork(
                        NAME, ExistingPeriodicWorkPolicy.KEEP,
                        PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).build(),
                    )
                } else manager.cancelUniqueWork(NAME)
            } catch (e: Exception) {
                // background refresh is a bonus
            }
        }
    }
}
