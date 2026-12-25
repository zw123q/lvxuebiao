package com.example.studyreminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Complete local backup: current plan, saved plans, completion history and
 * the handful of display/preference flags that matter after a reinstall.
 */
object BackupManager {
    const val FORMAT = "lawstudy-backup"
    const val VERSION = 1

    fun exportJson(context: Context): String {
        val repo = TaskRepository(context).also { it.ensureSeeded() }
        val tasks = JSONArray().apply { repo.getTasks().forEach { put(TaskJson.encodeTask(it)) } }
        val settings = JSONObject().apply {
            put("theme", AppPrefs.theme(context))
            put("keeper", AppPrefs.isKeeperEnabled(context))
            put("tutorialSeen", AppPrefs.isTutorialSeen(context))
            put("brandSetupSeen", AppPrefs.isBrandSetupSeen(context))
            put("ringtoneUri", AppPrefs.ringtoneUri(context) ?: JSONObject.NULL)
            put("ringDurationSeconds", AppPrefs.ringDurationSeconds(context))
        }
        return JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("planTitle", repo.getPlanTitle())
            put("planSource", repo.getPlanSource())
            put("tasks", tasks)
            put("savedPlans", PlanLibrary.exportJson(context))
            put("completions", ProgressStore.exportJson(context))
            put("settings", settings)
        }.toString(2)
    }

    fun importJson(context: Context, raw: String): Result<Unit> = runCatching {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "不是律学表的备份文件" }
        require(root.optInt("version", 0) in 1..VERSION) { "备份版本不受支持" }

        val tasksArray = root.getJSONArray("tasks")
        val tasks = ArrayList<StudyTask>(tasksArray.length())
        for (index in 0 until tasksArray.length()) {
            tasks.add(TaskJson.decodeTask(tasksArray.getJSONObject(index)))
        }
        require(tasks.isNotEmpty()) { "备份里没有学习任务" }

        val title = root.optString("planTitle").ifBlank { "我的学习计划" }
        val source = root.optString("planSource").ifBlank { "备份恢复" }
        val plans = root.optJSONArray("savedPlans") ?: JSONArray()
        val completions = root.optJSONObject("completions") ?: JSONObject()
        val settings = root.optJSONObject("settings") ?: JSONObject()

        // Persist only after all JSON validation succeeded.
        TaskRepository(context).replaceWithImported(tasks, title, source)
        PlanLibrary.importJson(context, plans)
        ProgressStore.importJson(context, completions)
        settings.optString("theme").takeIf { it.isNotBlank() }?.let { AppPrefs.setTheme(context, it) }
        if (settings.has("keeper")) AppPrefs.setKeeperEnabled(context, settings.optBoolean("keeper", true))
        if (settings.has("tutorialSeen")) {
            AppPrefs.prefs(context).edit().putBoolean("tutorial_seen", settings.optBoolean("tutorialSeen")).apply()
        }
        if (settings.has("brandSetupSeen")) {
            AppPrefs.prefs(context).edit().putBoolean("brand_setup_seen", settings.optBoolean("brandSetupSeen")).apply()
        }
        val ringtone = if (settings.isNull("ringtoneUri")) null else settings.optString("ringtoneUri").takeIf { it.isNotBlank() }
        AppPrefs.setRingtoneUri(context, ringtone)
        AppPrefs.setRingDurationSeconds(context, settings.optInt("ringDurationSeconds", 0))
        ThemeManager.applySaved(context)

        NotificationHelper.ensureChannel(context)
        NotificationHelper.updateReminderChannelSound(context)
        AlarmScheduler(context).scheduleAll()
        NextTaskWidgetProvider.updateAll(context)
    }
}
