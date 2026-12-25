package com.example.studyreminder

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Every screen goes through the same theme resource wrapper. */
abstract class BaseActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // AppCompat's day/night overlay replaces the UI-mode type from
        // attachBaseContext. Re-apply the paper resource slot after it ran and
        // before the subclass inflates its content.
        if (AppPrefs.theme(this) == AppPrefs.THEME_PAPER) {
            @Suppress("DEPRECATION")
            val forced = Configuration(resources.configuration).apply {
                // Paper is always a light theme, even when the phone is in
                // night mode. Forcing NO also keeps -night resources out.
                uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
            }
            @Suppress("DEPRECATION")
            resources.updateConfiguration(forced, resources.displayMetrics)
        }
    }
}
