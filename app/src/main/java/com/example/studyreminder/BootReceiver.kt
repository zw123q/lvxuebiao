package com.example.studyreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Restores every alarm after boot, app update, or a system clock/timezone
 * change. Alarms do not survive a reboot, so this contract is essential.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        val appContext = context.applicationContext
        val allExact = AlarmScheduler(appContext).scheduleAll()
        // Best-effort: Android 12+ may reject a background FGS start. The
        // alarms are already restored; the keeper will start next time the
        // app is opened in the foreground.
        KeeperController.ensureStarted(appContext)
        Log.d("BootReceiver", "rescheduled after $action; exact=$allExact")
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}
