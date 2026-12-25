package com.example.studyreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.ZonedDateTime

/**
 * Schedules the exact reminders. Every trigger gets its own requestCode:
 * PRE_START -> base + 0, START -> base + 1, END -> base + 2, where
 * base = 2000 + taskIndex * 10. That keeps all three reminders from
 * overwriting each other and also keeps different tasks separate.
 *
 * On Android 12+ without "alarms & reminders" access, the scheduler falls
 * back to setAndAllowWhileIdle so reminders are preserved (possibly delayed).
 */
class AlarmScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val repository = TaskRepository(appContext)
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    fun scheduleAll(): Boolean {
        val tasks = repository.getTasks()
        val now = ZonedDateTime.now()
        var allExact = true
        tasks.forEachIndexed { index, task ->
            task.triggers.forEach { trigger ->
                if (!scheduleOne(index, task, trigger, now)) allExact = false
            }
        }
        // CRUD can shrink the task list. Clear request-code slots above the new
        // size so removed tasks don't leave orphan alarms behind.
        for (index in tasks.size until MAX_TASK_SLOTS) {
            TriggerType.values().forEach { trigger ->
                alarmManager.cancel(stalePendingIntent(index, trigger))
            }
        }
        NextTaskWidgetProvider.updateAll(appContext)
        return allExact
    }

    /** One-off re-alert five minutes later; it itself doesn't schedule again. */
    fun scheduleSnooze(taskId: String, trigger: TriggerType, delayMs: Long) {
        val task = repository.getTask(taskId) ?: return
        if (!task.enabled || trigger !in task.triggers) return
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TRIGGER, trigger.name)
            putExtra(EXTRA_SNOOZE, true)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            40000 + ((taskId.hashCode() and 0x7fff) * 4) + trigger.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = System.currentTimeMillis() + delayMs
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
        }
    }

    /**
     * Called by ReminderReceiver after a reminder fires. Only the trigger that
     * just fired needs its next occurrence scheduled; other triggers keep their
     * already scheduled PendingIntents.
     */
    fun scheduleNext(taskId: String, trigger: TriggerType) {
        val tasks = repository.getTasks()
        val index = tasks.indexOfFirst { it.id == taskId }
        if (index < 0) return
        val task = tasks[index]
        if (!task.enabled || trigger !in task.triggers) return
        scheduleOne(index, task, trigger, ZonedDateTime.now())
    }

    private fun scheduleOne(
        index: Int,
        task: StudyTask,
        trigger: TriggerType,
        now: ZonedDateTime
    ): Boolean {
        val pendingIntent = pendingIntent(index, task, trigger)
        if (!task.enabled || trigger !in task.triggers) {
            alarmManager.cancel(pendingIntent)
            return canScheduleExact()
        }

        val next = AlarmTimeCalculator.nextTrigger(task, trigger, now)
        if (next == null) {
            alarmManager.cancel(pendingIntent)
            return canScheduleExact()
        }

        val triggerAtMillis = next.toInstant().toEpochMilli()
        if (canScheduleExact()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                Log.d(TAG, "exact ${task.id} $trigger at $next")
                return true
            } catch (exception: SecurityException) {
                Log.w(TAG, "exact alarm permission was revoked; falling back", exception)
            }
        }

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
        Log.d(TAG, "fallback ${task.id} $trigger at $next")
        return false
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun pendingIntent(index: Int, task: StudyTask, trigger: TriggerType): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_TRIGGER, trigger.name)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(index, trigger),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Only the request code/action/component matter for cancel(); extras may differ. */
    private fun stalePendingIntent(index: Int, trigger: TriggerType): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(EXTRA_TRIGGER, trigger.name)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(index, trigger),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "AlarmScheduler"
        const val ACTION_REMINDER = "com.example.studyreminder.action.REMINDER"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TRIGGER = "extra_trigger"
        const val EXTRA_SNOOZE = "extra_snooze"
        private const val MAX_TASK_SLOTS = 100

        fun requestCodeFor(taskIndex: Int, trigger: TriggerType): Int =
            2000 + taskIndex * 10 + trigger.ordinal
    }
}
