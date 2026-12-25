package com.example.studyreminder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Brand-aware setup: the app applies what it legally can itself (strong alert
 * defaults, keeper, channel), detects the brand and exposes the shortest
 * sequence of system pages. OEM switches such as "悬浮通知" cannot be changed
 * by a third-party app, so those pages must be confirmed by the user.
 */
class BrandSetupActivity : BaseActivity() {

    private enum class State { OK, TODO, CONFIRM }

    private data class Step(
        val key: String,
        val manual: Boolean,
        val title: String,
        val description: String,
        val state: State
    )

    private lateinit var profile: BrandProfile
    private lateinit var autoContainer: LinearLayout
    private lateinit var manualContainer: LinearLayout
    private lateinit var autoAppliedList: TextView
    private lateinit var autoRunLabel: TextView
    private lateinit var autoRunButton: View
    private lateinit var manualIntro: TextView
    private var autoSteps: List<Step> = emptyList()
    private var manualSteps: List<Step> = emptyList()
    private var autoQueue: List<String> = emptyList()
    private var autoIndex = -1
    private var autoRunning = false
    private var awaitingExternal = false
    private var waitingPermission = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        profile = BrandDefaults.applyIfNeeded(this)
        AppPrefs.setBrandSetupSeen(this)
        NotificationHelper.ensureChannel(this)
        setContentView(R.layout.activity_brand_setup)
        bindViews()
        renderProfile()
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        findViewById<View>(R.id.skipBrandSetup).setOnClickListener { finish() }
        autoRunButton.setOnClickListener { startAutoRun() }
        refreshSteps()
    }

    override fun onResume() {
        super.onResume()
        if (!::profile.isInitialized) return
        refreshSteps()
        if (awaitingExternal) {
            awaitingExternal = false
            handler.postDelayed({ continueQueue() }, 450L)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATION) return
        waitingPermission = false
        refreshSteps()
        handler.postDelayed({ continueQueue() }, 250L)
    }

    private fun bindViews() {
        autoContainer = findViewById(R.id.autoStepsContainer)
        manualContainer = findViewById(R.id.manualStepsContainer)
        autoAppliedList = findViewById(R.id.autoAppliedList)
        autoRunLabel = findViewById(R.id.autoRunLabel)
        autoRunButton = findViewById(R.id.autoRunButton)
        manualIntro = findViewById(R.id.manualIntro)
    }

    private fun renderProfile() {
        findViewById<TextView>(R.id.brandTitle).text =
            "${profile.familyName} · ${profile.systemName}"
        findViewById<TextView>(R.id.brandSubtitle).text =
            "${profile.deviceName} · Android ${Build.VERSION.RELEASE}\n已识别品牌并按当前设备应用默认设置。"
        val tasks = TaskRepository(this).getTasks()
        val fullCount = tasks.count { it.fullScreen }
        val applied = buildString {
            append("· 后台守护已开启\n")
            append("· 高优先级学习提醒渠道已创建\n")
            if (profile.forceFullScreen) append("· 全屏强提醒已为 $fullCount 条任务开启\n")
            else append("· 全屏强提醒由各任务单独开启\n")
            append("· 系统权限见下方清单，按品牌顺序处理")
        }
        autoAppliedList.text = applied
        manualIntro.text = getString(
            R.string.brand_setup_manual_intro
        )
    }

    private fun refreshSteps() {
        NotificationHelper.ensureChannel(this)
        autoSteps = buildAutoSteps()
        manualSteps = profile.hints.map { hint ->
            Step(hint.key, true, hint.title, hint.description, State.CONFIRM)
        }
        render(autoContainer, autoSteps)
        render(manualContainer, manualSteps)
        if (!autoRunning) autoRunLabel.setText(R.string.brand_setup_run_all)
    }

    private fun buildAutoSteps(): List<Step> {
        val steps = ArrayList<Step>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            steps.add(
                Step(
                    "notification",
                    false,
                    "通知权限",
                    "发送开始、结束、提前 5 分钟提醒和后台守护通知。",
                    if (PermissionGate.notificationsRuntimeGranted(this)) State.OK else State.TODO
                )
            )
        }
        val channelOk = PermissionGate.channelEnabled(this) && PermissionGate.channelIsHigh(this)
        steps.add(
            Step(
                "channel",
                false,
                "提醒横幅渠道",
                "高优先级 + 自定义铃声；若被关闭或降级，横幅不会浮出。",
                if (channelOk) State.OK else State.TODO
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            steps.add(
                Step(
                    "exact",
                    false,
                    "精确闹钟",
                    "允许“闹钟和提醒”，到点才能准点触发。",
                    if (PermissionGate.canExactAlarm(this)) State.OK else State.TODO
                )
            )
        }
        val fullscreenTaskExists = TaskRepository(this).getTasks().any { it.fullScreen }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && fullscreenTaskExists) {
            steps.add(
                Step(
                    "fullscreen",
                    false,
                    "全屏通知",
                    "锁屏时显示应用自己的全屏提醒卡片（需要允许全屏通知）。",
                    if (PermissionGate.canUseFullScreenIntent(this)) State.OK else State.TODO
                )
            )
        }
        steps.add(
            Step(
                "battery",
                false,
                "电池优化",
                "设为不受限制，减少后台被延迟或清理。",
                if (PermissionGate.isIgnoringBatteryOptimizations(this)) State.OK else State.TODO
            )
        )
        steps.add(
            Step(
                "dnd",
                false,
                "勿扰模式例外",
                "允许学习提醒在勿扰模式下响铃/弹出。",
                if (PermissionGate.isDndAccessGranted(this)) State.OK else State.TODO
            )
        )
        return steps
    }

    private fun render(container: LinearLayout, steps: List<Step>) {
        container.removeAllViews()
        steps.forEach { step ->
            val row = layoutInflater.inflate(R.layout.item_setup_step, container, false)
            row.findViewById<TextView>(R.id.stepTitle).text = step.title
            row.findViewById<TextView>(R.id.stepDesc).text = step.description
            val status = row.findViewById<TextView>(R.id.stepStatus)
            val button = row.findViewById<TextView>(R.id.stepButton)
            when (step.state) {
                State.OK -> {
                    status.text = "已开启"
                    status.setTextColor(ContextCompat.getColor(this, R.color.success))
                    button.visibility = View.GONE
                }
                State.TODO -> {
                    status.text = "待开启"
                    status.setTextColor(ContextCompat.getColor(this, R.color.alert))
                    button.visibility = View.VISIBLE
                    button.text = "去开启"
                }
                State.CONFIRM -> {
                    status.text = "需确认"
                    status.setTextColor(ContextCompat.getColor(this, R.color.muted))
                    button.visibility = View.VISIBLE
                    button.text = "打开设置"
                }
            }
            button.setOnClickListener { invokeSingle(step) }
            container.addView(row)
        }
    }

    private fun startAutoRun() {
        if (autoRunning) return
        val ordered = (autoSteps + manualSteps).filter { it.state != State.OK }
        if (ordered.isEmpty()) {
            Toast.makeText(this, "自动可检测的系统权限已全部开启。", Toast.LENGTH_SHORT).show()
            return
        }
        autoQueue = ordered.map { it.key }
        autoIndex = -1
        autoRunning = true
        autoRunLabel.setText(R.string.brand_setup_running)
        continueQueue()
    }

    private fun continueQueue() {
        if (!autoRunning) return
        autoIndex += 1
        while (autoIndex < autoQueue.size) {
            val key = autoQueue[autoIndex]
            val step = (autoSteps + manualSteps).firstOrNull { it.key == key } ?: run {
                autoIndex += 1
                null
            } ?: continue
            if (step.state == State.OK) {
                autoIndex += 1
                continue
            }
            if (key == "notification") {
                requestNotificationPermission()
                return
            }
            if (launchStep(step)) {
                awaitingExternal = true
                return
            }
            autoIndex += 1
        }
        autoRunning = false
        autoRunLabel.setText(R.string.brand_setup_run_all)
        refreshSteps()
        Toast.makeText(this, R.string.brand_setup_run_done, Toast.LENGTH_LONG).show()
    }

    private fun invokeSingle(step: Step) {
        if (step.key == "notification") {
            requestNotificationPermission()
        } else {
            launchStep(step)
            // The page refreshes when we come back to onResume.
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        waitingPermission = true
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            REQUEST_NOTIFICATION
        )
    }

    private fun launchStep(step: Step): Boolean {
        val intent = intentForStep(step) ?: return false
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            launchAppDetailsFallback(step)
        } catch (_: SecurityException) {
            launchAppDetailsFallback(step)
        }
    }

    private fun launchAppDetailsFallback(step: Step): Boolean = try {
        if (step.manual) {
            startActivity(appDetailsIntent())
            true
        } else {
            Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
            false
        }
    } catch (_: Exception) {
        Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
        false
    }

    private fun intentForStep(step: Step): Intent? {
        if (step.manual) return intentForBrandHint(step.key)
        return when (step.key) {
            "channel" -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID)
            "exact" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(Uri.parse("package:$packageName"))
            } else null
            "fullscreen" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                    .setData(Uri.parse("package:$packageName"))
            } else null
            "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:$packageName"))
            "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "notification" -> appNotificationSettings()
            else -> null
        }
    }

    private fun appDetailsIntent(): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:$packageName")
    )

    private fun appNotificationSettings(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

    private fun intentForBrandHint(key: String): Intent? {
        // The notification manager page is the most useful gateway for banner
        // / floating / lock-screen text toggles on most OEM skins.
        if (key.contains("notify") || key.contains("float") || key.contains("filter")) {
            return appNotificationSettings()
        }
        if (key.contains("battery") || key.contains("autostart") || key.contains("startup") ||
            key.contains("bg") || key.contains("recent") || key.contains("permission")
        ) {
            val candidate: Intent? = when (profile.family) {
                BrandFamily.XIAOMI -> if (key.contains("autostart")) xiaomiAutoStart() else xiaomiPermissionEditor()
                BrandFamily.HUAWEI, BrandFamily.HONOR -> if (key.contains("startup")) huaweiStartupManager() else null
                else -> null
            }
            if (candidate != null) return candidate
        }
        return appDetailsIntent()
    }

    private fun xiaomiPermissionEditor(): Intent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
        setClassName(
            "com.miui.securitycenter",
            "com.miui.permcenter.permissions.PermissionsEditorActivity"
        )
        putExtra("extra_pkgname", packageName)
    }

    private fun xiaomiAutoStart(): Intent = Intent().apply {
        setClassName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity"
        )
        putExtra("extra_pkgname", packageName)
    }

    private fun huaweiStartupManager(): Intent = Intent().apply {
        setClassName(
            "com.huawei.systemmanager",
            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
        )
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_NOTIFICATION = 6101
    }
}
