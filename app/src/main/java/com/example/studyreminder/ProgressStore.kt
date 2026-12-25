package com.example.studyreminder

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

/**
 * Persisted "done" marks. A task becomes completed only when the user says so
 * (home/wht's check circle, notification action, widget action), which makes
 * the statistics and percentage meaningful instead of merely measuring time.
 */
object ProgressStore {
    private const val PREFS_NAME = "lawstudy_progress"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun completedIds(context: Context, date: LocalDate): Set<String> =
        prefs(context).getStringSet(date.toString(), emptySet()).orEmpty().toSet()

    fun isCompleted(context: Context, taskId: String, date: LocalDate = LocalDate.now()): Boolean =
        taskId in completedIds(context, date)

    fun setCompleted(
        context: Context,
        taskId: String,
        completed: Boolean,
        date: LocalDate = LocalDate.now()
    ) {
        val current = completedIds(context, date).toMutableSet()
        if (completed) current.add(taskId) else current.remove(taskId)
        if (current.isEmpty()) {
            prefs(context).edit().remove(date.toString()).apply()
        } else {
            prefs(context).edit().putStringSet(date.toString(), current).apply()
        }
    }

    fun toggle(context: Context, taskId: String, date: LocalDate = LocalDate.now()): Boolean {
        val target = !isCompleted(context, taskId, date)
        setCompleted(context, taskId, target, date)
        return target
    }

    fun all(context: Context): Map<LocalDate, Set<String>> {
        val result = sortedMapOf<LocalDate, Set<String>>()
        prefs(context).all.forEach { (key, value) ->
            if (value is Set<*>) {
                runCatching { LocalDate.parse(key) }.getOrNull()?.let { date ->
                    result[date] = value.filterIsInstance<String>().toSet()
                }
            }
        }
        return result
    }

    fun exportJson(context: Context): JSONObject = JSONObject().apply {
        all(context).forEach { (date, ids) ->
            put(date.toString(), org.json.JSONArray(ids.sorted()))
        }
    }

    fun importJson(context: Context, json: JSONObject?) {
        val editor = prefs(context).edit().clear()
        json?.keys()?.forEach { key ->
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@forEach
            val array = json.optJSONArray(key) ?: return@forEach
            val ids = sortedSetOf<String>()
            for (index in 0 until array.length()) {
                array.optString(index).takeIf { it.isNotBlank() }?.let { ids.add(it) }
            }
            if (ids.isNotEmpty()) editor.putStringSet(date.toString(), ids)
        }
        editor.apply()
    }
}
