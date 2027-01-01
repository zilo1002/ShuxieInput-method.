package com.zilo1002.shuxie.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View

/** 手写板：收集一笔一笔的轨迹（像素坐标），每落完一笔回调 [onStrokeEnd] 触发识别。 */
class HandwritingPad(context: Context) : View(context) {
    var strokeColor: Int = 0xFF2B2620.toInt()
    var hintColor: Int = 0xFF999999.toInt()
    var hintText: String = "在这里写字"
    var onStrokeEnd: (() -> Unit)? = null

    private val strokes = ArrayList<ArrayList<PointF>>()
    private var current: ArrayList<PointF>? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val drawPath = Path()
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun getStrokes(): List<List<PointF>> = strokes.map { ArrayList(it) }

    fun clearStrokes() {
        strokes.clear()
        current = null
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val s = ArrayList<PointF>()
                s.add(PointF(event.x, event.y))
                strokes.add(s)
                current = s
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val s = current
                if (s != null) {
                    val last = s[s.size - 1]
                    val dx = event.x - last.x
                    val dy = event.y - last.y
                    if (dx * dx + dy * dy >= 9f) {
                        s.add(PointF(event.x, event.y))
                        invalidate()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current = null
                onStrokeEnd?.invoke()
                return true
            }
            else -> return super.onTouchEvent(event)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        paint.strokeWidth = 2.6f * density
        paint.color = strokeColor
        for (s in strokes) {
            if (s.isEmpty()) continue
            drawPath.reset()
            drawPath.moveTo(s[0].x, s[0].y)
            if (s.size == 1) {
                drawPath.lineTo(s[0].x + 0.1f, s[0].y)
            } else {
                for (i in 1 until s.size) drawPath.lineTo(s[i].x, s[i].y)
            }
            canvas.drawPath(drawPath, paint)
        }
        if (strokes.isEmpty()) {
            hintPaint.color = hintColor
            val fontScale = resources.configuration.fontScale.takeIf { it.isFinite() && it > 0f } ?: 1f
            hintPaint.textSize = 16f * density * fontScale
            canvas.drawText(hintText, width / 2f, height / 2f + density * 6f, hintPaint)
        }
    }
}
