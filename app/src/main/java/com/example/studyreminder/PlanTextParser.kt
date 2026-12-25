package com.example.studyreminder

import java.util.Locale
import kotlin.math.abs

data class ParsedPlan(
    val planTitle: String,
    val tasks: List<StudyTask>,
    val issues: List<PlanParseIssue> = emptyList()
) {
    val reminderPointCount: Int get() = tasks.sumOf { it.triggers.size }
}

data class PlanParseIssue(
    val lineNumber: Int,
    val raw: String,
    val reason: String
)

/**
 * Turns pasted notes into a weekly study plan.
 *
 * Supported line shapes (all optional parts are tolerated):
 *
 *   07:50 准备开始上午学习
 *   08:00-08:40 英语单词+政治选择题 | 单词 50 个
 *   下午 2:00-3:30 高数限时刷题
 *   周日 09:00-11:00 周复盘+补错题
 *
 * It also understands day section headings such as "周一至周六", "每天" and
 * "周日单独", optional "# title" lines, and "完成标准：…" suffixes. This is a
 * text organiser, not an AI service: every rule below is deterministic and
 * works fully offline.
 */
object PlanTextParser {

    const val SAMPLE_TEXT = """# 广东专升本计算机备考计划
周一至周六
07:50 准备开始上午学习
08:00-08:40 英语单词+政治选择题 | 单词 50 个 + 政治选择题 30 道
08:50-10:20 高数听课+例题手算 | 杰哥课1节，例题必须手算，10:20结束
10:30-11:30 计算机C语言/数据结构
14:00-15:30 高数限时刷题
每天
19:00 晚上休息，不安排学习
22:30 睡觉提醒
周日 09:00-11:00 周复盘+补错题"""

    private enum class Period { AM, PM, NOON }

    private val rangeRegex = Regex(
        """(?<!\d)([01]?\d|2[0-3])\s*:\s*([0-5]\d)\s*[-–—~〜至到]\s*([01]?\d|2[0-3])\s*:\s*([0-5]\d)(?!\d)"""
    )
    private val singleTimeRegex = Regex("""(?<!\d)([01]?\d|2[0-3])\s*:\s*([0-5]\d)(?!\d)""")
    private val dayCharRegex = Regex("""(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val dayRangeRegex = Regex(
        """(?:周|星期|礼拜)\s*([一二三四五六日天])\s*(?:至|到|[-–—~〜])\s*(?:周|星期|礼拜)?\s*([一二三四五六日天])"""
    )
    private val periodRegex = Regex("""上午|下午|晚上|傍晚|早上|早晨|中午|午间|晚间""")
    private val dayPhraseRegex = Regex(
        """每天|每日|天天|工作日|周末|(?:周|星期|礼拜)\s*[一二三四五六日天](?:\s*(?:至|到|[-–—~〜])\s*(?:周|星期|礼拜)?\s*[一二三四五六日天])?"""
    )
    private val standardPrefixRegex = Regex("""^\s*(?:完成标准|标准)\s*[:：]\s*""")
    private val titlePrefixRegex = Regex("""^\s*(?:计划(?:名称|标题)?|学习计划|标题|名称|主题)\s*[:：]\s*(.+)$""")
    private val bulletRegex = Regex("""^[\s>*•·\-–—]+""")
    private val numberingRegex = Regex("""^\d{1,2}\s*[.、)）]\s*""")
    private val hashRegex = Regex("""^#{1,6}\s*""")

    fun parse(input: String): ParsedPlan {
        val normalized = normalize(input)
        var currentDays: Set<Int>? = null
        var currentPeriod: Period? = null
        var explicitTitle: String? = null
        val rawTasks = ArrayList<StudyTask>()
        val issues = ArrayList<PlanParseIssue>()

        normalized.lineSequence().forEachIndexed { index, sourceLine ->
            val lineNumber = index + 1
            val original = sourceLine.trim()
            if (original.isEmpty()) return@forEachIndexed
            val withoutHash = original.replace(hashRegex, "")
            val line = withoutHash.replace(bulletRegex, "").replace(numberingRegex, "").trim()
            if (line.isEmpty()) return@forEachIndexed

            val range = rangeRegex.find(line)
            val single = if (range == null) singleTimeRegex.find(line) else null
            val timeMatch = range ?: single

            if (timeMatch == null) {
                val meta = titlePrefixRegex.matchEntire(line)
                if (meta != null) {
                    explicitTitle = cleanTitleCandidate(meta.groupValues[1]).ifBlank { explicitTitle }
                    return@forEachIndexed
                }

                val days = parseDays(line)
                if (days != null && isPureDayHeading(line)) {
                    currentDays = days
                    currentPeriod = periodFromText(line)
                    return@forEachIndexed
                }

                val period = periodFromText(line)
                if (period != null && stripDayAndPeriod(line).isBlank()) {
                    currentPeriod = period
                    return@forEachIndexed
                }

                if (explicitTitle == null && rawTasks.isEmpty()) {
                    val candidate = cleanTitleCandidate(line)
                    if (candidate.isNotBlank()) explicitTitle = candidate
                    return@forEachIndexed
                }
                issues.add(PlanParseIssue(lineNumber, original, "没有识别到时间，已忽略"))
                return@forEachIndexed
            }

            val prefixBefore = line.substring(0, timeMatch.range.first)
            val suffixAfter = line.substring(timeMatch.range.last + 1)
            val lineDays = parseDays(prefixBefore)
            val linePeriod = periodFromText(prefixBefore) ?: currentPeriod

            var start: Int
            var end: Int? = null
            if (range != null) {
                start = range.groupValues[1].toInt() * 60 + range.groupValues[2].toInt()
                end = range.groupValues[3].toInt() * 60 + range.groupValues[4].toInt()
            } else {
                val match = single ?: return@forEachIndexed
                start = match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt()
            }

            start = applyPeriod(start, linePeriod)
            if (end != null) {
                end = applyPeriod(end, linePeriod)!!
                // "12:30-1:30" means the end is in the afternoon; a reversed
                // "08:00-07:00" is a typo and should not silently become 19:00.
                if (end < start && start >= 12 * 60 && end + 12 * 60 <= 1439 &&
                    end + 12 * 60 > start
                ) {
                    end += 12 * 60
                }
                if (end <= start) {
                    issues.add(PlanParseIssue(lineNumber, original, "结束时间需要晚于开始时间"))
                    return@forEachIndexed
                }
            }
            if (start !in 0..1439) {
                issues.add(PlanParseIssue(lineNumber, original, "时间超出范围"))
                return@forEachIndexed
            }

            val prefixTitle = stripDayAndPeriod(prefixBefore)
                .trim(' ', '\t', ',', '，', '、', ':', '：', '-', '—', ';', '；')
            val suffixBody = suffixAfter.trim().trimStart('|', '｜', '-', '—', '，', ',', ' ', ':', '：')
            val rawSuffix = suffixAfter.trim()

            val (titleRaw, standardRaw) = when {
                suffixBody.isEmpty() -> splitTitleAndStandard(prefixTitle)
                prefixTitle.isNotEmpty() &&
                    (rawSuffix.startsWith("|") || rawSuffix.startsWith("｜") || suffixBody.contains("完成标准")) -> {
                    val (_, standardFromSuffix) = splitTitleAndStandard(suffixBody)
                    prefixTitle to (standardFromSuffix ?: suffixBody)
                }
                prefixTitle.isNotEmpty() -> splitTitleAndStandard("$prefixTitle $suffixBody")
                else -> splitTitleAndStandard(suffixBody)
            }

            val title = cleanTitleCandidate(titleRaw)
            if (title.isEmpty()) {
                issues.add(PlanParseIssue(lineNumber, original, "缺少任务名称"))
                return@forEachIndexed
            }

            val isStudy = end != null
            val kind = when {
                title.contains("睡") -> TaskKind.SLEEP
                title.contains("休息") -> TaskKind.REST
                !isStudy -> TaskKind.PREP
                else -> TaskKind.STUDY
            }
            val repeatDays = lineDays ?: currentDays ?: if (kind == TaskKind.REST || kind == TaskKind.SLEEP) {
                DefaultSchedule.EVERY_DAY
            } else {
                DefaultSchedule.WEEKDAYS
            }
            val standard = standardRaw?.takeIf { it.isNotBlank() }
                ?: autoCompletionStandard(title, end)

            rawTasks.add(
                StudyTask(
                    id = "pending",
                    title = title,
                    startMinute = start,
                    endMinute = end,
                    repeatDays = repeatDays,
                    enabled = true,
                    fullScreen = false,
                    completionStandard = standard,
                    kind = kind
                )
            )
        }

        val unique = rawTasks
            .sortedWith(compareBy({ it.startMinute }, { it.endMinute ?: -1 }, { it.title }))
            .distinctBy { listOf(it.startMinute, it.endMinute, it.title, it.repeatDays) }
        val tasks = unique.mapIndexed { index, task ->
            task.copy(
                id = "custom_${index.toString().padStart(2, '0')}_${
                    abs(task.title.hashCode()).toString(36)
                }"
            )
        }
        val title = explicitTitle?.trim()?.takeIf { it.isNotBlank() }
            ?: if (tasks.isEmpty()) "我的学习计划" else "我的学习计划 · ${tasks.size} 项"
        return ParsedPlan(title, tasks, issues)
    }

    private fun normalize(input: String): String = buildString(input.length) {
        input.forEach { source ->
            val ch = when (source) {
                in '０'..'９' -> '0' + (source - '０')
                '：' -> ':'
                '～', '〜' -> '~'
                '\u00A0', '\u3000' -> ' '
                '\u200B', '\uFEFF' -> ' '
                else -> source
            }
            append(ch)
        }
    }

    private fun applyPeriod(minute: Int, period: Period?): Int = when (period) {
        Period.PM -> if (minute < 12 * 60) minute + 12 * 60 else minute
        Period.NOON -> if (minute < 11 * 60) minute + 12 * 60 else minute
        Period.AM, null -> minute
    }

    private fun periodFromText(text: String): Period? = when {
        text.contains("下午") || text.contains("晚上") || text.contains("傍晚") || text.contains("晚间") -> Period.PM
        text.contains("上午") || text.contains("早上") || text.contains("早晨") -> Period.AM
        text.contains("中午") || text.contains("午间") -> Period.NOON
        else -> null
    }

    private fun dayNumber(char: Char): Int? = when (char) {
        '一' -> 1
        '二' -> 2
        '三' -> 3
        '四' -> 4
        '五' -> 5
        '六' -> 6
        '日', '天' -> 7
        else -> null
    }

    private fun parseDays(text: String): Set<Int>? {
        val result = sortedSetOf<Int>()
        if (text.contains("每天") || text.contains("每日") || text.contains("天天")) {
            return DefaultSchedule.EVERY_DAY
        }
        if (text.contains("工作日")) result.addAll(1..5)
        if (text.contains("周末")) {
            result.add(6)
            result.add(7)
        }

        var leftover = dayRangeRegex.replace(text) { match ->
            val first = dayNumber(match.groupValues[1].first())
            val last = dayNumber(match.groupValues[2].first())
            if (first != null && last != null) {
                if (first <= last) {
                    result.addAll(first..last)
                } else {
                    result.addAll(first..7)
                    result.addAll(1..last)
                }
            }
            " "
        }
        // Also accept lists like 周一、三、五 after the first token.
        val listRegex = Regex("""(?:周|星期|礼拜)\s*([一二三四五六日天])((?:\s*[、,，/和及]\s*[一二三四五六日天])+)""")
        leftover = listRegex.replace(leftover) { match ->
            dayNumber(match.groupValues[1].first())?.let { result.add(it) }
            Regex("""[一二三四五六日天]""").findAll(match.groupValues[2]).forEach { found ->
                dayNumber(found.value.first())?.let { result.add(it) }
            }
            " "
        }
        dayCharRegex.findAll(leftover).forEach { match ->
            dayNumber(match.groupValues[1].first())?.let { result.add(it) }
        }
        return result.ifEmpty { null }
    }

    private fun stripDayAndPeriod(text: String): String =
        text.replace(dayPhraseRegex, " ")
            .replace(periodRegex, " ")
            .replace(Regex("""(?:重复|单独|安排|课程表|课程|作息|时间表|学习计划|计划|学习)"""), " ")
            .trim(' ', '\t', ',', '，', '、', ':', '：', '-', '—', ';', '；', '|', '｜',
                '(', '（', ')', '）', '[', ']', '【', '】')

    private fun isPureDayHeading(line: String): Boolean =
        stripDayAndPeriod(line)
            .replace(Regex("""全天|上下午|照常|每日|每天|一起|打卡"""), "")
            .isBlank()

    private fun splitTitleAndStandard(raw: String): Pair<String, String?> {
        var title = raw.trim()
        var standard: String? = null

        val bar = Regex("""\s*[|｜]\s*""").find(title)
        if (bar != null) {
            standard = title.substring(bar.range.last + 1).trim()
            title = title.substring(0, bar.range.first).trim()
        }

        val standardMatch = Regex("""\s*(?:完成标准|标准)\s*[:：]\s*""").find(title)
        if (standardMatch != null) {
            val before = title.substring(0, standardMatch.range.first)
            val after = title.substring(standardMatch.range.last + 1)
            title = before
            if (after.isNotBlank()) standard = after
        }

        return cleanTitleCandidate(title) to cleanStandard(standard)
    }

    private fun cleanTitleCandidate(raw: String): String =
        raw.trim()
            .trim(' ', '\t', '#', '*', '-', '—', '_', '“', '”', '"', '《', '》', '【', '】',
                '(', ')', '（', '）', ':', '：', ';', '；', ',', '，', '、', '|', '｜')
            .replace(Regex("""\s+"""), " ")
            .take(60)

    private fun cleanStandard(raw: String?): String? {
        if (raw == null) return null
        var value = raw.trim().replace(standardPrefixRegex, "")
        value = value.trim(' ', '\t', '-', '—', '|', '｜', ';', '；', ',', '，', '、',
            '(', ')', '（', '）', '【', '】', '"', '“', '”')
        return value.takeIf { it.isNotBlank() }?.take(160)
    }

    private fun autoCompletionStandard(title: String, endMinute: Int?): String =
        if (endMinute != null) {
            "完成「${title}」，${clock(endMinute)} 结束。"
        } else {
            "到点提醒：${title}。"
        }

    private fun clock(minute: Int): String =
        String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
}
