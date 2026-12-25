package com.example.studyreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.time.LocalDate

/**
 * Every fired alarm posts one high-priority reminder notification and then
 * computes and schedules the next occurrence of that same trigger.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_REMINDER) return
        val taskId = intent.getStringExtra(AlarmScheduler.EXTRA_TASK_ID) ?: return
        val trigger = runCatching {
            TriggerType.valueOf(intent.getStringExtra(AlarmScheduler.EXTRA_TRIGGER).orEmpty())
        }.getOrNull() ?: return

        val appContext = context.applicationContext
        val task = TaskRepository(appContext).getTask(taskId) ?: return
        if (!task.enabled || trigger !in task.triggers) return

        val snooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        val alreadyDone = ProgressStore.isCompleted(appContext, task.id, LocalDate.now())
        if (!alreadyDone) {
            val shown = NotificationHelper.showReminder(appContext, task, trigger)
            if (shown) {
                ReminderSoundPlayer.play(appContext)
                ReminderLogStore.add(appContext, task, trigger, ReminderLogStore.EVENT_SHOWN)
                Log.d("ReminderReceiver", "fired ${task.id} $trigger")
            } else {
                ReminderLogStore.add(appContext, task, trigger, ReminderLogStore.EVENT_NO_PERMISSION)
                Log.d("ReminderReceiver", "not shown ${task.id} $trigger; notifications unavailable")
            }
        } else {
            NotificationHelper.cancelTaskNotifications(appContext, task.id)
            ReminderLogStore.add(appContext, task, trigger, ReminderLogStore.EVENT_SKIPPED_DONE)
            Log.d("ReminderReceiver", "skipped ${task.id} $trigger; already done")
        }
        if (!snooze) AlarmScheduler(appContext).scheduleNext(task.id, trigger)
        NextTaskWidgetProvider.updateAll(appContext)
    }
}
