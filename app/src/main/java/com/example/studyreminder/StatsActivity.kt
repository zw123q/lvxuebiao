package com.example.studyreminder

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.time.LocalDate

class StatsActivity : BaseActivity() {

    private lateinit var repository: TaskRepository
    private lateinit var weekBars: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        setContentView(R.layout.activity_stats)
        highlightPhrase(
            findViewById(R.id.statsHeadline),
            getString(R.string.stats_headline),
            "看见。"
        )
        weekBars = findViewById(R.id.weekBars)
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) render()
    }

    private fun render() {
        val tasks = repository.getTasks()
        val today = LocalDate.now()
        val report = StatsCalculator.report(tasks, ProgressStore.all(this), today)
        findViewById<TextView>(R.id.streakNumber).text = report.streak.toString()
        findViewById<TextView>(R.id.bestStreakText).text =
            getString(R.string.stats_best_streak, report.bestStreak)
        findViewById<TextView>(R.id.todayRate).text = "${report.today.rate}%"
        findViewById<TextView>(R.id.weekRate).text = "${report.weekRate}%"
        findViewById<TextView>(R.id.todayCountText).text =
            getString(R.string.stats_count, report.today.completed, report.today.scheduled)
        findViewById<TextView>(R.id.weekCountText).text =
            getString(R.string.stats_count, report.weekCompleted, report.weekScheduled)

        weekBars.removeAllViews()
        report.thisWeek.forEach { day ->
            val isFuture = day.date.isAfter(today)
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            val percent = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 8.5f
                includeFontPadding = false
                setTextColor(ContextCompat.getColor(this@StatsActivity, R.color.muted))
                text = when {
                    isFuture -> "—"
                    day.scheduled == 0 -> "·"
                    else -> "${day.rate}%"
                }
            }
            column.addView(percent)

            val bar = View(this)
            val height = when {
                isFuture || day.scheduled == 0 -> dp(3)
                else -> dp((6 + day.rate * 0.88).toInt())
            }
            bar.setBackgroundResource(
                if (isFuture || day.scheduled == 0) R.drawable.bg_stat_bar_empty else R.drawable.bg_stat_bar
            )
            column.addView(
                bar,
                LinearLayout.LayoutParams(dp(18), height).apply {
                    bottomMargin = dp(5)
                    topMargin = dp(4)
                }
            )

            val label = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 9.5f
                includeFontPadding = false
                setTextColor(
                    ContextCompat.getColor(
                        this@StatsActivity,
                        if (day.date == today) R.color.iris_deep else R.color.muted_2
                    )
                )
                text = if (day.date == today) "今" else weekdayOne(day.date.dayOfWeek.value)
                if (day.date == today) {
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
            }
            column.addView(label)
            weekBars.addView(column)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
