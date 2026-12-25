package com.example.studyreminder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/**
 * Optional long ring (5–60 seconds). Only active when the user picked a
 * duration > 0; the notification channel is then silent. At 0 (default) the
 * channel's own notification sound plays once, exactly like the previous
 * releases.
 */
object ReminderSoundPlayer {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private val stopTask = Runnable { stop() }

    @Synchronized
    fun play(context: Context) {
        val seconds = AppPrefs.ringDurationSeconds(context)
        if (seconds <= 0) return
        stop()
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            next.setDataSource(context, NotificationHelper.preferredSoundUri(context))
            next.isLooping = true
            next.prepare()
            next.start()
            player = next
            handler.postDelayed(stopTask, seconds * 1000L)
        } catch (_: Exception) {
            runCatching { next.release() }
        }
    }

    @Synchronized
    fun stop() {
        handler.removeCallbacks(stopTask)
        player?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        player = null
    }
}
