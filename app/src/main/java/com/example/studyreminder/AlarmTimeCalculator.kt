package com.example.studyreminder

import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.LocalDate

/**
 * Pure date/time logic so the alarm calculations can be unit tested on the JVM.
 */
object AlarmTimeCalculator {

    fun triggerMinute(task: StudyTask, trigger: TriggerType): Int? = when (trigger) {
        TriggerType.PRE_START -> if (task.isStudy) task.startMinute - 5 else null
        TriggerType.START -> task.startMinute
        TriggerType.END -> task.endMinute
    }

    /**
     * Next occurrence for one trigger, strictly after [now]. A task can repeat
     * on any subset of the seven weekdays.
     */
    fun nextTrigger(task: StudyTask, trigger: TriggerType, now: ZonedDateTime): ZonedDateTime? {
        if (!task.enabled || task.repeatDays.isEmpty()) return null
        val minute = triggerMinute(task, trigger) ?: return null
        if (minute !in 0..1439) return null
        if (trigger == TriggerType.PRE_START && !task.isStudy) return null
        if (trigger == TriggerType.END && task.endMinute == null) return null

        val localTime = LocalTime.of(minute / 60, minute % 60)
        // Today plus the following seven days covers a full weekly cycle.
        for (offset in 0..7L) {
            val date = now.toLocalDate().plusDays(offset)
            if (!task.repeatDays.contains(date.dayOfWeek.value)) continue
            val candidate = ZonedDateTime.of(date, localTime, now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    data class NextReminder(
        val task: StudyTask,
        val trigger: TriggerType,
        val at: ZonedDateTime
    )

    /**
     * The next "upcoming item" for the home hero card.
     *
     * A point task contributes its point time. A study task contributes its
     * next pre-start or start reminder (whichever comes first), never its end
     * reminder: the hero card answers "which task is next", not "what happens
     * next on the current task".
     */
    fun nextPrimary(
        tasks: List<StudyTask>,
        now: ZonedDateTime,
        isCompleted: (StudyTask, LocalDate) -> Boolean = { _, _ -> false }
    ): NextReminder? =
        tasks.asSequence()
            .filter { it.enabled }
            .mapNotNull { task ->
                val candidates = ArrayList<Pair<TriggerType, ZonedDateTime>>(2)
                if (task.isStudy) {
                    nextTrigger(task, TriggerType.PRE_START, now)?.let {
                        candidates.add(TriggerType.PRE_START to it)
                    }
                }
                nextTrigger(task, TriggerType.START, now)?.let {
                    candidates.add(TriggerType.START to it)
                }
                candidates
                    .filterNot { (_, at) -> isCompleted(task, at.toLocalDate()) }
                    .minByOrNull { it.second }
                    ?.let { (trigger, at) ->
                    NextReminder(task, trigger, at)
                }
            }
            .minByOrNull { it.at }

    /** True once a task that occurs today has reached its end (or point) time. */
    fun completedToday(task: StudyTask, now: ZonedDateTime): Boolean {
        if (!task.occursOn(now.dayOfWeek.value)) return false
        val finishMinute = task.endMinute ?: task.startMinute
        return now.toLocalTime().toSecondOfDay() >= finishMinute * 60
    }

    /** True while a two-part study task is in its study block. */
    fun inProgressToday(task: StudyTask, now: ZonedDateTime): Boolean {
        val end = task.endMinute ?: return false
        if (!task.occursOn(now.dayOfWeek.value)) return false
        val seconds = now.toLocalTime().toSecondOfDay()
        return seconds >= task.startMinute * 60 && seconds < end * 60
    }
}
