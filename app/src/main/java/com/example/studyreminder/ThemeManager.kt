package com.example.studyreminder

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate

/**
 * Three theme choices:
 *  - glass: cool glass, light resources (default)
 *  - paper: warm paper/ink/lime, light resources under the -television UI mode
 *    qualifier. UI_MODE_TYPE_TELEVISION is used only as a private resource
 *    slot so paper can coexist with a real night resource set. The activity
 *    stays a normal portrait phone screen; platform widgets stay light.
 *  - system: follows the phone's light/dark setting. The night resource set
 *    is a true dark palette based on the glass theme.
 */
object ThemeManager {

    fun isPaper(context: Context): Boolean = AppPrefs.theme(context) == AppPrefs.THEME_PAPER

    fun isSystem(context: Context): Boolean = AppPrefs.theme(context) == AppPrefs.THEME_SYSTEM

    fun isDark(context: Context): Boolean =
        isSystem(context) &&
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /**
     * Creates the per-activity context that selects the paper resource slot.
     * Night bits are left to AppCompatDelegate so "follow system" still works.
     */
    fun wrap(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        val type = if (AppPrefs.theme(base) == AppPrefs.THEME_PAPER) {
            Configuration.UI_MODE_TYPE_TELEVISION
        } else {
            Configuration.UI_MODE_TYPE_NORMAL
        }
        config.uiMode = (config.uiMode and Configuration.UI_MODE_TYPE_MASK.inv()) or type
        return base.createConfigurationContext(config)
    }

    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            if (isSystem(context)) AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    /**
     * Saves the choice and recreates the current screen. The explicit recreate
     * also covers glass <-> paper where the night mode does not change.
     */
    fun select(activity: Activity, mode: String) {
        if (AppPrefs.theme(activity) == mode) return
        AppPrefs.setTheme(activity, mode)
        applySaved(activity)
        activity.recreate()
    }
}
