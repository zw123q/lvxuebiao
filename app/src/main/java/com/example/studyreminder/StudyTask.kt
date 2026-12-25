package com.example.studyreminder

enum class TaskKind { STUDY, PREP, REST, SLEEP }

enum class TriggerType { PRE_START, START, END }

/**
 * A weekly reminder definition. For a study task [endMinute] is set and two
 * alarms are created: 5 minutes before [startMinute], at [startMinute], and
 * at [endMinute]. A point task has no end and fires once at [startMinute].
 *
 * Repeat days use java.time numbering: 1 = Monday ... 7 = Sunday.
 */
data class StudyTask(
    val id: String,
    val title: String,
    val startMinute: Int,
    val endMinute: Int?,
    val repeatDays: Set<Int>,
    val enabled: Boolean,
    val fullScreen: Boolean,
    val completionStandard: String,
    val kind: TaskKind
) {
    val isStudy: Boolean get() = endMinute != null

    val triggers: List<TriggerType>
        get() = if (isStudy) {
            listOf(TriggerType.PRE_START, TriggerType.START, TriggerType.END)
        } else {
            listOf(TriggerType.START)
        }

    fun occursOn(dayOfWeek: Int): Boolean = repeatDays.contains(dayOfWeek)
}

object DefaultSchedule {
    const val DEFAULT_PLAN_TITLE = "广东专升本 · 计算机"
    const val DEFAULT_PLAN_SOURCE = "内置模板"

    val WEEKDAYS: Set<Int> = setOf(1, 2, 3, 4, 5, 6)
    val SUNDAY: Set<Int> = setOf(7)
    val EVERY_DAY: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7)

    /**
     * The complete built-in 广东专升本计算机 schedule.
     *
     * 9 weekday-only entries + 1 Sunday-only entry + 2 every-day entries = 12.
     * 7 weekday study entries (3 triggers each) + 2 weekday prep entries
     * + 1 Sunday study entry (3 triggers) + 2 every-day point entries = 28.
     *
     * The 19:00 rest and 22:30 sleep reminders repeat every day, including
     * Sunday, so a Sunday still has rest/sleep reminders after the review block.
     */
    fun create(): List<StudyTask> = listOf(
        StudyTask(
            id = "weekday_prep_am",
            title = "准备开始上午学习",
            startMinute = 7 * 60 + 50,
            endMinute = null,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "桌面收拾好，水杯加满，翻开今日学习表。",
            kind = TaskKind.PREP
        ),
        StudyTask(
            id = "weekday_english",
            title = "英语单词+政治选择题",
            startMinute = 8 * 60,
            endMinute = 8 * 60 + 40,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "单词 50 个 + 政治选择题 30 道，08:40 结束",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_math_lecture",
            title = "高数听课+例题手算",
            startMinute = 8 * 60 + 50,
            endMinute = 10 * 60 + 20,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "杰哥课1节，例题必须手算，10:20结束",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "sunday_review",
            title = "周复盘+补错题",
            startMinute = 9 * 60,
            endMinute = 11 * 60,
            repeatDays = SUNDAY,
            enabled = true,
            fullScreen = false,
            completionStandard = "复盘本周错题，补齐薄弱章节，11:00 结束。",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_cs_fundamentals",
            title = "计算机C语言/数据结构",
            startMinute = 10 * 60 + 30,
            endMinute = 11 * 60 + 30,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "C 语言 1 章 + 数据结构 2 道算法题，11:30 结束",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_prep_pm",
            title = "准备开始下午学习",
            startMinute = 13 * 60 + 50,
            endMinute = null,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "收好手机，倒杯水，翻开下午的题本。",
            kind = TaskKind.PREP
        ),
        StudyTask(
            id = "weekday_math_practice",
            title = "高数限时刷题",
            startMinute = 14 * 60,
            endMinute = 15 * 60 + 30,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "限时完成一套题，错题标出，15:30 停笔。",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_cs_past",
            title = "计算机广东真题",
            startMinute = 15 * 60 + 45,
            endMinute = 17 * 60,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "完成 1 套广东真题，选择题对答案并记分。",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_english_reading",
            title = "英语阅读/语法填空",
            startMinute = 17 * 60,
            endMinute = 17 * 60 + 45,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "阅读 2 篇 + 语法填空 1 篇，生词记下。",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "weekday_review",
            title = "错题复盘",
            startMinute = 18 * 60,
            endMinute = 18 * 60 + 40,
            repeatDays = WEEKDAYS,
            enabled = true,
            fullScreen = false,
            completionStandard = "整理今日错题，写出错因，18:40 收尾。",
            kind = TaskKind.STUDY
        ),
        StudyTask(
            id = "daily_rest",
            title = "晚上休息，不安排学习",
            startMinute = 19 * 60,
            endMinute = null,
            repeatDays = EVERY_DAY,
            enabled = true,
            fullScreen = false,
            completionStandard = "合上书本，今晚好好休息。",
            kind = TaskKind.REST
        ),
        StudyTask(
            id = "daily_sleep",
            title = "睡觉提醒",
            startMinute = 22 * 60 + 30,
            endMinute = null,
            repeatDays = EVERY_DAY,
            enabled = true,
            fullScreen = false,
            completionStandard = "放下手机，准备睡觉，明天 07:50 见。",
            kind = TaskKind.SLEEP
        )
    ).sortedWith(compareBy({ it.startMinute }, { it.id }))

    /** The five weekday-only rows shown in the built-in import preview. */
    fun weekdayPreview(): List<StudyTask> =
        create().filter { it.repeatDays == WEEKDAYS }.sortedBy { it.startMinute }.take(5)

    val reminderPointCount: Int
        get() = create().sumOf { it.triggers.size }
}
