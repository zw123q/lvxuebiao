package com.example.studyreminder

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Reliability centre: live permission self-check + the local reminder history. */
class ReminderLogActivity : BaseActivity() {
    private lateinit var logContainer: LinearLayout
    private lateinit var logEmpty: TextView
    private lateinit var clearButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        setContentView(R.layout.activity_reminder_log)
        highlightPhrase(
            findViewById(R.id.reliabilityHeadline),
            getString(R.string.reminder_log_headline),
            "有迹可循。"
        )
        logContainer = findViewById(R.id.reminderLogContainer)
        logEmpty = findViewById(R.id.reminderLogEmpty)
        clearButton = findViewById(R.id.clearLogButton)
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        findViewById<View>(R.id.openBrandGuideButton).setOnClickListener {
            startActivity(android.content.Intent(this, BrandSetupActivity::class.java))
        }
        findViewById<View>(R.id.openPermissionCenterButton).setOnClickListener {
            startActivity(android.content.Intent(this, PermissionGuideActivity::class.java))
        }
        clearButton.setOnClickListener { confirmClear() }
    }

    override fun onResume() {
        super.onResume()
        if (::logContainer.isInitialized) refresh()
    }

    private fun refresh() {
        NotificationHelper.ensureChannel(this)
        val tasks = TaskRepository(this).also { it.ensureSeeded() }.getTasks()
        val useFullScreen = tasks.any { it.fullScreen }
        val checks = listOf(
            "通知权限" to PermissionGate.canPostNotifications(this),
            "提醒横幅渠道" to (PermissionGate.channelEnabled(this) && PermissionGate.channelIsHigh(this)),
            "精确闹钟" to PermissionGate.canExactAlarm(this),
            "全屏通知" to (!useFullScreen || PermissionGate.canUseFullScreenIntent(this)),
            "电池优化" to PermissionGate.isIgnoringBatteryOptimizations(this),
            "勿扰例外" to PermissionGate.isDndAccessGranted(this),
            "后台守护" to AppPrefs.isKeeperEnabled(this)
        )
        val todo = checks.count { !it.second }
        findViewById<TextView>(R.id.reliabilitySummaryTitle).text =
            if (todo == 0) getString(R.string.reminder_log_summary_ok)
            else getString(R.string.reminder_log_summary_todo, todo)
        findViewById<TextView>(R.id.reliabilitySummaryDetail).text =
            if (todo == 0) getString(R.string.reminder_log_summary_detail_ok)
            else getString(R.string.reminder_log_summary_detail_todo)
        findViewById<TextView>(R.id.reliabilityChecks).text = checks.joinToString("\n") { (label, ok) ->
            if (ok) "✓ $label：正常" else "！ $label：待处理"
        } + "\n\n全屏强提醒：${tasks.count { it.fullScreen }} 条任务开启"

        val logs = ReminderLogStore.all(this)
        logContainer.removeAllViews()
        logEmpty.visibility = if (logs.isEmpty()) View.VISIBLE else View.GONE
        clearButton.visibility = if (logs.isEmpty()) View.GONE else View.VISIBLE
        logs.forEach { entry ->
            val row = layoutInflater.inflate(R.layout.item_reminder_log, logContainer, false)
            row.findViewById<TextView>(R.id.logTitle).text = entry.title
            row.findViewById<TextView>(R.id.logMeta).text =
                "${ReminderLogStore.formattedTime(entry.at)} · ${ReminderLogStore.triggerLabel(entry.trigger)}"
            val event = row.findViewById<TextView>(R.id.logEvent)
            event.text = ReminderLogStore.eventLabel(entry.event)
            event.setTextColor(
                ContextCompat.getColor(
                    this,
                    when (entry.event) {
                        ReminderLogStore.EVENT_NO_PERMISSION -> R.color.alert
                        ReminderLogStore.EVENT_SKIPPED_DONE -> R.color.muted
                        ReminderLogStore.EVENT_SNOOZED -> R.color.iris_deep
                        else -> R.color.success
                    }
                )
            )
            logContainer.addView(row)
        }
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reminder_log_clear_title)
            .setMessage(R.string.reminder_log_clear_msg)
            .setPositiveButton(R.string.reminder_log_clear_confirm) { _, _ ->
                ReminderLogStore.clear(this)
                Toast.makeText(this, R.string.reminder_log_cleared, Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
