package com.rftv.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Lightweight vector weather glyph; avoids emoji-font differences across Android TV OEMs. */
internal class RftvWeatherIconView(
    context: Context,
    private var weatherCode: Int,
    private val tint: Int
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        contentDescription = RftvWeatherRepository.weatherDescription(weatherCode)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setWeatherCode(code: Int) {
        weatherCode = code
        contentDescription = RftvWeatherRepository.weatherDescription(code)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        if (side <= 0f) return
        val save = canvas.save()
        val scale = side / 64f
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(scale, scale)

        val isClear = weatherCode <= 1
        val isPartlyCloudy = weatherCode == 2
        val isFog = weatherCode == 45 || weatherCode == 48
        val isRain = weatherCode in 51..67 || weatherCode in 80..82
        val isSnow = weatherCode in 71..77 || weatherCode in 85..86
        val isStorm = weatherCode in 95..99
        val hasCloud = !isClear

        if (isClear || isPartlyCloudy) drawSun(canvas, if (hasCloud) 23f else 32f, if (hasCloud) 23f else 31f, if (hasCloud) 10f else 13f)
        if (hasCloud) drawCloud(canvas, if (isClear) 0.88f else 1f)
        when {
            isRain -> {
                canvas.drawLine(23f, 51f, 19f, 59f, paint)
                canvas.drawLine(39f, 51f, 35f, 59f, paint)
                if (weatherCode in 80..82) canvas.drawLine(52f, 49f, 48f, 57f, paint)
            }
            isSnow -> {
                drawSnowflake(canvas, 22f, 55f)
                drawSnowflake(canvas, 43f, 56f)
            }
            isStorm -> {
                val bolt = Path().apply {
                    moveTo(38f, 46f)
                    lineTo(29f, 57f)
                    lineTo(37f, 57f)
                    lineTo(32f, 64f)
                }
                canvas.drawPath(bolt, paint)
            }
            isFog -> {
                canvas.drawLine(9f, 53f, 55f, 53f, paint)
                canvas.drawLine(15f, 60f, 49f, 60f, paint)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        canvas.drawCircle(cx, cy, radius, paint)
        for (index in 0 until 8) {
            val angle = Math.PI * index / 4.0
            val inner = radius + 5f
            val outer = radius + 10f
            val x1 = cx + kotlin.math.cos(angle).toFloat() * inner
            val y1 = cy + kotlin.math.sin(angle).toFloat() * inner
            val x2 = cx + kotlin.math.cos(angle).toFloat() * outer
            val y2 = cy + kotlin.math.sin(angle).toFloat() * outer
            canvas.drawLine(x1, y1, x2, y2, paint)
        }
    }

    private fun drawCloud(canvas: Canvas, scale: Float) {
        val path = Path().apply {
            moveTo(11f, 48f)
            cubicTo(5f, 48f, 4f, 40f, 9f, 36f)
            cubicTo(10f, 29f, 17f, 25f, 24f, 28f)
            cubicTo(29f, 17f, 46f, 18f, 49f, 32f)
            cubicTo(60f, 32f, 62f, 45f, 53f, 48f)
            close()
        }
        val cloudPaint = Paint(paint).apply { strokeWidth = 3.2f * scale }
        canvas.drawPath(path, cloudPaint)
    }

    private fun drawSnowflake(canvas: Canvas, cx: Float, cy: Float) {
        canvas.drawLine(cx - 4f, cy, cx + 4f, cy, paint)
        canvas.drawLine(cx, cy - 4f, cx, cy + 4f, paint)
        canvas.drawLine(cx - 3f, cy - 3f, cx + 3f, cy + 3f, paint)
        canvas.drawLine(cx - 3f, cy + 3f, cx + 3f, cy - 3f, paint)
    }
}
