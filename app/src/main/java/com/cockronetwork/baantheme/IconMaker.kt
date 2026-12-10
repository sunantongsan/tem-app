package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.LruCache
import kotlin.math.roundToInt

/** Use the same artwork for previews, new shortcuts and existing pinned shortcuts. */
object IconMaker {
    const val SIZE = 192
    private val plates = LruCache<String, Bitmap>(8)
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds = Rect(0, 0, SIZE, SIZE)

    private val marks = mapOf(
        "com.google.android.dialer" to R.drawable.mark_phone,
        "com.android.dialer" to R.drawable.mark_phone,
        "com.samsung.android.dialer" to R.drawable.mark_phone,
        "com.google.android.GoogleCamera" to R.drawable.mark_camera,
        "com.android.camera" to R.drawable.mark_camera,
        "com.android.camera2" to R.drawable.mark_camera,
        "com.sec.android.app.camera" to R.drawable.mark_camera,
        "com.google.android.apps.messaging" to R.drawable.mark_message,
        "com.android.mms" to R.drawable.mark_message,
        "com.google.android.gm" to R.drawable.mark_mail,
        "com.google.android.apps.maps" to R.drawable.mark_map,
        "com.android.deskclock" to R.drawable.mark_clock,
        "com.google.android.deskclock" to R.drawable.mark_clock,
        "com.miui.gallery" to R.drawable.mark_gallery,
        "com.sec.android.gallery3d" to R.drawable.mark_gallery,
        "com.android.contacts" to R.drawable.mark_contacts,
        "com.google.android.contacts" to R.drawable.mark_contacts,
    )

    const val ADAPTIVE = 216

    /**
     * Home-screen version: an "adaptive" icon (108dp canvas, launcher cuts its own shape).
     * Launchers put a white box behind plain bitmap shortcuts — adaptive ones get none.
     */
    fun makeAdaptive(context: Context, theme: AppTheme, appIcon: Drawable, packageName: String = ""): Bitmap {
        val face = make(context, theme, appIcon, packageName)
        val out = Bitmap.createBitmap(ADAPTIVE, ADAPTIVE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(edgeColor(face))
        // the visible part of an adaptive icon is the middle 2/3; make the plate fill it
        val s = (ADAPTIVE * 0.74f).roundToInt()
        val o = (ADAPTIVE - s) / 2
        canvas.drawBitmap(face, null, Rect(o, o, o + s, o + s), platePaint)
        return out
    }

    /** colour around the plate's edge, used to fill the corners the launcher shape shows */
    private fun edgeColor(b: Bitmap): Int {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0L
        val w = b.width; val h = b.height
        for (i in 0 until 24) {
            for ((x, y) in listOf(w * (i + 1) / 26 to h / 8, w * (i + 1) / 26 to h * 7 / 8, w / 8 to h * (i + 1) / 26, w * 7 / 8 to h * (i + 1) / 26)) {
                val p = b.getPixel(x, y)
                if (android.graphics.Color.alpha(p) < 200) continue
                r += android.graphics.Color.red(p); g += android.graphics.Color.green(p); bl += android.graphics.Color.blue(p); n++
            }
        }
        if (n == 0L) return theme0
        return android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    private const val theme0 = 0xFF2B2340.toInt()

    fun make(context: Context, theme: AppTheme, appIcon: Drawable, packageName: String = ""): Bitmap {
        val key = theme.id + "|" + theme.iconPlate
        val plate = plates.get(key) ?: (theme.iconPlate.bitmap(context, SIZE * 2) ?: Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888))
            .also { plates.put(key, it) }
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(plate, null, bounds, platePaint)

        val mark = marks[packageName]?.let { context.getDrawable(it)?.mutate() }
        mark?.setTint(theme.iconInk)
        val icon = mark ?: appIcon.constantState?.newDrawable(context.resources)?.mutate() ?: appIcon
        val previous = icon.copyBounds()
        val longest = if (mark != null) 88 else 92
        val scale = longest.toFloat() / maxOf(icon.intrinsicWidth, icon.intrinsicHeight, 1)
        val width = if (icon.intrinsicWidth > 0) (icon.intrinsicWidth * scale).roundToInt() else longest
        val height = if (icon.intrinsicHeight > 0) (icon.intrinsicHeight * scale).roundToInt() else longest
        val left = (SIZE - width) / 2
        val top = (SIZE - height) / 2 + if (theme.id == "duck") 6 else 0
        icon.setBounds(left, top, left + width, top + height)
        icon.draw(canvas)
        icon.bounds = previous
        return result
    }
}
