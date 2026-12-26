package com.example.studyreminder

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Every screen goes through the same theme resource wrapper. */
abstract class BaseActivity : AppCompatActivity() {
    /**
     * Detects a theme change made while this activity was in the back stack.
     * Glass and paper both use light resources, so AppCompat does not recreate
     * other activities automatically when switching between them.
     */
    private var themeSignature: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // AppCompat's day/night overlay replaces the UI-mode type from
        // attachBaseContext, and a previous paper screen can leave the shared
        // Resources config in the television slot. Re-apply the exact slot for
        // every theme, not only paper: after glass -> paper -> glass the
        // activity was recreated correctly but kept reading paper resources.
        val currentUiMode = resources.configuration.uiMode
        val targetUiMode = when (AppPrefs.theme(this)) {
            AppPrefs.THEME_PAPER ->
                Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
            AppPrefs.THEME_SYSTEM ->
                (currentUiMode and Configuration.UI_MODE_NIGHT_MASK) or
                    Configuration.UI_MODE_TYPE_NORMAL
            else ->
                Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_NO
        }
        @Suppress("DEPRECATION")
        val forced = Configuration(resources.configuration).apply { uiMode = targetUiMode }
        @Suppress("DEPRECATION")
        resources.updateConfiguration(forced, resources.displayMetrics)
        themeSignature = currentThemeSignature()
    }

    private fun currentThemeSignature(): String {
        return "${AppPrefs.theme(this)}:${resources.configuration.uiMode}"
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing || isDestroyed) return
        val current = currentThemeSignature()
        if (themeSignature != null && themeSignature != current) {
            // Rebuild every stopped screen when it comes back: previously only
            // the current screen was recreated, leaving a glass header above
            // task rows that had already re-rendered with paper resources.
            themeSignature = current
            recreate()
        }
    }
}
