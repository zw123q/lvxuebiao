package com.example.studyreminder

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.ZonedDateTime

class SettingsActivity : BaseActivity() {

    private lateinit var repository: TaskRepository
    private lateinit var currentTask: StudyTask
    private var currentStart = 0
    private var currentEnd: Int? = null
    private val draftDays = sortedSetOf<Int>()
    private var loading = false

    private lateinit var enableSwitch: SoftSwitch
    private lateinit var fullscreenSwitch: SoftSwitch
    private lateinit var taskTitle: EditText
    private lateinit var editEyebrowBold: TextView
    private lateinit var editReminderPoints: TextView
    private lateinit var timeSectionLabel: TextView
    private lateinit var durationPill: TextView
    private lateinit var startTimeField: View
    private lateinit var endTimeField: View
    private lateinit var timeArrow: View
    private lateinit var startTimeLabel: TextView
    private lateinit var startTimeValue: TextView
    private lateinit var endTimeValue: TextView
    private lateinit var startReminderChip: TextView
    private lateinit var startNowReminderChip: TextView
    private lateinit var endReminderChip: TextView
    private lateinit var repeatNote: TextView
    private lateinit var repeatCountPill: TextView
    private lateinit var weekHint: TextView
    private lateinit var standardInput: EditText
    private lateinit var npTitle: TextView
    private lateinit var npText: TextView
    private lateinit var fullscreenBadge: TextView
    private lateinit var saveMetaDot: View
    private lateinit var saveMetaText: TextView
    private lateinit var dayViews: List<TextView>
    private var draftMode = false
    private var newMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        draftMode = intent.getBooleanExtra(EXTRA_DRAFT_MODE, false)
        newMode = !draftMode && intent.getBooleanExtra(EXTRA_NEW_TASK, false)
        setContentView(R.layout.activity_settings)
        bindViews()
        if (draftMode || newMode) findViewById<View>(R.id.moreButton).visibility = View.GONE
        setupListeners()
        loadTask(resolveInitialTask())
    }

    private fun bindViews() {
        enableSwitch = findViewById(R.id.enableSwitch)
        fullscreenSwitch = findViewById(R.id.fullscreenSwitch)
        taskTitle = findViewById(R.id.taskTitle)
        editEyebrowBold = findViewById(R.id.editEyebrowBold)
        editReminderPoints = findViewById(R.id.editReminderPoints)
        timeSectionLabel = findViewById(R.id.timeSectionLabel)
        durationPill = findViewById(R.id.durationPill)
        startTimeField = findViewById(R.id.startTimeField)
        endTimeField = findViewById(R.id.endTimeField)
        timeArrow = findViewById(R.id.timeArrow)
        startTimeLabel = findViewById(R.id.startTimeLabel)
        startTimeValue = findViewById(R.id.startTimeValue)
        endTimeValue = findViewById(R.id.endTimeValue)
        startReminderChip = findViewById(R.id.startReminderChip)
        startNowReminderChip = findViewById(R.id.startNowReminderChip)
        endReminderChip = findViewById(R.id.endReminderChip)
        repeatNote = findViewById(R.id.repeatNote)
        repeatCountPill = findViewById(R.id.repeatCountPill)
        weekHint = findViewById(R.id.weekHint)
        standardInput = findViewById(R.id.standardInput)
        npTitle = findViewById(R.id.npTitle)
        npText = findViewById(R.id.npText)
        fullscreenBadge = findViewById(R.id.fullscreenBadge)
        saveMetaDot = findViewById(R.id.saveMetaDot)
        saveMetaText = findViewById(R.id.saveMetaText)
        dayViews = listOf(
            findViewById(R.id.day1), findViewById(R.id.day2),
            findViewById(R.id.day3), findViewById(R.id.day4),
            findViewById(R.id.day5), findViewById(R.id.day6),
            findViewById(R.id.day7)
        )
    }

    private fun setupListeners() {
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        findViewById<View>(R.id.moreButton).setOnClickListener { showMoreMenu() }
        startTimeField.setOnClickListener { pickTime(start = true) }
        endTimeField.setOnClickListener { pickTime(start = false) }
        fullscreenSwitch.setOnCheckedChangeListener { checked -> updateFullscreenBadge(checked) }
        standardInput.doAfterTextChanged {
            if (!loading) updateNotificationPreview()
        }
        taskTitle.doAfterTextChanged {
            if (!loading) updateNotificationPreview()
        }
        dayViews.forEachIndexed { index, view ->
            view.setOnClickListener { toggleDay(index + 1) }
        }
        findViewById<View>(R.id.saveButton).setOnClickListener { save() }
    }

    private fun resolveInitialTask(): StudyTask {
        if (draftMode) {
            val raw = intent.getStringExtra(EXTRA_DRAFT_TASK_JSON)
            if (!raw.isNullOrBlank()) {
                runCatching { TaskJson.decodeTask(org.json.JSONObject(raw)) }.getOrNull()?.let { return it }
            }
        }
        if (newMode) {
            val title = getString(R.string.new_task_default_title)
            val start = 8 * 60
            return StudyTask(
                id = "user_${System.currentTimeMillis().toString(36)}",
                title = title,
                startMinute = start,
                endMinute = start + 40,
                repeatDays = DefaultSchedule.WEEKDAYS,
                enabled = true,
                fullScreen = BrandProfileDetector.detect(this).forceFullScreen,
                completionStandard = "完成「$title」，${formatClock(start + 40)} 结束。",
                kind = TaskKind.STUDY
            )
        }
        val tasks = repository.getTasks()
        val requested = intent.getStringExtra(TaskRepository.EXTRA_TASK_ID)
        if (requested != null) {
            tasks.firstOrNull { it.id == requested }?.let { return it }
        }
        val next = AlarmTimeCalculator.nextPrimary(tasks, ZonedDateTime.now())?.task
        return next ?: tasks.firstOrNull { it.enabled } ?: tasks.first()
    }

    private fun loadTask(task: StudyTask) {
        currentTask = task
        currentStart = task.startMinute
        currentEnd = task.endMinute
        draftDays.clear()
        draftDays.addAll(task.repeatDays)
        loading = true
        taskTitle.setText(task.title)
        taskTitle.setSelection(taskTitle.text.length)
        enableSwitch.setChecked(task.enabled)
        fullscreenSwitch.setChecked(task.fullScreen)
        standardInput.setText(task.completionStandard)
        standardInput.setSelection(standardInput.text.length)
        loading = false
        renderAll()
    }

    private fun renderAll() {
        editEyebrowBold.text = "${periodLabel(currentStart)} · ${taskKindLabel(currentTask.kind)}"
        editReminderPoints.text = "${currentTask.triggers.size} 个提醒点"
        renderTime()
        renderRepeat()
        updateNotificationPreview()
        updateFullscreenBadge(fullscreenSwitch.isChecked())
        refreshPermissionMeta()
    }

    private fun renderTime() {
        startTimeValue.text = formatClock(currentStart)
        val isStudy = currentTask.isStudy && currentEnd != null
        if (isStudy) {
            val end = currentEnd ?: currentStart
            timeSectionLabel.setText(R.string.time_label_study)
            startTimeLabel.setText(R.string.start)
            durationPill.text = if (end > currentStart) "${end - currentStart} 分钟" else "—"
            endTimeField.visibility = View.VISIBLE
            timeArrow.visibility = View.VISIBLE
            startNowReminderChip.visibility = View.VISIBLE
            endReminderChip.visibility = View.VISIBLE
            endTimeValue.text = formatClock(end)
            startReminderChip.text = "提前 5 分 · ${
                if (currentStart >= 5) formatClock(currentStart - 5) else "--:--"
            }"
            startNowReminderChip.text = "开始 · ${formatClock(currentStart)}"
            endReminderChip.text = "结束 · ${formatClock(end)}"
        } else {
            timeSectionLabel.setText(R.string.time_label_point)
            startTimeLabel.setText(R.string.remind_at)
            durationPill.text = "到点提醒"
            endTimeField.visibility = View.GONE
            timeArrow.visibility = View.GONE
            startNowReminderChip.visibility = View.GONE
            endReminderChip.visibility = View.GONE
            startReminderChip.text = "到点提醒 · ${formatClock(currentStart)}"
        }
    }

    private fun renderRepeat() {
        repeatNote.text = repeatSummary(draftDays)
        repeatCountPill.text = "每周 ${draftDays.size} 天"
        dayViews.forEachIndexed { index, view ->
            val day = index + 1
            val active = draftDays.contains(day)
            view.setBackgroundResource(if (active) R.drawable.bg_day_on else R.drawable.bg_day_off)
            view.setTextColor(
                ContextCompat.getColor(this, if (active) R.color.day_on_text else R.color.muted_2)
            )
            view.typeface = Typeface.create(
                "sans-serif",
                if (active) Typeface.BOLD else Typeface.NORMAL
            )
            view.contentDescription = "周${weekdayOne(day)}，${if (active) "重复" else "不重复"}"
        }
        weekHint.setText(weekHintRes())
    }

    private fun weekHintRes(): Int {
        if (draftDays.isEmpty()) return R.string.week_hint_none
        if (draftDays == DefaultSchedule.EVERY_DAY) return R.string.week_hint_daily
        if (draftDays == DefaultSchedule.SUNDAY) return R.string.week_hint_sunday_self
        if (draftDays == DefaultSchedule.WEEKDAYS) {
            return if (currentTask.id == "sunday_review") R.string.week_hint_custom
            else R.string.week_hint_sunday
        }
        return R.string.week_hint_custom
    }

    private fun updateNotificationPreview() {
        if (!::currentTask.isInitialized) return
        npTitle.text = taskTitle.text?.toString()?.trim().orEmpty().ifBlank { currentTask.title }
        val prefix = "完成标准："
        val standard = standardInput.text?.toString()?.trim().orEmpty()
        val body = standard.ifBlank { "（还没有填写完成标准）" }
        val full = prefix + body
        val span = SpannableString(full)
        span.setSpan(StyleSpan(Typeface.BOLD), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(
            ForegroundColorSpan(0xF2FFFFFF.toInt()),
            0,
            prefix.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        npText.text = span
    }

    private fun updateFullscreenBadge(checked: Boolean) {
        fullscreenBadge.setText(if (checked) R.string.fullscreen_on else R.string.fullscreen_default_off)
        fullscreenBadge.setBackgroundResource(
            if (checked) R.drawable.bg_pill_iris else R.drawable.bg_pill_alert
        )
        fullscreenBadge.setTextColor(
            if (checked) ContextCompat.getColor(this, R.color.iris_deep)
            else ContextCompat.getColor(this, R.color.alert)
        )
    }

    private fun refreshPermissionMeta() {
        val ok = PermissionGate.canPostNotifications(this) &&
            PermissionGate.channelEnabled(this) &&
            PermissionGate.channelIsHigh(this) &&
            PermissionGate.canExactAlarm(this)
        saveMetaText.setText(if (ok) R.string.save_meta_ok else R.string.save_meta_warn)
        saveMetaDot.setBackgroundResource(if (ok) R.drawable.bg_dot_iris else R.drawable.bg_dot_alert)
    }

    private fun toggleDay(day: Int) {
        if (!draftDays.add(day)) draftDays.remove(day)
        renderRepeat()
    }

    private fun pickTime(start: Boolean) {
        val initial = if (start) currentStart else (currentEnd ?: (currentStart + 60).coerceAtMost(1439))
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(initial / 60)
            .setMinute(initial % 60)
            .setTitleText(if (start) "选择开始时间" else "选择结束时间")
            .setPositiveButtonText(R.string.dialog_ok)
            .setNegativeButtonText(R.string.cancel)
            .build()
        picker.addOnPositiveButtonClickListener {
            if (start) {
                currentStart = picker.hour * 60 + picker.minute
            } else if (currentTask.isStudy) {
                currentEnd = picker.hour * 60 + picker.minute
            }
            renderAll()
        }
        picker.show(supportFragmentManager, "time_picker")
    }

    private fun save() {
        val title = taskTitle.text?.toString()?.trim().orEmpty()
        val standard = standardInput.text?.toString()?.trim().orEmpty()
        val days = draftDays.toSet()
        if (title.isBlank()) {
            toast(R.string.toast_need_title)
            return
        }
        if (currentTask.isStudy && currentStart < 5) {
            toast(R.string.toast_start_too_early)
            return
        }
        if (days.isEmpty()) {
            toast(R.string.toast_need_one_day)
            return
        }
        if (currentTask.isStudy) {
            val end = currentEnd
            if (end == null || end <= currentStart) {
                toast(R.string.toast_need_valid_time)
                return
            }
        }
        if (standard.isBlank()) {
            toast(R.string.toast_need_completion)
            return
        }

        val updated = currentTask.copy(
            title = title,
            startMinute = currentStart,
            endMinute = if (currentTask.isStudy) currentEnd else null,
            repeatDays = days,
            enabled = enableSwitch.isChecked(),
            fullScreen = fullscreenSwitch.isChecked(),
            completionStandard = standard
        )
        if (draftMode) {
            val data = Intent().putExtra(EXTRA_DRAFT_TASK_JSON, TaskJson.encodeTask(updated).toString())
            setResult(RESULT_OK, data)
            finish()
            return
        }
        val isNew = newMode || repository.getTask(updated.id) == null
        if (isNew) {
            repository.addTask(updated)
            AlarmScheduler(this).scheduleAll()
            Toast.makeText(this, R.string.toast_task_added, Toast.LENGTH_SHORT).show()
            setResult(RESULT_OK)
            finish()
            return
        }
        repository.update(updated)
        AlarmScheduler(this).scheduleAll()

        val fullScreenMissing = updated.fullScreen && !PermissionGate.canUseFullScreenIntent(this)
        val exactMissing = !PermissionGate.canExactAlarm(this)
        val message = when {
            fullScreenMissing && exactMissing -> R.string.toast_saved_fullscreen_and_exact_missing
            fullScreenMissing -> R.string.toast_saved_fullscreen_missing
            exactMissing -> R.string.toast_saved_exact_missing
            else -> R.string.toast_saved
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        finish()
    }

    private fun showMoreMenu() {
        val menu = PopupMenu(this, findViewById(R.id.moreButton))
        menu.menu.add(0, MENU_SWITCH, 0, R.string.switch_task)
        menu.menu.add(0, MENU_PERMISSION, 1, R.string.permission_menu)
        menu.menu.add(0, MENU_PREFERENCES, 2, R.string.app_settings_menu)
        menu.menu.add(0, MENU_RESTORE, 3, R.string.restore_defaults)
        menu.menu.add(0, MENU_DUPLICATE, 4, R.string.menu_duplicate_task)
        menu.menu.add(0, MENU_DELETE, 5, R.string.menu_delete_task)
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_SWITCH -> showTaskPicker()
                MENU_PERMISSION -> startActivity(Intent(this, PermissionGuideActivity::class.java))
                MENU_PREFERENCES -> startActivity(Intent(this, PreferencesActivity::class.java))
                MENU_RESTORE -> confirmRestoreDefaults()
                MENU_DUPLICATE -> duplicateCurrentTask()
                MENU_DELETE -> confirmDeleteCurrent()
            }
            true
        }
        menu.show()
    }

    private fun showTaskPicker() {
        val tasks = repository.getTasks()
        val labels = tasks.map { task ->
            val time = if (task.isStudy) {
                "${formatClock(task.startMinute)}–${formatClock(task.endMinute ?: task.startMinute)}"
            } else {
                formatClock(task.startMinute)
            }
            "$time  ${task.title}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.switch_task)
            .setItems(labels) { _, which -> loadTask(tasks[which]) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmRestoreDefaults() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.restore_dialog_title)
            .setMessage(R.string.restore_dialog_message)
            .setPositiveButton(R.string.restore_confirm) { _, _ ->
                val defaults = repository.resetToDefaults()
                AlarmScheduler(this).scheduleAll()
                val target = defaults.firstOrNull { it.id == currentTask.id } ?: defaults.first()
                loadTask(target)
                toast(R.string.toast_defaults_restored)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun duplicateCurrentTask() {
        val copy = repository.duplicateTask(currentTask.id) ?: return
        AlarmScheduler(this).scheduleAll()
        loadTask(copy)
        Toast.makeText(this, getString(R.string.duplicate_task_done, copy.title), Toast.LENGTH_SHORT).show()
    }

    private fun confirmDeleteCurrent() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_task_dialog_title)
            .setMessage(getString(R.string.delete_task_dialog_message, currentTask.title))
            .setPositiveButton(R.string.delete_task_confirm) { _, _ ->
                repository.deleteTask(currentTask.id)
                AlarmScheduler(this).scheduleAll()
                val remaining = repository.getTasks()
                Toast.makeText(this, R.string.toast_task_deleted, Toast.LENGTH_SHORT).show()
                if (remaining.isEmpty()) {
                    setResult(RESULT_OK)
                    finish()
                } else {
                    loadTask(remaining.firstOrNull { it.enabled } ?: remaining.first())
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (::currentTask.isInitialized) refreshPermissionMeta()
    }

    private fun toast(res: Int) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val MENU_SWITCH = 91
        private const val MENU_PERMISSION = 92
        private const val MENU_RESTORE = 93
        private const val MENU_PREFERENCES = 94
        private const val MENU_DUPLICATE = 95
        private const val MENU_DELETE = 96
        const val EXTRA_DRAFT_MODE = "extra_draft_mode"
        const val EXTRA_DRAFT_TASK_JSON = "extra_draft_task_json"
        const val EXTRA_NEW_TASK = "extra_new_task"
    }
}
