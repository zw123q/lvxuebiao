package com.example.studyreminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * SharedPreferences-backed task store. Only one JSON string is persisted, so
 * the project stays inside the requested dependency set (no Room / Gson).
 */
class TaskRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureSeeded() {
        if (!prefs.contains(KEY_TASKS)) {
            resetToDefaults()
        } else {
            if (!prefs.contains(KEY_PLAN_TITLE)) {
                prefs.edit()
                    .putString(KEY_PLAN_TITLE, DefaultSchedule.DEFAULT_PLAN_TITLE)
                    .putString(KEY_PLAN_SOURCE, DefaultSchedule.DEFAULT_PLAN_SOURCE)
                    .apply()
            }
        }
    }

    fun getTasks(): List<StudyTask> {
        val raw = prefs.getString(KEY_TASKS, null)
        if (raw.isNullOrBlank()) {
            return resetToDefaults()
        }
        return try {
            decode(raw).sortedWith(compareBy({ it.startMinute }, { it.id }))
        } catch (_: Exception) {
            // A damaged preference should never leave the app without a schedule.
            resetToDefaults()
        }
    }

    fun saveTasks(tasks: List<StudyTask>) {
        val sorted = tasks.sortedWith(compareBy({ it.startMinute }, { it.id }))
        prefs.edit().putString(KEY_TASKS, encode(sorted)).apply()
    }

    fun resetToDefaults(): List<StudyTask> {
        val defaults = DefaultSchedule.create()
        saveTasks(defaults)
        setPlanMeta(DefaultSchedule.DEFAULT_PLAN_TITLE, DefaultSchedule.DEFAULT_PLAN_SOURCE)
        return defaults
    }

    /**
     * Replace the complete task list and the plan header text. The home
     * eyebrow reads this title, so it automatically follows whatever plan was
     * most recently imported (built-in template, pasted text, or text file).
     */
    fun replaceWithImported(
        tasks: List<StudyTask>,
        planTitle: String,
        planSource: String
    ): List<StudyTask> {
        val sorted = tasks.sortedWith(compareBy({ it.startMinute }, { it.id }))
        saveTasks(sorted)
        setPlanMeta(planTitle.ifBlank { DefaultSchedule.DEFAULT_PLAN_TITLE }, planSource)
        return getTasks()
    }

    fun getPlanTitle(): String =
        prefs.getString(KEY_PLAN_TITLE, DefaultSchedule.DEFAULT_PLAN_TITLE)
            ?.takeIf { it.isNotBlank() } ?: DefaultSchedule.DEFAULT_PLAN_TITLE

    fun getPlanSource(): String =
        prefs.getString(KEY_PLAN_SOURCE, DefaultSchedule.DEFAULT_PLAN_SOURCE)
            ?.takeIf { it.isNotBlank() } ?: DefaultSchedule.DEFAULT_PLAN_SOURCE

    fun setPlanMeta(title: String, source: String) {
        prefs.edit()
            .putString(KEY_PLAN_TITLE, title)
            .putString(KEY_PLAN_SOURCE, source)
            .apply()
    }

    fun getTask(id: String): StudyTask? = getTasks().firstOrNull { it.id == id }

    fun update(task: StudyTask): List<StudyTask> {
        val current = getTasks().toMutableList()
        val index = current.indexOfFirst { it.id == task.id }
        if (index >= 0) current[index] = task
        saveTasks(current)
        return getTasks()
    }

    fun addTask(task: StudyTask): List<StudyTask> {
        val current = getTasks().toMutableList()
        if (current.none { it.id == task.id }) current.add(task)
        saveTasks(current)
        return getTasks()
    }

    fun deleteTask(id: String): List<StudyTask> {
        val current = getTasks().filterNot { it.id == id }
        saveTasks(current)
        return getTasks()
    }

    fun duplicateTask(id: String): StudyTask? {
        val source = getTask(id) ?: return null
        val stamp = System.currentTimeMillis().toString(36)
        val copy = source.copy(
            id = "${source.id}_copy_$stamp",
            title = "${source.title} 副本"
        )
        addTask(copy)
        return copy
    }

    fun setTaskEnabled(id: String, enabled: Boolean): List<StudyTask> {
        val current = getTasks().map { if (it.id == id) it.copy(enabled = enabled) else it }
        saveTasks(current)
        return getTasks()
    }

    fun setAllEnabled(enabled: Boolean): List<StudyTask> {
        val current = getTasks().map { it.copy(enabled = enabled) }
        saveTasks(current)
        return getTasks()
    }

    private fun encode(tasks: List<StudyTask>): String {
        return TaskJson.encodeTasks(tasks)
    }

    private fun decode(raw: String): List<StudyTask> {
        return TaskJson.decodeTasks(raw)
    }

    companion object {
        const val PREFS_NAME = "study_reminder_tasks"
        const val KEY_TASKS = "tasks_json_v1"
        const val KEY_PLAN_TITLE = "plan_title"
        const val KEY_PLAN_SOURCE = "plan_source"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TOAST_MESSAGE = "extra_toast_message"
    }
}
