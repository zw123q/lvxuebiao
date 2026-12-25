package com.example.studyreminder

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Four-step first-run tutorial. It is also reachable from 设置 → 新手教程.
 * Finishing (or skipping) marks it as seen; MainActivity then resumes its
 * normal permission requests.
 */
class TutorialActivity : BaseActivity() {

    private data class Step(
        val labelRes: Int,
        val titleRes: Int,
        val bodyRes: Int,
        val bulletsArrayRes: Int,
        val iconRes: Int
    )

    private val steps = listOf(
        Step(
            R.string.tutorial_step_1_label,
            R.string.tutorial_step1_title,
            R.string.tutorial_step1_body,
            R.array.tutorial_step1_bullets,
            R.drawable.ic_bell
        ),
        Step(
            R.string.tutorial_step_2_label,
            R.string.tutorial_step2_title,
            R.string.tutorial_step2_body,
            R.array.tutorial_step2_bullets,
            R.drawable.ic_clipboard
        ),
        Step(
            R.string.tutorial_step_3_label,
            R.string.tutorial_step3_title,
            R.string.tutorial_step3_body,
            R.array.tutorial_step3_bullets,
            R.drawable.ic_banner
        ),
        Step(
            R.string.tutorial_step_4_label,
            R.string.tutorial_step4_title,
            R.string.tutorial_step4_body,
            R.array.tutorial_step4_bullets,
            R.drawable.ic_power
        )
    )

    private var stepIndex = 0
    private lateinit var scrollView: android.view.View
    private lateinit var heroIcon: ImageView
    private lateinit var stepLabel: TextView
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var bullets: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var prev: TextView
    private lateinit var next: View
    private lateinit var nextLabel: TextView
    private lateinit var skip: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        setContentView(R.layout.activity_tutorial)
        stepIndex = savedInstanceState?.getInt(KEY_STEP, 0)?.coerceIn(0, steps.lastIndex) ?: 0
        bindViews()
        setupActions()
        render()
    }

    private fun bindViews() {
        scrollView = findViewById(R.id.tutorialScroll)
        heroIcon = findViewById(R.id.tutorialHeroIcon)
        stepLabel = findViewById(R.id.tutorialStepLabel)
        title = findViewById(R.id.tutorialTitle)
        body = findViewById(R.id.tutorialBody)
        bullets = findViewById(R.id.tutorialBullets)
        dots = findViewById(R.id.tutorialDots)
        prev = findViewById(R.id.tutorialPrev)
        next = findViewById(R.id.tutorialNext)
        nextLabel = findViewById(R.id.tutorialNextLabel)
        skip = findViewById(R.id.skipButton)
    }

    private fun setupActions() {
        skip.setOnClickListener { finishTutorial() }
        prev.setOnClickListener {
            if (stepIndex > 0) {
                stepIndex -= 1
                render()
            }
        }
        next.setOnClickListener {
            if (stepIndex < steps.lastIndex) {
                stepIndex += 1
                render()
            } else {
                finishTutorial()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finishTutorial()
            }
        })
    }

    private fun render() {
        val step = steps[stepIndex]
        scrollView.scrollTo(0, 0)
        heroIcon.setImageResource(step.iconRes)
        stepLabel.setText(step.labelRes)
        title.setText(step.titleRes)
        body.setText(step.bodyRes)

        bullets.removeAllViews()
        resources.getStringArray(step.bulletsArrayRes).forEach { text ->
            val item = layoutInflater.inflate(
                R.layout.item_tutorial_bullet, bullets, false
            )
            item.findViewById<TextView>(R.id.tutorialBulletText).text = text
            bullets.addView(item)
        }

        dots.removeAllViews()
        for (index in steps.indices) {
            val active = index == stepIndex
            val dot = View(this)
            dot.setBackgroundResource(
                if (active) R.drawable.bg_step_dot_active else R.drawable.bg_dot_muted
            )
            val params = LinearLayout.LayoutParams(
                dp(if (active) 22 else 7),
                dp(7)
            )
            params.setMargins(dp(3), 0, dp(3), 0)
            dots.addView(dot, params)
        }

        prev.visibility = if (stepIndex == 0) View.INVISIBLE else View.VISIBLE
        skip.visibility = if (stepIndex == steps.lastIndex) View.INVISIBLE else View.VISIBLE
        nextLabel.setText(
            if (stepIndex == steps.lastIndex) R.string.tutorial_done else R.string.tutorial_next
        )
        title.announceForAccessibility(getString(step.titleRes))
    }

    private fun finishTutorial() {
        AppPrefs.setTutorialSeen(this)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_STEP, stepIndex)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val KEY_STEP = "tutorial_step"
    }
}
