package com.example.studyreminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationHelper {

    /**
     * v2 deliberately uses a NEW channel id: a channel's importance, sound and
     * heads-up permission are fixed after creation. Bumping the id guarantees
     * upgraded installs receive the new bundled ringtone and HIGH importance.
     */
    const val CHANNEL_ID = "study_reminders_v2"
    private const val LEGACY_CHANNEL_ID = "study_reminders"
    const val KEEPER_CHANNEL_ID = "study_keeper"
    const val KEEPER_NOTIFICATION_ID = 8000
    const val ACTION_OPEN_MAIN = "com.example.studyreminder.action.OPEN_MAIN"
    const val ACTION_FULL_SCREEN_REMINDER = "com.example.studyreminder.action.FULL_SCREEN_REMINDER"

    private const val TEST_TAG = "test_banner"
    private const val TEST_NOTIFICATION_ID = 9001

    fun builtInSoundUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.lawstudy_chime}")

    /** The user-selected sound, or the bundled chime when none is usable. */
    fun preferredSoundUri(context: Context): Uri {
        val custom = AppPrefs.ringtoneUri(context)?.let(Uri::parse) ?: return builtInSoundUri(context)
        val readable = runCatching {
            context.contentResolver.openAssetFileDescriptor(custom, "r")?.use { true } == true
        }.getOrDefault(false)
        return if (readable) custom else builtInSoundUri(context)
    }

    private fun alarmAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * With "loop for N seconds" the channel is silent and ReminderSoundPlayer
     * plays the chosen sound. Default (0) keeps the reliable channel sound.
     */
    private fun desiredChannelSound(context: Context): Uri? =
        if (AppPrefs.ringDurationSeconds(context) > 0) null else preferredSoundUri(context)

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            return
        }

        val audioAttributes = alarmAudioAttributes()
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 220, 140, 220)
            setShowBadge(true)
            val sound = desiredChannelSound(context)
            if (sound == null) setSound(null, null) else setSound(sound, audioAttributes)
        }
        manager.createNotificationChannel(channel)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
    }

    /**
     * Re-applies the preferred ringtone to the existing channel. Channels keep
     * their importance when recreated; only sound/vibration fields are updated
     * (unless the user has locked that field in system settings).
     */
    fun updateReminderChannelSound(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_description)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 220, 140, 220)
                setShowBadge(true)
                val sound = desiredChannelSound(context)
                if (sound == null) setSound(null, null) else setSound(sound, alarmAudioAttributes())
            }
            manager.createNotificationChannel(channel)
        } else {
            ensureChannel(context)
        }
    }

    /** Low-importance, silent channel for the persistent background-keeper notification. */
    fun ensureKeeperChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(KEEPER_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            KEEPER_CHANNEL_ID,
            context.getString(R.string.keeper_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.keeper_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun buildKeeperNotification(context: Context): Notification {
        ensureKeeperChannel(context)
        return NotificationCompat.Builder(context, KEEPER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.keeper_notification_title))
            .setContentText(context.getString(R.string.keeper_notification_text))
            .setContentIntent(contentIntent(context, fullScreen = false))
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun showReminder(context: Context, task: StudyTask, trigger: TriggerType): Boolean {
        if (!PermissionGate.canPostNotifications(context)) return false
        ensureChannel(context)

        // Keep the task name as the title, but make start / end / pre-start
        // visually distinguishable in the heads-up itself. The completion
        // standard still starts with "完成标准：" and stays in the big-text body.
        val triggerLabel = when (trigger) {
            TriggerType.PRE_START -> "${formatClock(task.startMinute - 5)} 提前 5 分钟"
            TriggerType.START -> if (task.isStudy) {
                "${formatClock(task.startMinute)} 开始"
            } else {
                "${formatClock(task.startMinute)} 到点"
            }
            TriggerType.END -> "${formatClock(task.endMinute ?: task.startMinute)} 结束"
        }
        val content = "$triggerLabel · 完成标准：${task.completionStandard}"
        val tickerText = when (trigger) {
            TriggerType.PRE_START -> if (task.isStudy) {
                "${formatClock(task.startMinute - 5)} · 提前 5 分钟"
            } else {
                "${formatClock(task.startMinute)} · 到点提醒"
            }
            TriggerType.START -> if (task.isStudy) {
                "${formatClock(task.startMinute)} · 开始学习"
            } else {
                "${formatClock(task.startMinute)} · 到点提醒"
            }
            TriggerType.END -> "${formatClock(task.endMinute ?: task.startMinute)} · 学习结束"
        }

        val normalIntent = contentIntent(context, fullScreen = false)
        val builder = baseBuilder(context, task.title, content, tickerText)
            .setContentIntent(normalIntent)

        if (task.fullScreen) {
            builder.setFullScreenIntent(contentIntent(context, fullScreen = true), true)
        }

        builder.addAction(
            R.drawable.ic_check_circle,
            context.getString(R.string.action_mark_done),
            reminderActionIntent(context, task.id, trigger, ReminderActionReceiver.ACTION_COMPLETE)
        )
        builder.addAction(
            R.drawable.ic_clock,
            context.getString(R.string.action_snooze_5),
            reminderActionIntent(context, task.id, trigger, ReminderActionReceiver.ACTION_SNOOZE)
        )

        val id = reminderNotificationId(task, trigger)
        NotificationManagerCompat.from(context).notify("reminder_${task.id}", id, builder.build())
        return true
    }

    /** Used by the 3-second self-test; also supports the optional looped ring. */
    fun playConfiguredRing(context: Context) {
        ReminderSoundPlayer.play(context)
    }

    fun reminderNotificationId(task: StudyTask, trigger: TriggerType): Int =
        reminderNotificationId(task.id, trigger)

    fun reminderNotificationId(taskId: String, trigger: TriggerType): Int =
        ((taskId.hashCode() and 0x7fffffff) % 100000) * 10 + trigger.ordinal

    fun cancelTaskNotifications(context: Context, taskId: String) {
        val manager = NotificationManagerCompat.from(context)
        TriggerType.values().forEach { trigger ->
            manager.cancel("reminder_$taskId", reminderNotificationId(taskId, trigger))
        }
    }

    private fun reminderActionIntent(
        context: Context,
        taskId: String,
        trigger: TriggerType,
        action: String
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
            putExtra(AlarmScheduler.EXTRA_TRIGGER, trigger.name)
        }
        val requestCode = 30000 + ((taskId.hashCode() and 0xffff) * 4) +
            (trigger.ordinal * 2) + if (action == ReminderActionReceiver.ACTION_SNOOZE) 1 else 0
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showTest(context: Context, title: String, content: String) {
        if (!PermissionGate.canPostNotifications(context)) return
        ensureChannel(context)
        val builder = baseBuilder(context, title, content, "测试大横幅 · 3 秒后弹出")
            .setContentIntent(contentIntent(context, fullScreen = false))
        NotificationManagerCompat.from(context).notify(TEST_TAG, TEST_NOTIFICATION_ID, builder.build())
        ReminderSoundPlayer.play(context)
    }

    private fun baseBuilder(
        context: Context,
        title: String,
        content: String,
        tickerText: String
    ): NotificationCompat.Builder {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setColor(ContextCompat.getColor(context, R.color.iris))
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
        if (tickerText.isNotBlank()) builder.setTicker(tickerText)
        return builder
    }

    private fun contentIntent(context: Context, fullScreen: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = if (fullScreen) ACTION_FULL_SCREEN_REMINDER else ACTION_OPEN_MAIN
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            if (fullScreen) 7001 else 7000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
