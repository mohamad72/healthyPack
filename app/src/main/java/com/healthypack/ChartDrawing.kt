package com.healthypack

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.roundToInt

private fun mix(color: Int, other: Int, amount: Float): Int {
    fun channel(a: Int, b: Int) = (a + (b - a) * amount).roundToInt()
    return Color.rgb(channel(Color.red(color), Color.red(other)),
        channel(Color.green(color), Color.green(other)), channel(Color.blue(color), Color.blue(other)))
}

private fun shadow(color: Int, alpha: Int): Int {
    val shade = mix(color, Color.BLACK, .3f)
    return Color.argb(alpha, Color.red(shade), Color.green(shade), Color.blue(shade))
}

/** Heights animate in screen coordinates so the corner radius and shadow stay consistent. */
internal class ChartBar(tone: Int, density: Float, muted: Boolean = false) {
    private val base = if (muted) mix(tone, Color.WHITE, .6f) else tone
    private val corner = 7f * density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        setShadowLayer(3.5f * density, 0f, 2f * density, shadow(tone, if (muted) 36 else 76))
    }
    private var lastWidth = 0f

    fun draw(canvas: Canvas, center: Float, width: Float, top: Float, bottom: Float) {
        if (bottom <= top || width <= 0f) return
        if (width != lastWidth) {
            fill.shader = LinearGradient(0f, 0f, width, 0f,
                intArrayOf(mix(base, Color.WHITE, .17f), base, mix(base, Color.BLACK, .09f)),
                null, Shader.TileMode.CLAMP)
            lastWidth = width
        }
        val radius = minOf(corner, width * .39f, (bottom - top) * .4f)
        canvas.save()
        canvas.translate(center - width / 2f, 0f)
        canvas.drawRoundRect(0f, top, width, bottom, radius, radius, fill)
        canvas.restore()
    }
}

/** Draw the whole trace before the markers so joins never cast a shadow over a point. */
internal class ChartLine(tone: Int, density: Float) {
    val path = Path()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tone
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        setShadowLayer(3f * density, 0f, 2f * density, shadow(tone, 88))
    }
    private val point = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = Color.WHITE
        setShadowLayer(1.8f * density, 0f, density, shadow(tone, 68))
    }

    fun draw(canvas: Canvas) {
        canvas.drawPath(path, stroke)
    }

    fun marker(canvas: Canvas, x: Float, y: Float, radius: Float) {
        if (radius <= 0f) return
        canvas.drawCircle(x, y, radius * TrendLayout.RIM_SCALE, rim)
        canvas.drawCircle(x, y, radius, point)
    }
}
