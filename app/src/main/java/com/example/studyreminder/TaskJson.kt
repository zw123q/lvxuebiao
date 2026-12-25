package com.example.studyreminder

import org.json.JSONArray
import org.json.JSONObject

/** Single JSON codec for tasks, shared by the store, plan library and backups. */
object TaskJson {

    fun encodeTasks(tasks: List<StudyTask>): String {
        val array = JSONArray()
        tasks.forEach { array.put(encodeTask(it)) }
        return array.toString()
    }

    fun decodeTasks(raw: String): List<StudyTask> {
        val array = JSONArray(raw)
        val result = ArrayList<StudyTask>(array.length())
        for (index in 0 until array.length()) {
            result.add(decodeTask(array.getJSONObject(index)))
        }
        return result
    }

    fun encodeTask(task: StudyTask): JSONObject = JSONObject().apply {
        put("id", task.id)
        put("title", task.title)
        put("startMinute", task.startMinute)
        put("endMinute", task.endMinute ?: JSONObject.NULL)
        put("repeatDays", JSONArray(task.repeatDays.sorted()))
        put("enabled", task.enabled)
        put("fullScreen", task.fullScreen)
        put("completionStandard", task.completionStandard)
        put("kind", task.kind.name)
    }

    fun decodeTask(json: JSONObject): StudyTask {
        val days = sortedSetOf<Int>()
        val dayArray = json.optJSONArray("repeatDays") ?: JSONArray()
        for (index in 0 until dayArray.length()) {
            val day = dayArray.optInt(index)
            if (day in 1..7) days.add(day)
        }
        val endMinute = if (json.isNull("endMinute")) {
            null
        } else {
            json.optInt("endMinute", -1).takeIf { it in 0..1439 }
        }
        val kind = runCatching { TaskKind.valueOf(json.optString("kind", TaskKind.STUDY.name)) }
            .getOrDefault(TaskKind.STUDY)
        return StudyTask(
            id = json.optString("id").ifBlank { "task_${System.nanoTime()}" },
            title = json.optString("title", "未命名任务"),
            startMinute = json.optInt("startMinute", 0).coerceIn(0, 1439),
            endMinute = endMinute,
            repeatDays = days,
            enabled = json.optBoolean("enabled", true),
            fullScreen = json.optBoolean("fullScreen", false),
            completionStandard = json.optString("completionStandard", ""),
            kind = kind
        )
    }
}
