package com.example.studyreminder

import android.content.Intent
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The bottom-nav "设置" destination. The per-task editor is still
 * SettingsActivity; this hub owns app-level choices (theme, background keeper,
 * tutorial, permissions) and gives every task an easy editing entry.
 */
class PreferencesActivity : BaseActivity() {

    private lateinit var repository: TaskRepository
    private lateinit var planTitleHub: TextView
    private lateinit var planSourceHub: TextView
    private lateinit var themeGlass: View
    private lateinit var themePaper: View
    private lateinit var themeSystem: View
    private lateinit var themeGlassState: TextView
    private lateinit var themePaperState: TextView
    private lateinit var themeSystemState: TextView
    private lateinit var keeperSwitch: SoftSwitch
    private lateinit var keeperStatus: TextView
    private lateinit var hubTasksCount: TextView
    private lateinit var hubTasksContainer: LinearLayout
    private lateinit var brandRowSub: TextView

    private var bindingKeeper = false
    private var chimePlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        setContentView(R.layout.activity_preferences)
        highlightPhrase(findViewById(R.id.prefHeadline), getString(R.string.pref_headline), "调好提醒。")
        bindViews()
        BottomNavHelper.bind(this, BottomNavHelper.TAB_SETTINGS)
        setupActions()
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        repository.ensureSeeded()
        refreshUi()
        if (AppPrefs.isKeeperEnabled(this)) KeeperController.ensureStarted(this)
    }

    override fun onStop() {
        releaseChime()
        super.onStop()
    }

    private fun bindViews() {
        planTitleHub = findViewById(R.id.planTitleHub)
        planSourceHub = findViewById(R.id.planSourceHub)
        themeGlass = findViewById(R.id.themeGlass)
        themePaper = findViewById(R.id.themePaper)
        themeSystem = findViewById(R.id.themeSystem)
        themeGlassState = findViewById(R.id.themeGlassState)
        themePaperState = findViewById(R.id.themePaperState)
        themeSystemState = findViewById(R.id.themeSystemState)
        keeperSwitch = findViewById(R.id.keeperSwitch)
        keeperStatus = findViewById(R.id.keeperStatus)
        hubTasksCount = findViewById(R.id.hubTasksCount)
        hubTasksContainer = findViewById(R.id.hubTasksContainer)
        brandRowSub = findViewById(R.id.brandRowSub)
    }

    private fun setupActions() {
        findViewById<View>(R.id.planCard).setOnClickListener {
            startActivity(Intent(this, ImportActivity::class.java))
        }
        findViewById<View>(R.id.statsRow).setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }
        findViewById<View>(R.id.plansRow).setOnClickListener {
            startActivity(Intent(this, PlansActivity::class.java))
        }
        findViewById<View>(R.id.brandRow).setOnClickListener {
            startActivity(Intent(this, BrandSetupActivity::class.java))
        }
        findViewById<View>(R.id.newTaskButton).setOnClickListener {
            startActivity(
                Intent(this, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.EXTRA_NEW_TASK, true)
            )
        }
        themeGlass.setOnClickListener { selectTheme(AppPrefs.THEME_GLASS) }
        themePaper.setOnClickListener { selectTheme(AppPrefs.THEME_PAPER) }
        themeSystem.setOnClickListener { selectTheme(AppPrefs.THEME_SYSTEM) }
        findViewById<View>(R.id.permissionRow).setOnClickListener {
            startActivity(Intent(this, PermissionGuideActivity::class.java))
        }
        findViewById<View>(R.id.reliabilityRow).setOnClickListener {
            startActivity(Intent(this, ReminderLogActivity::class.java))
        }
        findViewById<View>(R.id.soundRow).setOnClickListener { showSoundMenu() }
        findViewById<View>(R.id.widgetRow).setOnClickListener { requestWidgetPin() }
        findViewById<View>(R.id.tutorialRow).setOnClickListener {
            startActivity(Intent(this, TutorialActivity::class.java))
        }
        keeperSwitch.setOnCheckedChangeListener { checked ->
            if (bindingKeeper) return@setOnCheckedChangeListener
            KeeperController.setEnabled(this, checked)
            updateKeeperStatus()
        }
    }

    private fun refreshUi() {
        planTitleHub.text = repository.getPlanTitle()
        planSourceHub.text = getString(R.string.pref_plan_source, repository.getPlanSource())
        brandRowSub.text = BrandProfileDetector.detect(this).systemName
        refreshThemeCards()
        refreshKeeper()
        renderTasks()
    }

    private fun refreshThemeCards() {
        val mode = AppPrefs.theme(this)
        styleThemeCard(themeGlass, themeGlassState, mode == AppPrefs.THEME_GLASS)
        styleThemeCard(themePaper, themePaperState, mode == AppPrefs.THEME_PAPER)
        styleThemeCard(themeSystem, themeSystemState, mode == AppPrefs.THEME_SYSTEM)
    }

    private fun styleThemeCard(card: View, state: TextView, selected: Boolean) {
        card.setBackgroundResource(
            if (selected) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        state.setText(if (selected) R.string.pref_theme_selected else R.string.pref_theme_tap)
        state.setTextColor(
            ContextCompat.getColor(this, if (selected) R.color.iris_deep else R.color.muted_2)
        )
    }

    private fun selectTheme(mode: String) {
        if (AppPrefs.theme(this) == mode) return
        ThemeManager.select(this, mode)
        refreshThemeCards()
    }

    private fun refreshKeeper() {
        bindingKeeper = true
        keeperSwitch.setChecked(AppPrefs.isKeeperEnabled(this))
        bindingKeeper = false
        updateKeeperStatus()
    }

    private fun updateKeeperStatus() {
        keeperStatus.setText(
            if (AppPrefs.isKeeperEnabled(this)) R.string.pref_keeper_on else R.string.pref_keeper_off
        )
    }

    private fun renderTasks() {
        val tasks = repository.getTasks()
            .sortedWith(compareBy({ it.startMinute }, { it.id }))
        hubTasksCount.text = getString(R.string.pref_tasks_count_short, tasks.size)
        hubTasksContainer.removeAllViews()
        tasks.forEachIndexed { index, task ->
            if (index > 0) {
                val divider = View(this)
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.line_soft))
                hubTasksContainer.addView(
                    divider,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    ).apply { setMargins(dp(14), 0, dp(10), 0) }
                )
            }
            val row = layoutInflater.inflate(R.layout.item_hub_task, hubTasksContainer, false)
            row.findViewById<TextView>(R.id.hubTimeStart).text = formatClock(task.startMinute)
            row.findViewById<TextView>(R.id.hubTimeEnd).text =
                if (task.isStudy) "– ${formatClock(task.endMinute ?: task.startMinute)}" else "到点"
            row.findViewById<TextView>(R.id.hubTaskTitle).text = task.title
            val suffix = if (task.enabled) "" else " · 已关闭"
            row.findViewById<TextView>(R.id.hubTaskMeta).text =
                "${repeatSummary(task.repeatDays)} · ${task.triggers.size} 次提醒$suffix"
            row.alpha = if (task.enabled) 1f else 0.55f
            row.setOnClickListener {
                startActivity(
                    Intent(this, SettingsActivity::class.java).putExtra(
                        TaskRepository.EXTRA_TASK_ID,
                        task.id
                    )
                )
            }
            hubTasksContainer.addView(row)
        }
    }

    private fun playChime() {
        releaseChime()
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(
                this,
                NotificationHelper.preferredSoundUri(this)
            )
            player.prepare()
            player.start()
            chimePlayer = player
            player.setOnCompletionListener { completed ->
                if (chimePlayer === completed) chimePlayer = null
                completed.release()
            }
            Toast.makeText(this, R.string.pref_sound_playing, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            player.release()
            Toast.makeText(this, R.string.pref_sound_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun currentRingtoneName(): String {
        val uri = AppPrefs.ringtoneUri(this)?.let(Uri::parse)
            ?: return getString(R.string.ringtone_builtin_name)
        return runCatching {
            RingtoneManager.getRingtone(this, uri)?.getTitle(this)
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: getString(R.string.ringtone_fallback_name)
    }

    private fun showSoundMenu() {
        val duration = AppPrefs.ringDurationSeconds(this)
        val labels = arrayOf(
            getString(R.string.sound_action_preview),
            getString(R.string.sound_action_builtin),
            getString(R.string.sound_action_pick),
            getString(R.string.sound_action_duration, ringDurationLabel(duration))
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.sound_menu_title, currentRingtoneName()))
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> playChime()
                    1 -> applyRingtone(null, getString(R.string.ringtone_builtin_name))
                    2 -> pickSystemRingtone()
                    3 -> chooseRingDuration()
                }
            }
            .setNegativeButton(R.string.dialog_ok, null)
            .show()
    }

    private fun requestWidgetPin() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, NextTaskWidgetProvider::class.java)
        val canPin = manager.isRequestPinAppWidgetSupported
        // HyperOS (and some other OEM launchers) may report pin support but
        // ignore requestPinAppWidget without showing any UI. Always show the
        // manual path first, then give the one-tap request a chance.
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_pin_dialog_title)
            .setMessage(if (canPin) R.string.widget_pin_dialog_message else R.string.widget_pin_manual_message)
        if (canPin) {
            dialog.setPositiveButton(R.string.widget_pin_try) { _, _ ->
                val requested = runCatching { manager.requestPinAppWidget(provider, null, null) }
                    .getOrDefault(false)
                Toast.makeText(
                    this,
                    if (requested) R.string.widget_pin_requested else R.string.widget_pin_failed,
                    Toast.LENGTH_LONG
                ).show()
            }.setNegativeButton(R.string.cancel, null)
        } else {
            dialog.setPositiveButton(R.string.widget_pin_ok, null)
        }
        dialog.show()
    }

    private fun applyRingtone(uri: Uri?, name: String) {
        AppPrefs.setRingtoneUri(this, uri?.toString())
        NotificationHelper.updateReminderChannelSound(this)
        Toast.makeText(this, getString(R.string.ringtone_apply_done, name), Toast.LENGTH_SHORT).show()
    }

    private fun pickSystemRingtone() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_TYPE,
                RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.ringtone_pick_title))
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            AppPrefs.ringtoneUri(this@PreferencesActivity)?.let { existing ->
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(existing))
            }
        }
        try {
            startActivityForResult(intent, REQUEST_RINGTONE)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.ringtone_pick_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun chooseRingDuration() {
        val values = intArrayOf(0, 5, 10, 15, 20, 30, 60)
        val labels = values.map { ringDurationLabel(it) }.toTypedArray()
        val checked = values.indexOf(AppPrefs.ringDurationSeconds(this))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ring_duration_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val seconds = values[which]
                AppPrefs.setRingDurationSeconds(this, seconds)
                NotificationHelper.updateReminderChannelSound(this)
                dialog.dismiss()
                Toast.makeText(
                    this,
                    getString(R.string.ring_duration_done, ringDurationLabel(seconds)),
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_RINGTONE || resultCode != Activity.RESULT_OK) return
        @Suppress("DEPRECATION")
        val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri == null) {
            Toast.makeText(this, R.string.ringtone_pick_failed, Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        applyRingtone(uri, currentRingtoneNameFor(uri))
    }

    private fun currentRingtoneNameFor(uri: Uri): String = runCatching {
        RingtoneManager.getRingtone(this, uri)?.getTitle(this)
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: getString(R.string.ringtone_fallback_name)

    private fun ringDurationLabel(seconds: Int): String =
        if (seconds <= 0) getString(R.string.ring_duration_channel)
        else getString(R.string.ring_duration_seconds, seconds)

    private fun releaseChime() {
        chimePlayer?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        chimePlayer = null
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val REQUEST_RINGTONE = 5102
    }
}
