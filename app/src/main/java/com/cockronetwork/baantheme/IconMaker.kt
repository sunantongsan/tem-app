package com.cockronetwork.baantheme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin

/** Draws an app icon inside a frame that matches the theme. */
object IconMaker {
    const val SIZE = 192

    fun make(theme: AppTheme, appIcon: Drawable): Bitmap {
        val s = SIZE.toFloat()
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val path = shapePath(theme.shape, s)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, s, theme.frameStart, theme.frameEnd, Shader.TileMode.CLAMP)
        }
        if (theme.shape == IconShape.ORBIT) {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 10f; color = Color.argb(90, 33, 243, 255)
            }
            c.drawPath(path, glow)
        }
        c.drawPath(path, fill)

        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = theme.frameStroke ?: Color.BLACK
        }
        c.drawPath(path, ink)
        when (theme.shape) {
            IconShape.TICKET -> {
                ink.strokeWidth = 2f
                for (i in 0..6) {
                    val x = 29f + i * 21f
                    c.drawLine(x, 38f, x + 9f, 38f, ink)
                }
            }
            IconShape.BUOY -> {
                ink.color = Color.rgb(212, 75, 41)
                ink.strokeWidth = 14f
                val rim = RectF(20f, 20f, s - 20f, s - 20f)
                for (i in 0..3) c.drawArc(rim, i * 90f + 25f, 39f, false, ink)
            }
            else -> Unit
        }

        // the app's own icon in the middle
        val inset = (s * 0.25f).toInt()
        val d = appIcon.constantState?.newDrawable()?.mutate() ?: appIcon
        d.setBounds(inset, inset, SIZE - inset, SIZE - inset)
        if (theme.sepiaIcons) {
            val m = ColorMatrix().apply { setSaturation(0f) }
            m.postConcat(ColorMatrix(floatArrayOf(
                1.0f, 0f, 0f, 0f, 40f,
                0f, 0.88f, 0f, 0f, 20f,
                0f, 0f, 0.65f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )))
            d.colorFilter = ColorMatrixColorFilter(m)
        }
        d.draw(c)
        return bmp
    }

    private fun shapePath(shape: IconShape, s: Float): Path {
        val p = Path()
        val m = s * 0.04f
        when (shape) {
            IconShape.TICKET -> {
                p.moveTo(m, 23f); p.lineTo(s - m, 23f); p.lineTo(s - m, 78f)
                p.quadTo(s - 38f, s / 2, s - m, 114f); p.lineTo(s - m, s - 23f)
                p.lineTo(m, s - 23f); p.lineTo(m, 114f); p.quadTo(38f, s / 2, m, 78f)
                p.close()
            }
            IconShape.ORBIT -> {
                val r = s / 2 - m * 1.6f
                for (i in 0..5) {
                    val a = Math.toRadians(60.0 * i - 90)
                    val x = s / 2 + r * cos(a).toFloat(); val y = s / 2 + r * sin(a).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
            IconShape.BUOY -> p.addCircle(s / 2, s / 2, s / 2 - m * 1.6f, Path.Direction.CW)
            IconShape.FLOWER -> {
                val petals = 8; val rOut = s / 2 - m; val rIn = rOut * 0.86f
                val steps = 160
                for (i in 0..steps) {
                    val a = 2 * Math.PI * i / steps
                    val r = rIn + (rOut - rIn) * (0.5 + 0.5 * cos(petals * a)).toFloat()
                    val x = s / 2 + r * cos(a).toFloat(); val y = s / 2 + r * sin(a).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
            IconShape.TRAIL_SIGN -> {
                p.moveTo(m, 27f); p.lineTo(144f, 27f); p.lineTo(s - m, s / 2)
                p.lineTo(144f, s - 27f); p.lineTo(m, s - 27f); p.close()
            }
            IconShape.SPEECH -> {
                p.moveTo(27f, 16f); p.lineTo(s - 24f, 16f); p.quadTo(s - m, 16f, s - m, 36f)
                p.lineTo(s - m, 136f); p.quadTo(s - m, 153f, 162f, 153f)
                p.lineTo(76f, 153f); p.lineTo(37f, 181f); p.lineTo(43f, 153f)
                p.quadTo(m, 154f, m, 132f); p.lineTo(m, 39f); p.quadTo(m, 16f, 27f, 16f)
                p.close()
            }
        }
        return p
    }
}
