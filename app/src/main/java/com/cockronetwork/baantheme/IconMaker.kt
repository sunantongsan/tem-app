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
        if (theme.shape == IconShape.HEXAGON) {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 10f; color = Color.argb(90, 33, 243, 255)
            }
            c.drawPath(path, glow)
        }
        c.drawPath(path, fill)

        // extra decoration per theme
        when (theme.shape) {
            IconShape.SEA_CIRCLE -> {
                val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 6f; color = Color.argb(110, 255, 255, 255); strokeCap = Paint.Cap.ROUND
                }
                c.save(); c.clipPath(path)
                val w = Path(); w.moveTo(0f, s * 0.86f)
                var x = 0f
                while (x < s) { w.rQuadTo(s / 12, -s / 20, s / 6, 0f); w.rQuadTo(s / 12, s / 20, s / 6, 0f); x += s / 3 }
                c.drawPath(w, wave); c.restore()
            }
            IconShape.DUCK_CIRCLE -> {
                // little hair tuft on top
                val tuft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 7f; color = Color.parseColor("#3B2A12"); strokeCap = Paint.Cap.ROUND
                }
                val t = Path(); t.moveTo(s * 0.48f, s * 0.07f); t.quadTo(s * 0.44f, -s * 0.02f, s * 0.53f, s * 0.02f)
                c.drawPath(t, tuft)
            }
            else -> {}
        }

        theme.frameStroke?.let {
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6f; color = it }
            c.drawPath(path, stroke)
            if (theme.shape == IconShape.OLD_FRAME) {
                stroke.strokeWidth = 2f
                c.drawRoundRect(RectF(s * 0.12f, s * 0.12f, s * 0.88f, s * 0.88f), s * 0.12f, s * 0.12f, stroke)
            }
        }

        // the app's own icon in the middle
        val inset = (s * 0.2f).toInt()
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
            IconShape.OLD_FRAME -> p.addRoundRect(RectF(m, m, s - m, s - m), s * 0.16f, s * 0.16f, Path.Direction.CW)
            IconShape.HEXAGON -> {
                val r = s / 2 - m * 1.6f
                for (i in 0..5) {
                    val a = Math.toRadians(60.0 * i - 90)
                    val x = s / 2 + r * cos(a).toFloat(); val y = s / 2 + r * sin(a).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
            IconShape.DUCK_CIRCLE, IconShape.SEA_CIRCLE -> p.addCircle(s / 2, s / 2, s / 2 - m * 1.6f, Path.Direction.CW)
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
            IconShape.SQUIRCLE -> {
                val r = s / 2 - m; val n = 4.0; val steps = 120
                for (i in 0..steps) {
                    val a = 2 * Math.PI * i / steps
                    val ca = cos(a); val sa = sin(a)
                    val x = s / 2 + r * (Math.signum(ca) * Math.pow(Math.abs(ca), 2 / n)).toFloat()
                    val y = s / 2 + r * (Math.signum(sa) * Math.pow(Math.abs(sa), 2 / n)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
        }
        return p
    }
}
