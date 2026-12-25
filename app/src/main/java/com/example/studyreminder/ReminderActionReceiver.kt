package com.example.studyreminder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate

/** Handles the two notification actions: mark today's task done, or snooze 5 min. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(AlarmScheduler.EXTRA_TASK_ID) ?: return
        val trigger = runCatching {
            TriggerType.valueOf(intent.getStringExtra(AlarmScheduler.EXTRA_TRIGGER).orEmpty())
        }.getOrNull() ?: return
        val task = TaskRepository(context).getTask(taskId) ?: return
        if (!task.enabled || trigger !in task.triggers) return
        ReminderSoundPlayer.stop()

        when (intent.action) {
            ACTION_COMPLETE -> {
                val today = LocalDate.now()
                if (task.occursOn(today.dayOfWeek.value)) {
                    ProgressStore.setCompleted(context, taskId, true, today)
                }
                NotificationHelper.cancelTaskNotifications(context, taskId)
                ReminderLogStore.add(context, task, trigger, ReminderLogStore.EVENT_COMPLETED)
                NextTaskWidgetProvider.updateAll(context)
            }
            ACTION_SNOOZE -> {
                if (!ProgressStore.isCompleted(context, taskId, LocalDate.now())) {
                    NotificationManagerCompat.from(context).cancel(
                        "reminder_${task.id}",
                        NotificationHelper.reminderNotificationId(task, trigger)
                    )
                    AlarmScheduler(context).scheduleSnooze(taskId, trigger, SNOOZE_DELAY_MS)
                    ReminderLogStore.add(context, task, trigger, ReminderLogStore.EVENT_SNOOZED)
                }
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "com.example.studyreminder.action.COMPLETE"
        const val ACTION_SNOOZE = "com.example.studyreminder.action.SNOOZE"
        const val SNOOZE_DELAY_MS = 5 * 60 * 1000L
    }
}
