package com.example.studyreminder

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

/** Starts/stops the optional background keeper without leaking exceptions upward. */
object KeeperController {
    private const val TAG = "KeeperController"

    fun ensureStarted(context: Context) {
        if (AppPrefs.isKeeperEnabled(context)) start(context)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        AppPrefs.setKeeperEnabled(context, enabled)
        if (enabled) start(context) else stop(context)
    }

    private fun start(context: Context) {
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ReminderKeeperService::class.java)
            )
        } catch (exception: RuntimeException) {
            // Starting a foreground service from the background is restricted
            // on newer Android releases. Alarms remain scheduled; the service
            // will start next time MainActivity is brought to the foreground.
            Log.w(TAG, "Could not start keeper service in this state", exception)
        }
    }

    private fun stop(context: Context) {
        context.stopService(Intent(context, ReminderKeeperService::class.java))
    }
}
