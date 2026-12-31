package com.healthstats.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.healthstats.app.HealthStatsApp
import com.healthstats.app.MainActivity
import com.healthstats.app.R
import com.healthstats.app.util.fmtDistance
import com.healthstats.app.util.fmtInt
import com.healthstats.app.util.fmtKcal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Home screen widget: today's steps and goal, distance and energy. */
class HealthWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext as HealthStatsApp
        app.container.scope.launch {
            try {
                update(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Redraws every copy of the widget with the saved data. Never throws. */
        suspend fun update(context: Context) {
            try {
                val app = context.applicationContext as HealthStatsApp
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, HealthWidget::class.java))
                if (ids.isEmpty()) return
                val container = app.container
                container.repository.init()
                val settings = container.settings.flow.first()
                val today = container.repository.state.value.days.lastOrNull { it.epochDay == LocalDate.now().toEpochDay() }
                val steps = today?.steps ?: 0
                val goal = settings.stepGoal.coerceAtLeast(1)
                val views = RemoteViews(app.packageName, R.layout.widget_health)
                views.setTextViewText(R.id.widget_steps, fmtInt(steps))
                views.setTextViewText(R.id.widget_goal, app.getString(R.string.home_goal, fmtInt(goal)))
                views.setProgressBar(R.id.widget_progress, goal, minOf(steps, goal), false)
                views.setTextViewText(
                    R.id.widget_extra,
                    listOfNotNull(
                        today?.distanceM?.takeIf { it > 0 }?.let { fmtDistance(it) },
                        today?.kcal?.takeIf { it > 0 }?.let { fmtKcal(it) },
                    ).joinToString(" · "),
                )
                val open = PendingIntent.getActivity(
                    app, 0, Intent(app, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(ids, views)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // a widget that does not refresh must never close the app
            }
        }
    }
}
