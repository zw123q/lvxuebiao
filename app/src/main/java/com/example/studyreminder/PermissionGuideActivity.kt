package com.example.studyreminder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class PermissionGuideActivity : BaseActivity() {

    private enum class Key { NOTIFICATION, BANNER, LOCK, EXACT, DND, BATTERY, AUTOSTART, FULLSCREEN }

    private data class RowDef(
        val key: Key,
        val icon: Int,
        val title: Int,
        val desc: Int
    )

    private data class Status(
        val text: Int,
        val background: Int,
        val color: Int
    )

    private val rows = LinkedHashMap<Key, View>()
    private lateinit var repository: TaskRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        setContentView(R.layout.activity_permission_guide)
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        renderRows()
    }

    private fun renderRows() {
        val notificationContainer = findViewById<LinearLayout>(R.id.notificationContainer)
        val backgroundContainer = findViewById<LinearLayout>(R.id.backgroundContainer)
        val notificationRows = listOf(
            RowDef(Key.NOTIFICATION, R.drawable.ic_bell, R.string.permission_notification_title, R.string.permission_notification_desc),
            RowDef(Key.BANNER, R.drawable.ic_banner, R.string.permission_banner_title, R.string.permission_banner_desc),
            RowDef(Key.LOCK, R.drawable.ic_lock, R.string.permission_lock_title, R.string.permission_lock_desc),
            RowDef(Key.EXACT, R.drawable.ic_clock, R.string.permission_exact_title, R.string.permission_exact_desc),
            RowDef(Key.DND, R.drawable.ic_moon, R.string.permission_dnd_title, R.string.permission_dnd_desc)
        )
        val backgroundRows = listOf(
            RowDef(Key.BATTERY, R.drawable.ic_battery, R.string.permission_battery_title, R.string.permission_battery_desc),
            RowDef(Key.AUTOSTART, R.drawable.ic_power, R.string.permission_autostart_title, R.string.permission_autostart_desc),
            RowDef(Key.FULLSCREEN, R.drawable.ic_phone, R.string.permission_fullscreen_title, R.string.permission_fullscreen_desc)
        )
        notificationRows.forEach { addRow(notificationContainer, it) }
        backgroundRows.forEach { addRow(backgroundContainer, it) }
    }

    private fun addRow(container: LinearLayout, def: RowDef) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_permission, container, false)
        row.findViewById<ImageView>(R.id.permissionIcon).apply {
            setImageResource(def.icon)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@PermissionGuideActivity, R.color.iris))
        }
        row.findViewById<TextView>(R.id.permissionTitle).setText(def.title)
        row.findViewById<TextView>(R.id.permissionDesc).setText(def.desc)
        row.setOnClickListener { onRowClicked(def.key) }
        rows[def.key] = row
        container.addView(row)
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
        // Returning from a system settings page may have changed exact-alarm access.
        AlarmScheduler(this).scheduleAll()
    }

    private fun refreshStatuses() {
        setStatus(Key.NOTIFICATION, statusForNotification())
        setStatus(Key.BANNER, statusForBanner())
        setStatus(Key.LOCK, Status(R.string.permission_status_confirm, R.drawable.bg_pill_iris, R.color.iris_deep))
        setStatus(Key.EXACT, statusForExact())
        setStatus(Key.DND, statusForDnd())
        setStatus(Key.BATTERY, statusForBattery())
        setStatus(Key.AUTOSTART, Status(R.string.permission_status_autostart, R.drawable.bg_pill_iris, R.color.iris_deep))
        setStatus(Key.FULLSCREEN, statusForFullscreen())
    }

    private fun statusForNotification(): Status {
        val ready = PermissionGate.canPostNotifications(this)
        return if (ready) {
            Status(R.string.permission_status_allowed, R.drawable.bg_pill_ok, R.color.success)
        } else {
            Status(R.string.permission_status_go, R.drawable.bg_pill_alert, R.color.alert)
        }
    }

    private fun statusForBanner(): Status = when {
        PermissionGate.channelIsHigh(this) ->
            Status(R.string.permission_status_channel_ok, R.drawable.bg_pill_ok, R.color.success)
        PermissionGate.channelEnabled(this) ->
            Status(R.string.permission_status_channel_low, R.drawable.bg_pill_alert, R.color.alert)
        else ->
            Status(R.string.permission_status_channel_off, R.drawable.bg_pill_alert, R.color.alert)
    }

    private fun statusForExact(): Status =
        if (PermissionGate.canExactAlarm(this)) {
            Status(R.string.permission_status_exact_ok, R.drawable.bg_pill_ok, R.color.success)
        } else {
            Status(R.string.permission_status_exact_fallback, R.drawable.bg_pill_alert, R.color.alert)
        }

    private fun statusForDnd(): Status =
        if (PermissionGate.isDndAccessGranted(this)) {
            Status(R.string.permission_status_dnd_ok, R.drawable.bg_pill_ok, R.color.success)
        } else {
            Status(R.string.permission_status_dnd_off, R.drawable.bg_pill_alert, R.color.alert)
        }

    private fun statusForBattery(): Status =
        if (PermissionGate.isIgnoringBatteryOptimizations(this)) {
            Status(R.string.permission_status_battery_ok, R.drawable.bg_pill_ok, R.color.success)
        } else {
            Status(R.string.permission_status_battery_off, R.drawable.bg_pill_alert, R.color.alert)
        }

    private fun statusForFullscreen(): Status =
        if (PermissionGate.canUseFullScreenIntent(this)) {
            Status(R.string.permission_status_fullscreen_ok, R.drawable.bg_pill_ok, R.color.success)
        } else {
            Status(R.string.permission_status_fullscreen_off, R.drawable.bg_pill_iris, R.color.iris_deep)
        }

    private fun setStatus(key: Key, status: Status) {
        val view = rows[key]?.findViewById<TextView>(R.id.permissionStatus) ?: return
        view.setText(status.text)
        view.setBackgroundResource(status.background)
        view.setTextColor(ContextCompat.getColor(this, status.color))
    }

    private fun onRowClicked(key: Key) {
        when (key) {
            Key.NOTIFICATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionGate.notificationsRuntimeGranted(this)
                ) {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        REQUEST_NOTIFICATION
                    )
                } else {
                    openAppNotificationSettings()
                }
            }
            Key.BANNER -> openChannelSettings()
            Key.LOCK -> {
                Toast.makeText(this, "请在系统通知设置中允许锁屏通知", Toast.LENGTH_SHORT).show()
                openAppNotificationSettings()
            }
            Key.EXACT -> openExactAlarmSettings()
            Key.DND -> openNotificationPolicySettings()
            Key.BATTERY -> requestIgnoreBatteryOptimizations()
            Key.AUTOSTART -> showAutostartDialog()
            Key.FULLSCREEN -> openFullScreenIntentSettings()
        }
    }

    private fun openAppNotificationSettings() {
        startSafely(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    private fun openChannelSettings() {
        NotificationHelper.ensureChannel(this)
        startSafely(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID)
        )
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        startSafely(
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun openNotificationPolicySettings() {
        startSafely(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (PermissionGate.isIgnoringBatteryOptimizations(this)) {
            startSafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_battery_dialog_title)
            .setMessage(R.string.permission_battery_dialog_message)
            .setPositiveButton(R.string.go_settings) { _, _ ->
                val request = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                startSafely(request, fallback)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showAutostartDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_autostart_dialog_title)
            .setMessage(R.string.permission_autostart_dialog_message)
            .setPositiveButton(R.string.permission_open_app_details) { _, _ ->
                startSafely(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startSafely(
                Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:$packageName")
                ),
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        } else {
            startSafely(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }

    private fun startSafely(intent: Intent, fallback: Intent? = null) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            if (fallback != null) {
                try {
                    startActivity(fallback)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
            }
        } catch (_: SecurityException) {
            Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATION) {
            if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.toast_test_denied, Toast.LENGTH_SHORT).show()
            }
            refreshStatuses()
            AlarmScheduler(this).scheduleAll()
        }
    }

    companion object {
        private const val REQUEST_NOTIFICATION = 4201
    }
}
