package com.example.studyreminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ReminderLogEntry(
    val at: Long,
    val taskId: String,
    val title: String,
    val trigger: String,
    val event: String
)

/**
 * Local ring history: the last 80 reminder lifecycle events. Used by the
 * reliability centre so "did it fire / did I complete or snooze it" is
 * inspectable without sending any analytics anywhere.
 */
object ReminderLogStore {
    private const val PREFS = "lawstudy_reminder_log"
    private const val KEY = "entries_v1"
    private const val LIMIT = 80

    const val EVENT_SHOWN = "shown"
    const val EVENT_SKIPPED_DONE = "skipped_done"
    const val EVENT_COMPLETED = "completed"
    const val EVENT_SNOOZED = "snoozed"
    const val EVENT_NO_PERMISSION = "no_permission"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun add(context: Context, task: StudyTask, trigger: TriggerType, event: String) {
        val array = readArray(context)
        array.put(
            JSONObject()
                .put("at", System.currentTimeMillis())
                .put("taskId", task.id)
                .put("title", task.title)
                .put("trigger", trigger.name)
                .put("event", event)
        )
        val trimmed = JSONArray()
        val from = (array.length() - LIMIT).coerceAtLeast(0)
        for (index in from until array.length()) trimmed.put(array.get(index))
        prefs(context).edit().putString(KEY, trimmed.toString()).apply()
    }

    fun all(context: Context): List<ReminderLogEntry> {
        val array = readArray(context)
        val result = ArrayList<ReminderLogEntry>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            result.add(
                ReminderLogEntry(
                    at = obj.optLong("at"),
                    taskId = obj.optString("taskId"),
                    title = obj.optString("title"),
                    trigger = obj.optString("trigger"),
                    event = obj.optString("event")
                )
            )
        }
        return result.sortedByDescending { it.at }
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    private fun readArray(context: Context): JSONArray = try {
        val raw = prefs(context).getString(KEY, null)
        if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
    } catch (_: Exception) {
        JSONArray()
    }

    val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    fun eventLabel(event: String): String = when (event) {
        EVENT_SHOWN -> "已显示提醒"
        EVENT_SKIPPED_DONE -> "已跳过（已完成）"
        EVENT_COMPLETED -> "已完成"
        EVENT_SNOOZED -> "已稍后 5 分钟"
        EVENT_NO_PERMISSION -> "未显示：缺少通知权限"
        else -> event
    }

    fun triggerLabel(trigger: String): String = when (trigger) {
        TriggerType.PRE_START.name -> "提前 5 分钟"
        TriggerType.START.name -> "开始"
        TriggerType.END.name -> "结束"
        else -> trigger
    }

    fun formattedTime(at: Long): String =
        Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(timeFormatter)
}
