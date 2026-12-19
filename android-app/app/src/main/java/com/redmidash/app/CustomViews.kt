package com.redmidash.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator

class CircularGaugeView(context: Context) : View(context) {
    private var animatedValue = 0f
    private var targetValue = 0f
    private var accentColor = Color.CYAN
    private var thermalAlert = false
    private var labelText = "0%"

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 14f; color = Color.parseColor("#22FFFFFF")
    }
    private val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 14f; strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 36f; isFakeBoldText = true
    }

    fun update(percent: Float, label: String, color: Int, isHot: Boolean) {
        accentColor = color
        thermalAlert = isHot
        labelText = label
        ValueAnimator.ofFloat(animatedValue, percent.coerceIn(0f, 100f)).apply {
            duration = 450
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                this@CircularGaugeView.animatedValue = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        targetValue = percent
    }

    override fun onDraw(canvas: Canvas) {
        val pad = 20f
        val size = minOf(width, height) - pad * 2
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        val rect = RectF(left, top, left + size, top + size)

        fgPaint.color = if (thermalAlert) Color.parseColor("#FF3B30") else accentColor
        canvas.drawArc(rect, 135f, 270f, false, bgPaint)
        canvas.drawArc(rect, 135f, 270f * (animatedValue / 100f), false, fgPaint)
        canvas.drawText(labelText, width / 2f, height / 2f + 12f, textPaint)
    }
}

class LiveSparklineView(context: Context) : View(context) {
    private val history = ArrayDeque<Float>(40)
    private var lineColor = Color.CYAN
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f
    }

    fun push(value: Float, color: Int, isHot: Boolean) {
        lineColor = if (isHot) Color.parseColor("#FF3B30") else color
        if (history.size >= 40) history.removeFirst()
        history.addLast(value.coerceIn(0f, 100f))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (history.size < 2) return
        paint.color = lineColor
        path.reset()
        val dx = width.toFloat() / (history.size - 1)
        history.forEachIndexed { i, v ->
            val x = i * dx
            val y = height - (v / 100f) * (height - 16f) - 8f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }
}
