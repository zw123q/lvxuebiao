package com.example.studyreminder

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/** The compact completion ring in the home header. */
class ProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var completed = 0
    private var total = 0
    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity
    private val arcBounds = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.ring_track)
        strokeWidth = dp(4.2f)
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.iris)
        strokeWidth = dp(4.2f)
        strokeCap = Paint.Cap.ROUND
    }
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ink)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textSize = sp(11.5f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.muted)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = sp(7f)
    }

    fun setProgress(done: Int, all: Int) {
        completed = done.coerceAtLeast(0)
        total = all.coerceAtLeast(0)
        contentDescription = "已完成 $completed / $total 项"
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(52f).toInt()
        setMeasuredDimension(
            resolveSize(size, widthMeasureSpec),
            resolveSize(size, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val stroke = dp(4.2f)
        val radius = (size - stroke) / 2f - dp(1.4f)
        arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius)

        trackPaint.strokeWidth = stroke
        progressPaint.strokeWidth = stroke
        canvas.drawArc(arcBounds, -90f, 360f, false, trackPaint)

        val fraction = if (total > 0) completed.toFloat() / total.toFloat() else 0f
        if (fraction > 0f) {
            canvas.drawArc(arcBounds, -90f, 360f * fraction.coerceIn(0f, 1f), false, progressPaint)
        }

        val countBaseline = cy + sp(0.5f)
        val labelBaseline = countBaseline + sp(10.5f)
        canvas.drawText("$completed/$total", cx, countBaseline, countPaint)
        canvas.drawText("完成", cx, labelBaseline, labelPaint)
    }

    private fun dp(value: Float): Float = value * density
    private fun sp(value: Float): Float = value * scaledDensity
}
