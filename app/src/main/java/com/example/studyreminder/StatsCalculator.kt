package com.example.studyreminder

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class DayProgress(
    val date: LocalDate,
    val scheduled: Int,
    val completed: Int
) {
    val rate: Int
        get() = if (scheduled == 0) 0 else ((completed * 100.0) / scheduled).toInt()
}

data class StatsReport(
    val today: DayProgress,
    val weekCompleted: Int,
    val weekScheduled: Int,
    val streak: Int,
    val bestStreak: Int,
    val lastSevenDays: List<DayProgress>,
    val thisWeek: List<DayProgress>
) {
    val weekRate: Int
        get() = if (weekScheduled == 0) 0 else ((weekCompleted * 100.0) / weekScheduled).toInt()
}

/**
 * Pure statistics helpers. A scheduled item is an enabled task that occurs on
 * that date. A completed item must both occur and carry a persisted done mark.
 */
object StatsCalculator {

    fun day(
        tasks: List<StudyTask>,
        completions: Map<LocalDate, Set<String>>,
        date: LocalDate
    ): DayProgress {
        val scheduled = tasks.filter { it.enabled && it.occursOn(date.dayOfWeek.value) }
        val done = completions[date].orEmpty()
        return DayProgress(date, scheduled.size, scheduled.count { it.id in done })
    }

    fun report(
        tasks: List<StudyTask>,
        completions: Map<LocalDate, Set<String>>,
        today: LocalDate = LocalDate.now()
    ): StatsReport {
        val todayStats = day(tasks, completions, today)
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisWeek = (0..6).map { offset -> day(tasks, completions, weekStart.plusDays(offset.toLong())) }
        val daysThroughToday = thisWeek.filter { !it.date.isAfter(today) }
        val lastSeven = (6 downTo 0).map { offset ->
            day(tasks, completions, today.minusDays(offset.toLong()))
        }

        // A "check-in" day has at least one real completed task.
        val checkIns = completions.mapNotNull { (date, ids) ->
            val valid = !date.isAfter(today) &&
                tasks.any { it.enabled && it.occursOn(date.dayOfWeek.value) && it.id in ids }
            if (valid) date else null
        }.toSortedSet()
        var cursor = if (today in checkIns) today else today.minusDays(1)
        var streak = 0
        while (cursor in checkIns) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        checkIns.forEach { date ->
            run = if (previous != null && previous!!.plusDays(1) == date) run + 1 else 1
            best = maxOf(best, run)
            previous = date
        }
        return StatsReport(
            today = todayStats,
            weekCompleted = daysThroughToday.sumOf { it.completed },
            weekScheduled = daysThroughToday.sumOf { it.scheduled },
            streak = streak,
            bestStreak = best,
            lastSevenDays = lastSeven,
            thisWeek = thisWeek
        )
    }
}
