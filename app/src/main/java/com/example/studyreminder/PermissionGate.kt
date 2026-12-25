package com.example.studyreminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Single place that answers the permission questions used across screens. */
object PermissionGate {

    fun notificationsRuntimeGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun canPostNotifications(context: Context): Boolean =
        notificationsRuntimeGranted(context) && notificationsEnabled(context)

    /**
     * Returns the channel importance, creating the channel first when needed.
     */
    fun channelImportance(context: Context): Int {
        NotificationHelper.ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.getNotificationChannel(NotificationHelper.CHANNEL_ID)?.importance
            ?: NotificationManager.IMPORTANCE_NONE
    }

    fun channelEnabled(context: Context): Boolean =
        channelImportance(context) != NotificationManager.IMPORTANCE_NONE

    fun channelIsHigh(context: Context): Boolean =
        channelImportance(context) >= NotificationManager.IMPORTANCE_HIGH

    fun canExactAlarm(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java)
        return manager.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.canUseFullScreenIntent()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val manager = context.getSystemService(PowerManager::class.java)
        return manager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDndAccessGranted(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.isNotificationPolicyAccessGranted
    }
}
