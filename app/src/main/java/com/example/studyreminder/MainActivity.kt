package com.example.studyreminder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.ZonedDateTime

class MainActivity : BaseActivity() {

    private lateinit var repository: TaskRepository
    private lateinit var progressRing: ProgressRingView
    private lateinit var planTitleText: TextView
    private lateinit var todayEyebrowSuffix: TextView
    private lateinit var todayCount: TextView
    private lateinit var scrollView: androidx.core.widget.NestedScrollView
    private lateinit var groupsContainer: LinearLayout
    private lateinit var emptyState: TextView
    private lateinit var masterSwitch: SoftSwitch
    private lateinit var statusChipText: TextView
    private lateinit var statusDot: View
    private lateinit var todayHeadline: TextView
    private lateinit var heroCard: View
    private lateinit var heroKicker: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroCountdown: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroArrow: ImageView
    private lateinit var testBannerButton: View
    private lateinit var dayNoteText: TextView

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingTest: Runnable? = null
    private var pendingTestAfterGrant = false
    private var nextHeroId: String? = null
    private var brandSetupPrompted = false
    private val clockTicker = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || !::repository.isInitialized) return
            // Keep the next-up card and completion count fresh even if the
            // screen stays open across a reminder time.
            refreshHome()
            mainHandler.postDelayed(this, 30_000L)
        }
    }
    private val uiPrefs by lazy {
        getSharedPreferences(UI_PREFS, MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == NotificationHelper.ACTION_FULL_SCREEN_REMINDER) {
            showOverLockScreen()
        }
        SystemBars.light(this)
        NotificationHelper.ensureChannel(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        BrandDefaults.applyIfNeeded(this)
        setContentView(R.layout.activity_main)
        bindViews()
        highlightPhrase(todayHeadline, getString(R.string.today_title), "按表走。")
        BottomNavHelper.bind(this, BottomNavHelper.TAB_TODAY)
        setupActions()
        handleIntent(intent)
        refreshHome()
        if (savedInstanceState == null && !AppPrefs.isTutorialSeen(this)) {
            startActivity(Intent(this, TutorialActivity::class.java))
        }
    }

    private fun bindViews() {
        progressRing = findViewById(R.id.progressRing)
        planTitleText = findViewById(R.id.planTitle)
        todayEyebrowSuffix = findViewById(R.id.todayEyebrowSuffix)
        todayCount = findViewById(R.id.todayCount)
        scrollView = findViewById(R.id.scrollView)
        groupsContainer = findViewById(R.id.groupsContainer)
        emptyState = findViewById(R.id.emptyState)
        masterSwitch = findViewById(R.id.masterSwitch)
        statusChipText = findViewById(R.id.statusChipText)
        statusDot = findViewById(R.id.statusDot)
        todayHeadline = findViewById(R.id.todayHeadline)
        heroCard = findViewById(R.id.heroCard)
        heroKicker = findViewById(R.id.heroKicker)
        heroTitle = findViewById(R.id.heroTitle)
        heroCountdown = findViewById(R.id.heroCountdown)
        heroMeta = findViewById(R.id.heroMeta)
        heroArrow = findViewById(R.id.heroArrow)
        testBannerButton = findViewById(R.id.testBannerBtn)
        dayNoteText = findViewById(R.id.dayNoteText)
    }

    private fun setupActions() {
        findViewById<View>(R.id.statusChip).setOnClickListener {
            startActivity(Intent(this, PermissionGuideActivity::class.java))
        }
        testBannerButton.setOnClickListener { onTestBannerClicked() }
        heroCard.setOnClickListener {
            val id = nextHeroId
            if (id != null) {
                openTaskSettings(id)
            } else {
                Toast.makeText(this, R.string.toast_no_next, Toast.LENGTH_SHORT).show()
            }
        }
        masterSwitch.setOnCheckedChangeListener { checked ->
            repository.setAllEnabled(checked)
            AlarmScheduler(this).scheduleAll()
            refreshHome()
        }
    }

    private fun openTaskSettings(taskId: String) {
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .putExtra(TaskRepository.EXTRA_TASK_ID, taskId)
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == NotificationHelper.ACTION_FULL_SCREEN_REMINDER) {
            showOverLockScreen()
        }
        val message = intent?.getStringExtra(TaskRepository.EXTRA_TOAST_MESSAGE)
        if (!message.isNullOrBlank()) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            intent.removeExtra(TaskRepository.EXTRA_TOAST_MESSAGE)
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    override fun onResume() {
        super.onResume()
        ReminderSoundPlayer.stop()
        if (!::repository.isInitialized) return
        NotificationHelper.ensureChannel(this)
        // Re-apply alarms after returning from system settings or a task edit.
        AlarmScheduler(this).scheduleAll()
        KeeperController.ensureStarted(this)
        refreshHome()
        if (AppPrefs.isTutorialSeen(this) && !AppPrefs.isBrandSetupSeen(this) && !brandSetupPrompted) {
            brandSetupPrompted = true
            startActivity(Intent(this, BrandSetupActivity::class.java))
            return
        }
        maybeRequestPermissions()
        mainHandler.removeCallbacks(clockTicker)
        mainHandler.postDelayed(clockTicker, 30_000L)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(clockTicker)
        super.onPause()
    }

    private fun maybeRequestPermissions() {
        if (isFinishing || isDestroyed) return
        // The first-run tutorial explains why these permissions are needed.
        // Once it finishes, onResume calls this method again.
        if (!AppPrefs.isTutorialSeen(this)) return
        if (!AppPrefs.isBrandSetupSeen(this)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionGate.notificationsRuntimeGranted(this)
        ) {
            if (!uiPrefs.getBoolean(KEY_ASKED_NOTIFICATION, false)) {
                uiPrefs.edit().putBoolean(KEY_ASKED_NOTIFICATION, true).apply()
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATIONS
                )
                return
            }
        }
        maybeAskExactAlarm()
    }

    private fun maybeAskExactAlarm() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (isFinishing || isDestroyed) return
        if (PermissionGate.canExactAlarm(this)) return
        if (uiPrefs.getBoolean(KEY_ASKED_EXACT, false)) return
        uiPrefs.edit().putBoolean(KEY_ASKED_EXACT, true).apply()

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.exact_alarm_dialog_title)
            .setMessage(R.string.exact_alarm_dialog_message)
            .setPositiveButton(R.string.go_settings) { _, _ -> openExactAlarmSettings() }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        startActivitySafely(
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        val granted = grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (pendingTestAfterGrant) {
            pendingTestAfterGrant = false
            if (granted) {
                scheduleTestBanner()
            } else {
                Toast.makeText(this, R.string.toast_test_denied, Toast.LENGTH_SHORT).show()
            }
        }
        refreshHome()
        maybeAskExactAlarm()
    }

    private fun refreshHome() {
        val now = ZonedDateTime.now()
        val tasks = repository.getTasks()
        val todayDay = now.dayOfWeek.value
        val todayTasks = tasks
            .filter { it.occursOn(todayDay) }
            .sortedWith(compareBy({ it.startMinute }, { it.id }))

        val suffixRes = if (todayDay == 7) R.string.today_eyebrow_suffix_sunday
        else R.string.today_eyebrow_suffix
        planTitleText.text = repository.getPlanTitle()
        todayEyebrowSuffix.text = "${weekdayShort(todayDay)} · ${getString(suffixRes)}"
        todayCount.text = getString(R.string.tasks_count, todayTasks.size)

        val todayDate = now.toLocalDate()
        val scheduledToday = todayTasks.count { it.enabled }
        val completedCount = todayTasks.count {
            it.enabled && ProgressStore.isCompleted(this, it.id, todayDate)
        }
        progressRing.setProgress(completedCount, scheduledToday)
        masterSwitch.setChecked(tasks.isNotEmpty() && tasks.all { it.enabled })

        val next = AlarmTimeCalculator.nextPrimary(tasks, now) { task, date ->
            ProgressStore.isCompleted(this, task.id, date)
        }
        if (next != null) {
            val task = next.task
            val triggerAt = next.at
            nextHeroId = task.id
            val triggerMinute = AlarmTimeCalculator.triggerMinute(task, next.trigger)
                ?: task.startMinute
            val relation = dayRelationLabel(triggerAt, now)
            heroKicker.text = "下一项 · ${relation}${formatClock(triggerMinute)} 提醒"
            styleCountdown(heroCountdown, countdownText(now, triggerAt))
            heroTitle.text = task.title
            heroMeta.text = if (task.isStudy) {
                "${formatClock(task.startMinute)} 开始  ·  ${formatClock(task.endMinute ?: task.startMinute)} 结束  ·  3 次提醒"
            } else {
                "${formatClock(task.startMinute)}  ·  到点提醒"
            }
            heroArrow.visibility = View.VISIBLE
        } else {
            nextHeroId = null
            heroKicker.text = getString(R.string.hero_none_kicker)
            heroTitle.text = getString(R.string.hero_none_title)
            heroMeta.text = getString(R.string.hero_none_meta)
            styleCountdown(heroCountdown, "—")
            heroArrow.visibility = View.INVISIBLE
        }
        dayNoteText.setText(
            if (tasks.any {
                    it.enabled && it.kind == TaskKind.STUDY && it.startMinute >= 19 * 60
                }
            ) R.string.day_note_evening else R.string.day_note
        )

        val previousScroll = scrollView.scrollY
        groupsContainer.removeAllViews()
        emptyState.visibility = if (todayTasks.isEmpty()) View.VISIBLE else View.GONE
        if (todayTasks.isEmpty()) {
            emptyState.setText(R.string.today_empty)
        } else {
            val morning = todayTasks.filter { it.startMinute < 12 * 60 }
            val afternoon = todayTasks.filter { it.startMinute in 12 * 60 until 19 * 60 }
            val evening = todayTasks.filter { it.startMinute >= 19 * 60 }
            if (morning.isNotEmpty()) addGroup("上午", groupSummary("上午", morning), morning)
            if (afternoon.isNotEmpty()) addGroup("下午", groupSummary("下午", afternoon), afternoon)
            if (evening.isNotEmpty()) addGroup("晚上", groupSummary("晚上", evening), evening)
        }
        scrollView.post { scrollView.scrollTo(0, previousScroll) }
        updateStatusChip(tasks)
    }

    private fun groupSummary(label: String, tasks: List<StudyTask>): String {
        if (label == "晚上" && tasks.all { it.kind == TaskKind.REST || it.kind == TaskKind.SLEEP }) {
            return "${tasks.size} 项 · 仅休息与睡觉"
        }
        val first = tasks.minOf { it.startMinute }
        val last = tasks.maxOf { it.endMinute ?: it.startMinute }
        return "${tasks.size} 项 · ${formatClock(first)}–${formatClock(last)}"
    }

    private fun addGroup(title: String, summary: String, tasks: List<StudyTask>) {
        val header = layoutInflater.inflate(R.layout.item_group_header, groupsContainer, false)
        header.findViewById<TextView>(R.id.groupTitle).text = title
        header.findViewById<TextView>(R.id.groupSummary).text = summary
        groupsContainer.addView(header)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_neu_card)
            clipToOutline = true
            elevation = dp(4).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
        }

        tasks.forEachIndexed { index, task ->
            if (index > 0) {
                val divider = View(this)
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.line_soft))
                val dividerParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(1)
                ).apply { setMargins(dp(14), 0, dp(12), 0) }
                card.addView(divider, dividerParams)
            }
            val row = LayoutInflater.from(this).inflate(R.layout.item_task, card, false)
            bindTaskRow(row, task, task.id == nextHeroId)
            card.addView(row)
        }
        groupsContainer.addView(card)
    }

    private fun bindTaskRow(row: View, task: StudyTask, isNext: Boolean) {
        val timeStart = row.findViewById<TextView>(R.id.taskTimeStart)
        val timeEnd = row.findViewById<TextView>(R.id.taskTimeEnd)
        val doneIcon = row.findViewById<ImageView>(R.id.taskDoneIcon)
        val title = row.findViewById<TextView>(R.id.taskTitle)
        val sub = row.findViewById<TextView>(R.id.taskSub)
        val tag = row.findViewById<TextView>(R.id.taskTag)
        val switch = row.findViewById<SoftSwitch>(R.id.taskSwitch)

        val now = ZonedDateTime.now()
        val completed = ProgressStore.isCompleted(this, task.id, now.toLocalDate())
        val activeNext = isNext && task.enabled && !completed

        timeStart.text = formatClock(task.startMinute)
        timeEnd.text = if (task.isStudy) {
            "– ${formatClock(task.endMinute ?: task.startMinute)}"
        } else {
            "到点"
        }
        title.text = task.title
        val subText = when {
            task.isStudy -> "3 次提醒 · ${
                formatClock(task.startMinute - 5)
            } / ${formatClock(task.startMinute)} / ${formatClock(task.endMinute ?: task.startMinute)}"
            task.kind == TaskKind.PREP -> if (completed) "到点提醒 · 已提醒" else "到点提醒"
            task.kind == TaskKind.REST -> "到点提醒 · 不排学习任务"
            else -> "到点提醒 · 当天最后一条"
        }
        sub.text = subText
        tag.visibility = if (activeNext) View.VISIBLE else View.GONE
        doneIcon.visibility = View.VISIBLE
        doneIcon.setImageResource(if (completed) R.drawable.ic_check_circle else R.drawable.ic_check_empty)
        doneIcon.contentDescription = if (completed) "标记为未完成" else "标记为已完成"
        doneIcon.alpha = if (task.enabled) 1f else 0.5f
        switch.setChecked(task.enabled)
        switch.contentDescription = "${task.title}，提醒开关"
        row.setBackgroundResource(if (activeNext) R.drawable.bg_task_next else 0)

        val ink = ContextCompat.getColor(this, R.color.ink)
        val inkMuted = ContextCompat.getColor(this, R.color.task_time_done)
        val subMuted = ContextCompat.getColor(this, R.color.muted_2)
        val nextSub = ContextCompat.getColor(this, R.color.task_next_sub)
        val doneTitle = ContextCompat.getColor(this, R.color.task_done_title)
        val doneSub = ContextCompat.getColor(this, R.color.task_done_sub)
        val disabledText = ContextCompat.getColor(this, R.color.task_disabled_text)

        when {
            completed -> {
                timeStart.setTextColor(inkMuted)
                timeEnd.setTextColor(doneSub)
                title.setTextColor(doneTitle)
                sub.setTextColor(doneSub)
            }
            !task.enabled -> {
                timeStart.setTextColor(disabledText)
                timeEnd.setTextColor(subMuted)
                title.setTextColor(disabledText)
                sub.setTextColor(subMuted)
            }
            activeNext -> {
                timeStart.setTextColor(ink)
                timeEnd.setTextColor(nextSub)
                title.setTextColor(ink)
                sub.setTextColor(nextSub)
            }
            else -> {
                timeStart.setTextColor(ink)
                timeEnd.setTextColor(subMuted)
                title.setTextColor(ink)
                sub.setTextColor(subMuted)
            }
        }

        row.setOnClickListener { openTaskSettings(task.id) }
        doneIcon.setOnClickListener {
            val nowCompleted = ProgressStore.toggle(this, task.id, now.toLocalDate())
            if (nowCompleted) NotificationHelper.cancelTaskNotifications(this, task.id)
            NextTaskWidgetProvider.updateAll(this)
            refreshHome()
        }
        switch.setOnCheckedChangeListener { checked ->
            repository.setTaskEnabled(task.id, checked)
            AlarmScheduler(this).scheduleAll()
            refreshHome()
        }
    }

    private fun updateStatusChip(tasks: List<StudyTask>) {
        val (textRes, dotRes) = when {
            tasks.none { it.enabled } ->
                R.string.status_off to R.drawable.bg_dot_muted
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PermissionGate.notificationsRuntimeGranted(this) ->
                R.string.status_notifications to R.drawable.bg_dot_alert
            !PermissionGate.notificationsEnabled(this) ->
                R.string.status_notifications to R.drawable.bg_dot_alert
            !PermissionGate.channelEnabled(this) ->
                R.string.status_channel to R.drawable.bg_dot_alert
            !PermissionGate.channelIsHigh(this) ->
                R.string.status_banner to R.drawable.bg_dot_alert
            !PermissionGate.canExactAlarm(this) ->
                R.string.status_exact to R.drawable.bg_dot_alert
            else -> R.string.status_enabled to R.drawable.bg_dot_iris
        }
        statusChipText.setText(textRes)
        statusDot.setBackgroundResource(dotRes)
    }

    private fun onTestBannerClicked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionGate.notificationsRuntimeGranted(this)
        ) {
            pendingTestAfterGrant = true
            uiPrefs.edit().putBoolean(KEY_ASKED_NOTIFICATION, true).apply()
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
            Toast.makeText(this, R.string.toast_test_need_notification, Toast.LENGTH_SHORT).show()
            return
        }

        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            showNotificationBlockedDialog(channelIssue = false)
            return
        }
        if (!PermissionGate.channelEnabled(this) || !PermissionGate.channelIsHigh(this)) {
            showNotificationBlockedDialog(channelIssue = true)
            return
        }
        scheduleTestBanner()
    }

    private fun scheduleTestBanner() {
        pendingTest?.let { mainHandler.removeCallbacks(it) }
        Toast.makeText(this, R.string.toast_test_scheduled, Toast.LENGTH_SHORT).show()
        val runnable = Runnable {
            NotificationHelper.showTest(
                this,
                getString(R.string.test_title),
                getString(R.string.test_content)
            )
            pendingTest = null
        }
        pendingTest = runnable
        mainHandler.postDelayed(runnable, 3_000L)
    }

    private fun showNotificationBlockedDialog(channelIssue: Boolean) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notification_blocked_dialog_title)
            .setMessage(
                if (channelIssue) R.string.notification_channel_blocked_message
                else R.string.notification_blocked_dialog_message
            )
            .setPositiveButton(R.string.open_notification_settings) { _, _ ->
                if (channelIssue) openChannelSettings() else openAppNotificationSettings()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openAppNotificationSettings() {
        startActivitySafely(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    private fun openChannelSettings() {
        NotificationHelper.ensureChannel(this)
        startActivitySafely(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID)
        )
    }

    private fun startActivitySafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        pendingTest?.let { mainHandler.removeCallbacks(it) }
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val REQUEST_NOTIFICATIONS = 4101
        private const val UI_PREFS = "study_reminder_ui"
        private const val KEY_ASKED_NOTIFICATION = "asked_notification"
        private const val KEY_ASKED_EXACT = "asked_exact_alarm"
    }
}
