package com.example.studyreminder

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat

/**
 * Foreground "background keeper" service (specialUse FGS type on Android 14).
 *
 * Alarms themselves are owned by AlarmManager and survive without a service.
 * This extra layer keeps the app process alive, keeps the exact alarms
 * refreshed, and shows a quiet ongoing notification while the user chooses
 * background running.
 */
class ReminderKeeperService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            AlarmScheduler(this@ReminderKeeperService).scheduleAll()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        NotificationHelper.ensureChannel(this)
        NotificationHelper.ensureKeeperChannel(this)
        startInForeground()
        AlarmScheduler(this).scheduleAll()
        handler.postDelayed(refresh, REFRESH_INTERVAL_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationHelper.ensureKeeperChannel(this)
        startInForeground()
        return START_STICKY
    }

    private fun startInForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationHelper.KEEPER_NOTIFICATION_ID,
            NotificationHelper.buildKeeperNotification(this),
            type
        )
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val REFRESH_INTERVAL_MS = 15 * 60 * 1000L

        @Volatile
        var running: Boolean = false
            private set
    }
}
