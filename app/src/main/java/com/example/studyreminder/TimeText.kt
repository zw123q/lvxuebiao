package com.example.studyreminder

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

private val WEEKDAY_SHORT = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val WEEKDAY_ONE = arrayOf("一", "二", "三", "四", "五", "六", "日")

fun formatClock(minute: Int): String {
    val normalized = ((minute % 1440) + 1440) % 1440
    return String.format(Locale.US, "%02d:%02d", normalized / 60, normalized % 60)
}

fun weekdayShort(dayOfWeek: Int): String = WEEKDAY_SHORT[dayOfWeek.coerceIn(1, 7) - 1]

fun weekdayOne(dayOfWeek: Int): String = WEEKDAY_ONE[dayOfWeek.coerceIn(1, 7) - 1]

fun periodLabel(startMinute: Int): String = when {
    startMinute < 12 * 60 -> "上午"
    startMinute < 19 * 60 -> "下午"
    else -> "晚上"
}

fun taskKindLabel(kind: TaskKind): String = when (kind) {
    TaskKind.STUDY -> "学习任务"
    TaskKind.PREP -> "学习提醒"
    TaskKind.REST -> "休息提醒"
    TaskKind.SLEEP -> "睡觉提醒"
}

fun repeatSummary(days: Set<Int>): String = when {
    days == DefaultSchedule.EVERY_DAY -> "每天"
    days == DefaultSchedule.WEEKDAYS -> "周一至周六"
    days == DefaultSchedule.SUNDAY -> "周日"
    days.isEmpty() -> "未选择"
    days.size == 1 -> weekdayShort(days.first())
    else -> days.sorted().joinToString("、") { weekdayOne(it) }
}

fun dayRelationLabel(target: ZonedDateTime, now: ZonedDateTime): String {
    val days = ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate())
    return when {
        days == 0L -> ""
        days == 1L -> "明天 "
        else -> weekdayShort(target.dayOfWeek.value) + " "
    }
}

/** Rounded-up minute countdown, matching the "还有 13 分钟" treatment. */
fun countdownText(now: ZonedDateTime, target: ZonedDateTime): String {
    val seconds = Duration.between(now, target).seconds.coerceAtLeast(0)
    val minutes = ((seconds + 59) / 60).coerceAtLeast(1)
    return when {
        minutes < 60 -> "还有 $minutes 分钟"
        minutes < 24 * 60 -> {
            val hours = minutes / 60
            val rest = minutes % 60
            if (rest == 0L) "还有 $hours 小时" else "还有 $hours 小时 $rest 分"
        }
        else -> "还有 ${minutes / (24 * 60)} 天"
    }
}

/**
 * Make the digits in a countdown line larger/brighter, the way the concept
 * design treats "还有 13 分钟".
 */
fun styleCountdown(textView: TextView, text: String) {
    val bright = ContextCompat.getColor(textView.context, R.color.white)
    val span = SpannableString(text)
    val regex = Regex("\\d+")
    regex.findAll(text).forEach { match ->
        span.setSpan(
            RelativeSizeSpan(1.32f),
            match.range.first,
            match.range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        span.setSpan(
            StyleSpan(Typeface.BOLD),
            match.range.first,
            match.range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        span.setSpan(
            ForegroundColorSpan(bright),
            match.range.first,
            match.range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    textView.text = span
}

/** Lime highlighter accent for the paper theme; transparent in the glass theme. */
fun highlightPhrase(textView: TextView, text: String, phrase: String) {
    val start = text.indexOf(phrase)
    if (start < 0) {
        textView.text = text
        return
    }
    val span = SpannableString(text)
    span.setSpan(
        BackgroundColorSpan(ContextCompat.getColor(textView.context, R.color.highlighter)),
        start,
        start + phrase.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    textView.text = span
}
