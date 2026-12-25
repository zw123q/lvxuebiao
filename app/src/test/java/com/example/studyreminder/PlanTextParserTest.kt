package com.example.studyreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTextParserTest {

    private val sample = """
        # 广东专升本计算机备考计划
        周一至周六
        07:50 准备开始上午学习
        08:00-08:40 英语单词+政治选择题 | 单词50个 + 政治选择题30道
        08:50-10:20 高数听课+例题手算 | 杰哥课1节，例题必须手算，10:20结束
        10:30-11:30 计算机C语言/数据结构
        14:00-15:30 高数限时刷题
        每天
        19:00 晚上休息，不安排学习
        22:30 睡觉提醒
        周日 09:00-11:00 周复盘+补错题
    """.trimIndent()

    @Test fun parsesTitleSectionHeadingsTimesStandardsAndCounts() {
        val plan = PlanTextParser.parse(sample)
        assertEquals("广东专升本计算机备考计划", plan.planTitle)
        assertEquals(8, plan.tasks.size)
        assertEquals(18, plan.reminderPointCount)

        val english = plan.tasks.first { it.title.contains("英语单词") }
        assertEquals(8 * 60, english.startMinute)
        assertEquals(8 * 60 + 40, english.endMinute)
        assertEquals(TaskKind.STUDY, english.kind)
        assertEquals("单词50个 + 政治选择题30道", english.completionStandard)
        assertEquals(DefaultSchedule.WEEKDAYS, english.repeatDays)
        assertEquals(3, english.triggers.size)

        val prep = plan.tasks.first { it.title == "准备开始上午学习" }
        assertEquals(TaskKind.PREP, prep.kind)
        assertNull(prep.endMinute)
        assertEquals(1, prep.triggers.size)
        assertTrue(prep.completionStandard.contains("到点提醒"))

        val rest = plan.tasks.first { it.title == "晚上休息，不安排学习" }
        assertEquals(TaskKind.REST, rest.kind)
        assertEquals(DefaultSchedule.EVERY_DAY, rest.repeatDays)

        val sleep = plan.tasks.first { it.title == "睡觉提醒" }
        assertEquals(TaskKind.SLEEP, sleep.kind)
        assertEquals(DefaultSchedule.EVERY_DAY, sleep.repeatDays)

        val review = plan.tasks.first { it.title == "周复盘+补错题" }
        assertEquals(DefaultSchedule.SUNDAY, review.repeatDays)
        assertEquals(9 * 60, review.startMinute)
        assertEquals(11 * 60, review.endMinute)
    }

    @Test fun acceptsChineseTimeAndAfternoonPrefixes() {
        val plan = PlanTextParser.parse(
            """
            # 周末自考计划
            下午 2:00-3:30 高数限时刷题
            晚上 8:00 复盘错题
            上午 7:50 背单词
            """.trimIndent()
        )
        assertEquals("周末自考计划", plan.planTitle)
        assertEquals(3, plan.tasks.size)
        val math = plan.tasks.first { it.title.contains("高数") }
        assertEquals(14 * 60, math.startMinute)
        assertEquals(15 * 60 + 30, math.endMinute)
        val review = plan.tasks.first { it.title.contains("复盘") }
        assertEquals(20 * 60, review.startMinute)
        val words = plan.tasks.first { it.title.contains("单词") }
        assertEquals(7 * 60 + 50, words.startMinute)
    }

    @Test fun acceptsTitleBeforeTimeAndAutoGeneratesStandard() {
        val plan = PlanTextParser.parse("背单词 08:00-08:40")
        assertEquals(1, plan.tasks.size)
        val task = plan.tasks.single()
        assertEquals("背单词", task.title)
        assertEquals("完成「背单词」，08:40 结束。", task.completionStandard)
    }

    @Test fun recognizesPerLineDaysAndWeekdayRanges() {
        val plan = PlanTextParser.parse(
            """
            周一至周五 08:00-09:00 英语背单词
            周日 09:00-11:00 周复盘+补错题
            18:00-18:40 错题复盘
            """.trimIndent()
        )
        assertEquals(3, plan.tasks.size)
        assertEquals(setOf(1, 2, 3, 4, 5), plan.tasks.first { it.title.contains("单词") }.repeatDays)
        assertEquals(setOf(7), plan.tasks.first { it.title.contains("周复盘") }.repeatDays)
        // No current day section was set, so a study task defaults to Mon–Sat.
        assertEquals(DefaultSchedule.WEEKDAYS, plan.tasks.first { it.title == "错题复盘" }.repeatDays)
    }

    @Test fun explicitDayHeadingAppliesToFollowingTasksUntilChanged() {
        val plan = PlanTextParser.parse(
            """
            周一、周三、周五
            08:00-09:00 英语
            周日单独
            09:00-11:00 周复盘
            """.trimIndent()
        )
        assertEquals(setOf(1, 3, 5), plan.tasks.first { it.title == "英语" }.repeatDays)
        assertEquals(setOf(7), plan.tasks.first { it.title == "周复盘" }.repeatDays)
    }

    @Test fun generatesPlanHeaderWhenNoTitleIsPasted() {
        val plan = PlanTextParser.parse("07:50 准备开始\n08:00-08:40 英语")
        assertEquals("我的学习计划 · 2 项", plan.planTitle)
        assertEquals(2, plan.tasks.size)
    }

    @Test fun recognizesExplicitTitleMetadataAndDailyKeyword() {
        val plan = PlanTextParser.parse(
            """
            标题：法律职业资格考试计划
            每天 07:30 晨读
            每天 22:30 睡觉提醒
            """.trimIndent()
        )
        assertEquals("法律职业资格考试计划", plan.planTitle)
        assertEquals(DefaultSchedule.EVERY_DAY, plan.tasks.first().repeatDays)
        assertEquals(2, plan.tasks.size)
    }

    @Test fun invalidLinesAreIgnoredAndNoValidTimesMeansNoTasks() {
        val plan = PlanTextParser.parse(
            """
            # 我的计划
            今天也要认真学习
            08:00-07:00 这条时间写反了
            """.trimIndent()
        )
        assertTrue(plan.tasks.isEmpty())
        assertEquals("我的计划", plan.planTitle)
    }

    @Test fun duplicateLinesAreCollapsedAndTasksAreSortedByTime() {
        val plan = PlanTextParser.parse(
            """
            09:00-10:00 背单词
            08:00-08:40 英语
            09:00-10:00 背单词
            """.trimIndent()
        )
        assertEquals(2, plan.tasks.size)
        assertEquals("英语", plan.tasks.first().title)
    }

    @Test fun completionStandardCanUseTheStandardColonForm() {
        val plan = PlanTextParser.parse("08:00-08:40 英语 完成标准：完成 50 个单词")
        val task = plan.tasks.single()
        assertEquals("英语", task.title)
        assertEquals("完成 50 个单词", task.completionStandard)
    }

    @Test fun ignoredLinesBecomeLineNumberedEditableIssues() {
        val plan = PlanTextParser.parse(
            """
            # 我的计划
            今天也要认真学习
            08:00-07:00 这条时间写反了
            08:00-08:40
            """.trimIndent()
        )
        assertTrue(plan.tasks.isEmpty())
        assertEquals(3, plan.issues.size)
        assertEquals(2, plan.issues[0].lineNumber)
        assertTrue(plan.issues[0].reason.contains("没有识别到时间"))
        assertEquals(3, plan.issues[1].lineNumber)
        assertTrue(plan.issues[1].reason.contains("结束时间"))
        assertEquals(4, plan.issues[2].lineNumber)
        assertTrue(plan.issues[2].reason.contains("缺少任务名称"))
    }

    @Test fun validSampleHasNoIssues() {
        val plan = PlanTextParser.parse(sample)
        assertTrue(plan.issues.isEmpty())
    }
}
