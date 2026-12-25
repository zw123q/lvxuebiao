package com.example.studyreminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedPlan(
    val id: String,
    val title: String,
    val source: String,
    val tasks: List<StudyTask>,
    val updatedAt: Long
)

/**
 * Local plan shelf. The active schedule still lives in TaskRepository; saved
 * plans are immutable snapshots that can be loaded, overwritten by name, or
 * removed. Everything is local JSON in SharedPreferences.
 */
object PlanLibrary {
    private const val KEY_PLANS = "saved_plans_v1"

    fun getPlans(context: Context): List<SavedPlan> {
        val raw = AppPrefs.prefs(context).getString(KEY_PLANS, null) ?: return emptyList()
        return runCatching { decodePlans(raw) }.getOrDefault(emptyList())
            .sortedByDescending { it.updatedAt }
    }

    fun savePlan(
        context: Context,
        title: String,
        source: String,
        tasks: List<StudyTask>
    ): SavedPlan {
        val cleanTitle = title.trim().ifBlank { "我的学习计划" }
        val all = getPlans(context).toMutableList()
        val existing = all.firstOrNull { it.title == cleanTitle }
        val saved = SavedPlan(
            id = existing?.id ?: "plan_${System.currentTimeMillis().toString(36)}",
            title = cleanTitle,
            source = source,
            tasks = tasks,
            updatedAt = System.currentTimeMillis()
        )
        all.removeAll { it.id == saved.id }
        all.add(0, saved)
        persist(context, all)
        return saved
    }

    fun deletePlan(context: Context, id: String) {
        persist(context, getPlans(context).filterNot { it.id == id })
    }

    fun replaceAll(context: Context, plans: List<SavedPlan>) {
        persist(context, plans)
    }

    fun exportJson(context: Context): JSONArray = JSONArray().apply {
        getPlans(context).forEach { plan ->
            put(JSONObject().apply {
                put("id", plan.id)
                put("title", plan.title)
                put("source", plan.source)
                put("updatedAt", plan.updatedAt)
                put("tasks", JSONArray().apply {
                    plan.tasks.forEach { put(TaskJson.encodeTask(it)) }
                })
            })
        }
    }

    fun importJson(context: Context, array: JSONArray?) {
        persist(context, decodePlans(array?.toString() ?: "[]"))
    }

    private fun persist(context: Context, plans: List<SavedPlan>) {
        AppPrefs.prefs(context).edit()
            .putString(KEY_PLANS, encodePlans(plans))
            .apply()
    }

    private fun encodePlans(plans: List<SavedPlan>): String = JSONArray().apply {
        plans.forEach { plan ->
            put(JSONObject().apply {
                put("id", plan.id)
                put("title", plan.title)
                put("source", plan.source)
                put("updatedAt", plan.updatedAt)
                put("tasks", JSONArray().apply {
                    plan.tasks.forEach { put(TaskJson.encodeTask(it)) }
                })
            })
        }
    }.toString()

    private fun decodePlans(raw: String): List<SavedPlan> {
        val array = JSONArray(raw)
        val plans = ArrayList<SavedPlan>(array.length())
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val tasksArray = json.optJSONArray("tasks") ?: JSONArray()
            val tasks = ArrayList<StudyTask>(tasksArray.length())
            for (taskIndex in 0 until tasksArray.length()) {
                tasksArray.optJSONObject(taskIndex)?.let { tasks.add(TaskJson.decodeTask(it)) }
            }
            plans.add(
                SavedPlan(
                    id = json.optString("id", "plan_$index"),
                    title = json.optString("title", "我的学习计划"),
                    source = json.optString("source", "计划库"),
                    tasks = tasks,
                    updatedAt = json.optLong("updatedAt", 0L)
                )
            )
        }
        return plans
    }
}
