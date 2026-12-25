package com.example.studyreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmTimeCalculatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val defaults = DefaultSchedule.create()

    @Test fun defaultScheduleHasTwelveTasksAndTwentyEightReminderPoints() {
        assertEquals(12, defaults.size)
        assertEquals(28, defaults.sumOf { it.triggers.size })
        assertEquals(28, DefaultSchedule.reminderPointCount)
    }

    @Test fun studyTasksHaveThreeTriggersAndPointTasksOne() {
        val study = defaults.first { it.id == "weekday_math_lecture" }
        val point = defaults.first { it.id == "daily_rest" }
        assertEquals(
            listOf(TriggerType.PRE_START, TriggerType.START, TriggerType.END),
            study.triggers
        )
        assertEquals(listOf(TriggerType.START), point.triggers)
    }

    @Test fun weekdayHasElevenTasksAndSundayHasThree() {
        val thursday = defaults.filter { it.occursOn(4) }
        val sunday = defaults.filter { it.occursOn(7) }
        assertEquals(11, thursday.size)
        assertEquals(3, sunday.size)
        assertTrue(sunday.any { it.id == "sunday_review" })
        assertTrue(sunday.any { it.id == "daily_rest" })
        assertTrue(sunday.any { it.id == "daily_sleep" })
    }

    @Test fun noStudyTaskStartsAtOrAfterSevenPm() {
        assertTrue(defaults.filter { it.kind == TaskKind.STUDY }.all { it.startMinute < 19 * 60 })
    }

    @Test fun studyTaskRemindsFiveMinutesBeforeStartAtStartAndAtEnd() {
        val math = defaults.first { it.id == "weekday_math_lecture" }
        assertEquals(8 * 60 + 45, AlarmTimeCalculator.triggerMinute(math, TriggerType.PRE_START))
        assertEquals(8 * 60 + 50, AlarmTimeCalculator.triggerMinute(math, TriggerType.START))
        assertEquals(10 * 60 + 20, AlarmTimeCalculator.triggerMinute(math, TriggerType.END))
    }

    @Test fun pointTaskOnlyHasItsExactTime() {
        val sleep = defaults.first { it.id == "daily_sleep" }
        assertEquals(22 * 60 + 30, AlarmTimeCalculator.triggerMinute(sleep, TriggerType.START))
        assertNull(AlarmTimeCalculator.triggerMinute(sleep, TriggerType.PRE_START))
        assertNull(AlarmTimeCalculator.triggerMinute(sleep, TriggerType.END))
        assertNull(AlarmTimeCalculator.nextTrigger(sleep, TriggerType.PRE_START, now()))
        assertNull(AlarmTimeCalculator.nextTrigger(sleep, TriggerType.END, now()))
    }

    @Test fun nextTriggerIsStrictlyInTheFutureAndRepeatsWeekly() {
        val english = defaults.first { it.id == "weekday_english" }
        // Wednesday 2026-12-23 07:56, one minute after the pre-start reminder.
        val now = ZonedDateTime.of(2026, 12, 23, 7, 56, 0, 0, zone)
        val nextPre = AlarmTimeCalculator.nextTrigger(english, TriggerType.PRE_START, now)
        assertNotNull(nextPre)
        assertEquals(LocalDate.of(2026, 12, 24), nextPre!!.toLocalDate())
        assertEquals(7, nextPre.hour)
        assertEquals(55, nextPre.minute)

        val nextStart = AlarmTimeCalculator.nextTrigger(english, TriggerType.START, now)
        assertEquals(LocalDate.of(2026, 12, 23), nextStart!!.toLocalDate())
        assertEquals(8, nextStart.hour)
        assertEquals(0, nextStart.minute)

        // At the exact trigger time, the calculator must not return "now" again.
        val atTrigger = ZonedDateTime.of(2026, 12, 24, 7, 55, 0, 0, zone)
        val following = AlarmTimeCalculator.nextTrigger(english, TriggerType.PRE_START, atTrigger)
        assertEquals(LocalDate.of(2026, 12, 25), following!!.toLocalDate())
    }

    @Test fun nextPrimaryUsesPreStartThenStartWithinTheSameOccurrence() {
        val beforeWarning = ZonedDateTime.of(2026, 12, 23, 7, 54, 0, 0, zone)
        val first = AlarmTimeCalculator.nextPrimary(defaults, beforeWarning)!!
        assertEquals("weekday_english", first.task.id)
        assertEquals(TriggerType.PRE_START, first.trigger)
        assertEquals(7, first.at.hour)
        assertEquals(55, first.at.minute)

        val afterWarning = ZonedDateTime.of(2026, 12, 23, 7, 56, 0, 0, zone)
        val second = AlarmTimeCalculator.nextPrimary(defaults, afterWarning)!!
        assertEquals("weekday_english", second.task.id)
        assertEquals(TriggerType.START, second.trigger)
        assertEquals(8, second.at.hour)

        val inEnglishClass = ZonedDateTime.of(2026, 12, 23, 8, 5, 0, 0, zone)
        val third = AlarmTimeCalculator.nextPrimary(defaults, inEnglishClass)!!
        assertEquals("weekday_math_lecture", third.task.id)
        assertEquals(TriggerType.PRE_START, third.trigger)
        assertEquals(8, third.at.hour)
        assertEquals(45, third.at.minute)
    }

    @Test fun nextPrimarySkipsPastStartButIncludesEndOfCurrentClassLater() {
        val afterMathStarts = ZonedDateTime.of(2026, 12, 23, 9, 0, 0, 0, zone)
        val next = AlarmTimeCalculator.nextPrimary(defaults, afterMathStarts)!!
        assertEquals("weekday_cs_fundamentals", next.task.id)
        assertEquals(TriggerType.PRE_START, next.trigger)
        assertEquals(10, next.at.hour)
        assertEquals(25, next.at.minute)
    }

    @Test fun endReminderCanStillBeScheduledWhileStudyBlockIsInProgress() {
        val math = defaults.first { it.id == "weekday_math_lecture" }
        val duringClass = ZonedDateTime.of(2026, 12, 23, 9, 30, 0, 0, zone)
        assertTrue(AlarmTimeCalculator.inProgressToday(math, duringClass))
        val nextEnd = AlarmTimeCalculator.nextTrigger(math, TriggerType.END, duringClass)
        assertEquals(10, nextEnd!!.hour)
        assertEquals(20, nextEnd.minute)
        val nextStart = AlarmTimeCalculator.nextTrigger(math, TriggerType.START, duringClass)
        assertEquals(LocalDate.of(2026, 12, 24), nextStart!!.toLocalDate())
        assertEquals(8, nextStart.hour)
        assertEquals(50, nextStart.minute)
        val nextPre = AlarmTimeCalculator.nextTrigger(math, TriggerType.PRE_START, duringClass)
        assertEquals(LocalDate.of(2026, 12, 24), nextPre!!.toLocalDate())
        assertEquals(8, nextPre.hour)
        assertEquals(45, nextPre.minute)
    }

    @Test fun sundayReviewOnlyFiresOnSunday() {
        val review = defaults.first { it.id == "sunday_review" }
        val friday = ZonedDateTime.of(2026, 12, 25, 8, 0, 0, 0, zone)
        val nextPre = AlarmTimeCalculator.nextTrigger(review, TriggerType.PRE_START, friday)
        assertEquals(LocalDate.of(2026, 12, 27), nextPre!!.toLocalDate())
        assertEquals(8, nextPre.hour)
        assertEquals(55, nextPre.minute)
        val nextStart = AlarmTimeCalculator.nextTrigger(review, TriggerType.START, friday)
        assertEquals(9, nextStart!!.hour)
        assertEquals(0, nextStart.minute)
        val nextEnd = AlarmTimeCalculator.nextTrigger(review, TriggerType.END, friday)
        assertEquals(11, nextEnd!!.hour)
        assertEquals(0, nextEnd.minute)
    }

    @Test fun disabledTaskHasNoNextTrigger() {
        val rest = defaults.first { it.id == "daily_rest" }.copy(enabled = false)
        val now = ZonedDateTime.of(2026, 12, 25, 18, 0, 0, 0, zone)
        assertNull(AlarmTimeCalculator.nextTrigger(rest, TriggerType.START, now))
    }

    @Test fun everyDayTaskSchedulesTomorrowAfterTodaysTimePassed() {
        val sleep = defaults.first { it.id == "daily_sleep" }
        val now = ZonedDateTime.of(2026, 12, 25, 22, 31, 0, 0, zone)
        val next = AlarmTimeCalculator.nextTrigger(sleep, TriggerType.START, now)
        assertEquals(LocalDate.of(2026, 12, 26), next!!.toLocalDate())
        assertEquals(22, next.hour)
        assertEquals(30, next.minute)
    }

    @Test fun nextPrimarySkipsTasksManuallyCompletedForThatDate() {
        val now = ZonedDateTime.of(2026, 12, 23, 7, 56, 0, 0, zone)
        val next = AlarmTimeCalculator.nextPrimary(defaults, now) { task, date ->
            task.id == "weekday_english" && date == LocalDate.of(2026, 12, 23)
        }!!
        assertEquals("weekday_math_lecture", next.task.id)
        assertEquals(TriggerType.PRE_START, next.trigger)
        assertEquals(8, next.at.hour)
        assertEquals(45, next.at.minute)
    }

    private fun now(): ZonedDateTime =
        ZonedDateTime.of(2026, 12, 25, 12, 0, 0, 0, zone)
}
