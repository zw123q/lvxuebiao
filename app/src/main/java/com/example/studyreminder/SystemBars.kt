package com.example.studyreminder

import android.app.Activity
import androidx.core.view.WindowCompat

/** Adapts system-bar icon brightness to the active theme (glass/paper/dark). */
object SystemBars {
    fun light(activity: Activity) {
        val dark = ThemeManager.isDark(activity)
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}
