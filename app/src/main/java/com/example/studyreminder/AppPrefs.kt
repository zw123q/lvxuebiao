package com.example.studyreminder

import android.content.Context
import android.content.SharedPreferences

/**
 * App-wide preferences. Task data lives in TaskRepository; this file holds
 * display and background-service preferences only.
 */
object AppPrefs {
    const val NAME = "lawstudy_prefs"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_KEEPER = "keeper_enabled"
    private const val KEY_TUTORIAL = "tutorial_seen"
    private const val KEY_BRAND_SETUP = "brand_setup_seen"
    private const val KEY_BRAND_APPLIED = "brand_profile_applied"
    private const val KEY_RINGTONE = "ringtone_uri"
    private const val KEY_RING_DURATION = "ring_duration_seconds"

    const val THEME_GLASS = "glass"
    const val THEME_PAPER = "paper"
    const val THEME_SYSTEM = "system"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun theme(context: Context): String =
        prefs(context).getString(KEY_THEME, THEME_GLASS) ?: THEME_GLASS

    fun setTheme(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_THEME, mode).apply()
    }

    /** Background keeper is on by default so the "律学表" promise works right away. */
    fun isKeeperEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEPER, true)

    fun setKeeperEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEPER, enabled).apply()
    }

    fun isTutorialSeen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TUTORIAL, false)

    fun setTutorialSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_TUTORIAL, true).apply()
    }

    fun isBrandSetupSeen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BRAND_SETUP, false)

    fun setBrandSetupSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_BRAND_SETUP, true).apply()
    }

    /** Which brand profile has already had its in-app defaults applied. */
    fun appliedBrandProfile(context: Context): String =
        prefs(context).getString(KEY_BRAND_APPLIED, "") ?: ""

    fun markBrandProfileApplied(context: Context, id: String) {
        prefs(context).edit().putString(KEY_BRAND_APPLIED, id).apply()
    }

    /** null / blank means the bundled three-note chime. */
    fun ringtoneUri(context: Context): String? =
        prefs(context).getString(KEY_RINGTONE, null)?.takeIf { it.isNotBlank() }

    fun setRingtoneUri(context: Context, uri: String?) {
        val editor = prefs(context).edit()
        if (uri.isNullOrBlank()) editor.remove(KEY_RINGTONE) else editor.putString(KEY_RINGTONE, uri)
        editor.apply()
    }

    /** How long the optional looped vibration/ringtone service runs. */
    fun ringDurationSeconds(context: Context): Int =
        prefs(context).getInt(KEY_RING_DURATION, 0).coerceIn(0, 60)

    fun setRingDurationSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_RING_DURATION, seconds.coerceIn(0, 60)).apply()
    }
}
