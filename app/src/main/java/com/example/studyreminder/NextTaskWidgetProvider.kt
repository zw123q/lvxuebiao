package com.example.studyreminder

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZonedDateTime

/** Home-screen widget: next reminder + live countdown + one-tap complete. */
class NextTaskWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_COMPLETE) {
            val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
            val task = TaskRepository(context).getTask(taskId) ?: return
            val today = LocalDate.now()
            if (task.occursOn(today.dayOfWeek.value)) {
                ProgressStore.setCompleted(context, taskId, true, today)
                NotificationHelper.cancelTaskNotifications(context, taskId)
            }
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_WIDGET_COMPLETE = "com.example.studyreminder.action.WIDGET_COMPLETE"
        const val EXTRA_TASK_ID = "widget_task_id"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NextTaskWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_task)
            val now = ZonedDateTime.now()
            val today = now.toLocalDate()
            val tasks = TaskRepository(context).also { it.ensureSeeded() }.getTasks()
            val next = AlarmTimeCalculator.nextPrimary(tasks, now) { task, date ->
                ProgressStore.isCompleted(context, task.id, date)
            }

            val open = PendingIntent.getActivity(
                context,
                6100,
                Intent(context, MainActivity::class.java).apply {
                    action = NotificationHelper.ACTION_OPEN_MAIN
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, open)

            if (next == null) {
                views.setTextViewText(R.id.widgetTitle, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widgetHint, context.getString(R.string.widget_empty_hint))
                views.setViewVisibility(R.id.widgetCountdown, View.GONE)
                views.setViewVisibility(R.id.widgetComplete, View.GONE)
                return views
            }

            val task = next.task
            views.setTextViewText(R.id.widgetTitle, task.title)
            val range = if (task.isStudy) {
                "${formatClock(task.startMinute)}–${formatClock(task.endMinute ?: task.startMinute)}"
            } else {
                formatClock(task.startMinute)
            }
            views.setTextViewText(
                R.id.widgetHint,
                "${dayRelationLabel(next.at, now)}${range} · 距下一项"
            )
            views.setViewVisibility(R.id.widgetCountdown, View.VISIBLE)
            val remaining = (next.at.toInstant().toEpochMilli() - System.currentTimeMillis())
                .coerceAtLeast(0L)
            views.setChronometer(
                R.id.widgetCountdown,
                SystemClock.elapsedRealtime() + remaining,
                "%s",
                true
            )
            views.setChronometerCountDown(R.id.widgetCountdown, true)

            if (next.at.toLocalDate() == today) {
                views.setViewVisibility(R.id.widgetComplete, View.VISIBLE)
                val complete = PendingIntent.getBroadcast(
                    context,
                    6200 + (task.id.hashCode() and 0x3fff),
                    Intent(context, NextTaskWidgetProvider::class.java).apply {
                        action = ACTION_WIDGET_COMPLETE
                        putExtra(EXTRA_TASK_ID, task.id)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetComplete, complete)
            } else {
                views.setViewVisibility(R.id.widgetComplete, View.GONE)
            }
            return views
        }
    }
}
