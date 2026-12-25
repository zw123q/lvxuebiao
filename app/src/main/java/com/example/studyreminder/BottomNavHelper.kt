package com.example.studyreminder

import android.content.Context
import android.content.Intent
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Shared three-tab bottom bar. The design keeps the same bar on 今日 and 导入;
 * 设置 opens the task editor directly (which has its own back button and save bar).
 */
object BottomNavHelper {
    const val TAB_TODAY = 0
    const val TAB_IMPORT = 1
    const val TAB_SETTINGS = 2

    fun bind(activity: AppCompatActivity, activeTab: Int) {
        style(
            activity,
            activity.findViewById(R.id.navToday),
            activity.findViewById(R.id.navTodayIconWrap),
            activity.findViewById(R.id.navTodayIcon),
            activity.findViewById(R.id.navTodayLabel),
            activeTab == TAB_TODAY
        )
        style(
            activity,
            activity.findViewById(R.id.navImport),
            activity.findViewById(R.id.navImportIconWrap),
            activity.findViewById(R.id.navImportIcon),
            activity.findViewById(R.id.navImportLabel),
            activeTab == TAB_IMPORT
        )
        style(
            activity,
            activity.findViewById(R.id.navSettings),
            activity.findViewById(R.id.navSettingsIconWrap),
            activity.findViewById(R.id.navSettingsIcon),
            activity.findViewById(R.id.navSettingsLabel),
            activeTab == TAB_SETTINGS
        )

        activity.findViewById<View>(R.id.navToday).setOnClickListener {
            if (activeTab != TAB_TODAY) {
                val intent = Intent(activity, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                activity.startActivity(intent)
            }
        }
        activity.findViewById<View>(R.id.navImport).setOnClickListener {
            if (activeTab != TAB_IMPORT) {
                val intent = Intent(activity, ImportActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                activity.startActivity(intent)
            }
        }
        activity.findViewById<View>(R.id.navSettings).setOnClickListener {
            if (activeTab != TAB_SETTINGS) {
                val intent = Intent(activity, PreferencesActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                activity.startActivity(intent)
            }
        }
    }

    private fun style(
        context: Context,
        item: View,
        iconWrap: View,
        icon: ImageView,
        label: TextView,
        active: Boolean
    ) {
        val color = ContextCompat.getColor(
            context,
            if (active) R.color.nav_active_icon else R.color.nav_inactive
        )
        icon.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        iconWrap.setBackgroundResource(if (active) R.drawable.bg_nav_active else 0)
        label.setTextColor(
            ContextCompat.getColor(context, if (active) R.color.ink else R.color.nav_inactive)
        )
        label.typeface = Typeface.create(
            if (active) "sans-serif" else "sans-serif-medium",
            if (active) Typeface.BOLD else Typeface.NORMAL
        )
        item.isSelected = active
        if (iconWrap is LinearLayout) {
            iconWrap.elevation = 0f
        }
    }
}
