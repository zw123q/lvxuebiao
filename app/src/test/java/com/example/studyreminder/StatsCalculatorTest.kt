package com.example.studyreminder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsCalculatorTest {
    private val friday = LocalDate.of(2026, 12, 25)

    private fun task(
        id: String,
        days: Set<Int>,
        enabled: Boolean = true,
        end: Int? = 540
    ) = StudyTask(
        id = id,
        title = id,
        startMinute = 480,
        endMinute = end,
        repeatDays = days,
        enabled = enabled,
        fullScreen = false,
        completionStandard = "",
        kind = if (end == null) TaskKind.PREP else TaskKind.STUDY
    )

    private val tasks = listOf(
        task("a", DefaultSchedule.WEEKDAYS),
        task("b", DefaultSchedule.WEEKDAYS),
        task("c", DefaultSchedule.SUNDAY),
        task("d", DefaultSchedule.EVERY_DAY, enabled = false)
    )

    @Test fun dayCountsOnlyEnabledTasksThatOccurThatWeekday() {
        val day = StatsCalculator.day(
            tasks,
            mapOf(friday to setOf("a", "d", "nope")),
            friday
        )
        assertEquals(2, day.scheduled)
        assertEquals(1, day.completed)
        assertEquals(50, day.rate)
        assertEquals(1, StatsCalculator.day(tasks, emptyMap(), LocalDate.of(2026, 12, 27)).scheduled)
    }

    @Test fun weeklyReportAndSevenDayWindowUseManualCompletions() {
        val report = StatsCalculator.report(
            tasks,
            mapOf(
                LocalDate.of(2026, 12, 24) to setOf("a"),
                friday to setOf("b")
            ),
            friday
        )
        assertEquals(2, report.today.scheduled)
        assertEquals(1, report.today.completed)
        assertEquals(2, report.weekCompleted)
        assertEquals(10, report.weekScheduled)
        assertEquals(20, report.weekRate)
        assertEquals(7, report.thisWeek.size)
        assertEquals(7, report.lastSevenDays.size)
        assertEquals(LocalDate.of(2026, 12, 21), report.thisWeek.first().date)
        assertEquals(LocalDate.of(2026, 12, 19), report.lastSevenDays.first().date)
        assertEquals(1, report.thisWeek.last().scheduled)
    }

    @Test fun streakCountsFromTodayOrYesterdayAndIgnoresInvalidCompletions() {
        val report = StatsCalculator.report(
            tasks,
            mapOf(
                LocalDate.of(2026, 12, 22) to setOf("a"),
                LocalDate.of(2026, 12, 23) to setOf("a"),
                LocalDate.of(2026, 12, 24) to setOf("a"),
                LocalDate.of(2026, 12, 20) to setOf("a"), // Sunday: "a" does not occur
                LocalDate.of(2026, 12, 19) to setOf("hidden")
            ),
            friday
        )
        assertEquals(3, report.streak)
        assertEquals(3, report.bestStreak)
        val afterToday = StatsCalculator.report(
            tasks,
            mapOf(
                LocalDate.of(2026, 12, 24) to setOf("a"),
                friday to setOf("a")
            ),
            friday
        )
        assertEquals(2, afterToday.streak)
        assertEquals(2, afterToday.bestStreak)
    }

    @Test fun aGapResetsTheCurrentStreakButKeepsBestStreak() {
        val report = StatsCalculator.report(
            tasks,
            mapOf(
                LocalDate.of(2026, 12, 21) to setOf("a"),
                LocalDate.of(2026, 12, 22) to setOf("a"),
                LocalDate.of(2026, 12, 24) to setOf("a"),
                friday to setOf("a")
            ),
            friday
        )
        assertEquals(2, report.streak)
        assertEquals(2, report.bestStreak)
    }

    @Test fun integerRatesAndEmptyDaysAreSafe() {
        assertEquals(66, DayProgress(friday, 3, 2).rate)
        assertEquals(0, DayProgress(friday, 0, 0).rate)
        val empty = StatsCalculator.report(emptyList(), emptyMap(), friday)
        assertEquals(0, empty.weekRate)
        assertEquals(0, empty.streak)
        assertEquals(0, empty.bestStreak)
    }
}
