package com.example.studyreminder

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils

/**
 * Small neumorphic-style switch used across the app.
 *
 * It is deliberately a plain View instead of a MaterialSwitch so that the
 * periwinkle track and the soft white thumb match the supplied visual design.
 */
class SoftSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var checked = false
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var changeListener: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val onStart = ContextCompat.getColor(context, R.color.switch_on_start)
    private val onEnd = ContextCompat.getColor(context, R.color.switch_on_end)
    private val offStart = ContextCompat.getColor(context, R.color.switch_off_start)
    private val offEnd = ContextCompat.getColor(context, R.color.switch_off_end)
    private val thumbOffStart = ContextCompat.getColor(context, R.color.switch_thumb_off_start)
    private val thumbOffEnd = ContextCompat.getColor(context, R.color.switch_thumb_off_end)
    private val thumbOnStart = ContextCompat.getColor(context, R.color.switch_thumb_on_start)
    private val thumbOnEnd = ContextCompat.getColor(context, R.color.switch_thumb_on_end)
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val trackRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        // setShadowLayer needs a software layer on older Android releases.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun isChecked(): Boolean = checked

    /** Programmatic state update (does not invoke the user listener). */
    fun setChecked(value: Boolean) {
        if (checked == value && progress == if (value) 1f else 0f) return
        animator?.cancel()
        checked = value
        progress = if (value) 1f else 0f
        invalidate()
    }

    fun setOnCheckedChangeListener(listener: ((Boolean) -> Unit)?) {
        changeListener = listener
    }

    override fun performClick(): Boolean {
        checked = !checked
        animateTo(if (checked) 1f else 0f)
        changeListener?.invoke(checked)
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)
        super.performClick()
        return true
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cy = h / 2f
        val trackInset = dp(1.5f)
        val trackHeight = h - dp(4f)
        val top = cy - trackHeight / 2f
        val bottom = cy + trackHeight / 2f
        trackRect.set(trackInset, top, w - trackInset, bottom)
        val radius = trackHeight / 2f

        // Off track
        drawPaint.shader = LinearGradient(
            0f, top, 0f, bottom,
            offStart,
            offEnd,
            Shader.TileMode.CLAMP
        )
        drawPaint.alpha = 255
        canvas.drawRoundRect(trackRect, radius, radius, drawPaint)

        // On track, faded in with the animation progress.
        drawPaint.shader = LinearGradient(
            0f, top, 0f, bottom,
            onStart,
            onEnd,
            Shader.TileMode.CLAMP
        )
        drawPaint.alpha = (255 * progress).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(trackRect, radius, radius, drawPaint)

        // Soft inset edge on the off state (an on-state edge is drawn at the end).
        drawPaint.shader = null
        drawPaint.style = Paint.Style.STROKE
        drawPaint.strokeWidth = dp(0.8f)
        drawPaint.color = Color.argb((70 * (1f - progress)).toInt(), 255, 255, 255)
        canvas.drawRoundRect(trackRect, radius, radius, drawPaint)
        drawPaint.style = Paint.Style.FILL

        // Thumb
        val thumbRadius = (trackHeight / 2f) - dp(1.4f)
        val leftCenter = trackInset + radius
        val rightCenter = w - trackInset - radius
        val thumbCenterX = leftCenter + (rightCenter - leftCenter) * progress
        val shadowAlpha = (90 * progress + 50 * (1f - progress)).toInt()
        val shadowBase = ColorUtils.blendARGB(offEnd, onEnd, progress)
        val shadowColor = Color.argb(
            shadowAlpha,
            (Color.red(shadowBase) * 0.55f).toInt().coerceIn(0, 255),
            (Color.green(shadowBase) * 0.55f).toInt().coerceIn(0, 255),
            (Color.blue(shadowBase) * 0.55f).toInt().coerceIn(0, 255)
        )
        val thumbStart = ColorUtils.blendARGB(thumbOffStart, thumbOnStart, progress)
        val thumbEnd = ColorUtils.blendARGB(thumbOffEnd, thumbOnEnd, progress)
        thumbPaint.color = thumbStart
        thumbPaint.setShadowLayer(dp(3f), dp(1.1f), dp(2f), shadowColor)
        canvas.drawCircle(thumbCenterX, cy, thumbRadius, thumbPaint)
        thumbPaint.clearShadowLayer()
        // Tiny top-left highlight makes the thumb look slightly raised.
        drawPaint.shader = LinearGradient(
            thumbCenterX - thumbRadius, cy - thumbRadius,
            thumbCenterX + thumbRadius, cy + thumbRadius,
            thumbStart, thumbEnd, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(thumbCenterX, cy, thumbRadius, drawPaint)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = checked
        info.isClickable = true
    }

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.className = "android.widget.Switch"
        event.isChecked = checked
    }

    private fun dp(value: Float): Float = value * density
}
