package com.aicaros.app.ui.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.min
import kotlin.math.sin

class VoicePulseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class OrbState { IDLE, LISTENING, THINKING }

    private var state: OrbState = OrbState.IDLE
    private var accentColor: Int = Color.parseColor("#00D4FF")
    private var phase: Float = 0f

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arcRect = RectF()

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setState(newState: OrbState) {
        if (state == newState) return
        state = newState
        animator.duration = when (newState) {
            OrbState.IDLE -> 2600L
            OrbState.LISTENING -> 950L
            OrbState.THINKING -> 1100L
        }
        invalidate()
    }

    fun setAccentColor(color: Int) {
        if (accentColor != color) {
            accentColor = color
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f * 0.92f
        val baseR = maxR * 0.48f

        when (state) {
            OrbState.IDLE -> {
                val breath = (sin(phase * Math.PI * 2.0) * 0.5 + 0.5).toFloat()
                ringPaint.color = withAlpha(accentColor, (60 + breath * 70).toInt())
                ringPaint.strokeWidth = 3f
                canvas.drawCircle(cx, cy, baseR + breath * (maxR * 0.22f), ringPaint)

                corePaint.color = withAlpha(accentColor, 48)
                canvas.drawCircle(cx, cy, baseR, corePaint)
            }

            OrbState.LISTENING -> {
                for (i in 0..2) {
                    val p = (phase + i / 3f) % 1f
                    val r = baseR + p * (maxR - baseR)
                    val alpha = ((1f - p) * 190).toInt()
                    ringPaint.color = withAlpha(accentColor, alpha)
                    ringPaint.strokeWidth = 5f * (1f - p * 0.5f)
                    canvas.drawCircle(cx, cy, r, ringPaint)
                }
                corePaint.color = withAlpha(accentColor, 110)
                canvas.drawCircle(cx, cy, baseR * 1.05f, corePaint)
            }

            OrbState.THINKING -> {
                val sweep = 110f
                val startAngle = phase * 360f
                val r = baseR * 1.32f
                arcRect.set(cx - r, cy - r, cx + r, cy + r)
                ringPaint.color = withAlpha(accentColor, 220)
                ringPaint.strokeWidth = 6f
                ringPaint.strokeCap = Paint.Cap.ROUND
                canvas.drawArc(arcRect, startAngle, sweep, false, ringPaint)

                ringPaint.color = withAlpha(accentColor, 65)
                ringPaint.strokeWidth = 3f
                canvas.drawCircle(cx, cy, baseR * 1.32f, ringPaint)

                corePaint.color = withAlpha(accentColor, 72)
                canvas.drawCircle(cx, cy, baseR * 0.92f, corePaint)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
