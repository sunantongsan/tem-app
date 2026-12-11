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
    private val plates = LruCache<String, Bitmap>(3)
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

    fun make(context: Context, theme: AppTheme, appIcon: Drawable, packageName: String = "",
             style: String = Prefs.iconStyle(context)): Bitmap {
        // a hand-drawn icon from a content patch wins
        theme.icons[packageName]?.bitmap(context, SIZE * 2)?.let { art ->
            val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(art, null, bounds, platePaint)
            return out
        }
        val key = theme.id + "|" + theme.iconPlate
        val plate = plates.get(key) ?: (theme.iconPlate.bitmap(context, SIZE) ?: Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888))
            .also { plates.put(key, it) }
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(plate, null, bounds, platePaint)

        val mark = marks[packageName]?.takeIf { style == "tint" }?.let { context.getDrawable(it)?.mutate() }
        mark?.setTint(theme.iconInk)
        if (mark != null || style == "tint") {
            // the app's own symbol, painted in the theme's style (every icon matches the theme)
            val g = if (mark != null) GlyphArt.maskOf(mark) else Glyph.of(context, appIcon, packageName)
            if (g != null) {
                val longest = if (mark != null) 92f else 96f
                val s = longest / maxOf(g.width, g.height)
                val w = g.width * s; val h = g.height * s
                val l = (SIZE - w) / 2f
                val t = (SIZE - h) / 2f + if (theme.id == "duck") 8 else 0
                GlyphArt.draw(canvas, g, android.graphics.RectF(l, t, l + w, t + h), theme)
                return result
            }
        }
        val icon = mark ?: appIcon.constantState?.newDrawable(context.resources)?.mutate() ?: appIcon
        val previous = icon.copyBounds()
        val longest = if (mark != null) 88 else 112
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

/**
 * The app's symbol as a shape (alpha mask) so it can be painted in a theme colour —
 * like the big theme apps do. Uses the phone's own "themed icon" layer when the app has one
 * (Android 13+), otherwise the icon's front layer, otherwise the part that stands out from
 * the icon's background colour.
 */
object Glyph {
    private const val S = 192
    private val cache = LruCache<String, Bitmap>(16)

    fun of(c: Context, icon: Drawable, key: String): Bitmap? {
        if (key.isNotEmpty()) cache.get(key)?.let { return it }
        val g = try { make(icon) } catch (_: Throwable) { null } ?: return null
        if (key.isNotEmpty()) cache.put(key, g)
        return g
    }

    private fun render(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val old = d.copyBounds()
        d.setBounds(0, 0, size, size)
        d.draw(Canvas(b))
        d.bounds = old
        return b
    }

    /** an adaptive-icon layer is 108dp, of which the middle 72dp is visible */
    private fun layer(d: Drawable): Bitmap {
        val big = render(d, S * 3 / 2)
        return Bitmap.createBitmap(big, S / 4, S / 4, S, S)
    }

    private fun coverage(b: Bitmap): Float {
        var n = 0; var all = 0
        for (y in 0 until b.height step 4) for (x in 0 until b.width step 4) {
            all++; if (android.graphics.Color.alpha(b.getPixel(x, y)) > 128) n++
        }
        return n.toFloat() / maxOf(all, 1)
    }

    private fun make(icon: Drawable): Bitmap? {
        val d = icon.constantState?.newDrawable()?.mutate() ?: icon
        var mask: Bitmap? = null
        if (d is android.graphics.drawable.AdaptiveIconDrawable) {
            if (android.os.Build.VERSION.SDK_INT >= 33) d.monochrome?.let { mask = layer(it) }
            if (mask == null) d.foreground?.let { fg -> layer(fg).takeIf { coverage(it) in 0.02f..0.55f }?.let { mask = it } }
        }
        val m = mask ?: byContrast(render(d, S)) ?: return null
        return trim(m)
    }

    /** keep what differs from the icon's background colour */
    private fun byContrast(full: Bitmap): Bitmap? {
        val w = full.width; val h = full.height
        val px = IntArray(w * h); full.getPixels(px, 0, w, 0, 0, w, h)
        // background = most common colour on a ring just inside the edge (icons are often round)
        val counts = HashMap<Int, Int>()
        val r = w * 0.40; val cx = w / 2.0; val cy = h / 2.0
        for (i in 0 until 72) {
            val a = Math.PI * 2 * i / 72
            val x = (cx + Math.cos(a) * r).toInt().coerceIn(0, w - 1)
            val y = (cy + Math.sin(a) * r).toInt().coerceIn(0, h - 1)
            val p = px[y * w + x]
            if (android.graphics.Color.alpha(p) < 200) continue
            val q = (p and 0xF0F0F0)
            counts[q] = (counts[q] ?: 0) + 1
        }
        val bgKey = counts.maxByOrNull { it.value }?.key
        if (bgKey == null) {
            // no solid background: the icon's own outline is the shape
            return full.copy(Bitmap.Config.ARGB_8888, true)
        }
        var br = 0; var bgc = 0; var bb = 0; var n = 0
        for (i in 0 until 72) {
            val a = Math.PI * 2 * i / 72
            val x = (cx + Math.cos(a) * r).toInt().coerceIn(0, w - 1)
            val y = (cy + Math.sin(a) * r).toInt().coerceIn(0, h - 1)
            val p = px[y * w + x]
            if ((p and 0xF0F0F0) != bgKey) continue
            br += android.graphics.Color.red(p); bgc += android.graphics.Color.green(p); bb += android.graphics.Color.blue(p); n++
        }
        br /= maxOf(n, 1); bgc /= maxOf(n, 1); bb /= maxOf(n, 1)
        val out = IntArray(w * h)
        var kept = 0
        for (i in px.indices) {
            val p = px[i]
            val a = android.graphics.Color.alpha(p)
            if (a == 0) continue
            val dr = android.graphics.Color.red(p) - br
            val dg = android.graphics.Color.green(p) - bgc
            val db = android.graphics.Color.blue(p) - bb
            val dist = Math.sqrt((dr * dr + dg * dg + db * db).toDouble())
            val k = ((dist - 45) / 60).coerceIn(0.0, 1.0)
            val oa = (a * k).toInt()
            if (oa > 0) { out[i] = android.graphics.Color.argb(oa, 255, 255, 255); if (oa > 128) kept++ }
        }
        // nothing stands out (single-colour icon): use its outline instead
        if (kept < w * h / 200) return full.copy(Bitmap.Config.ARGB_8888, true)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** cut away empty space around the shape */
    private fun trim(b: Bitmap): Bitmap? {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        var l = w; var t = h; var r = -1; var btm = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (android.graphics.Color.alpha(px[y * w + x]) > 24) {
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > btm) btm = y
            }
        }
        if (r < l || btm < t) return null
        return Bitmap.createBitmap(b, l, t, r - l + 1, btm - t + 1)
    }
}

/**
 * Paints a symbol the way theme-store icons look: a colour gradient, a soft drop shadow,
 * a glow for neon themes and a small shine on top — instead of a flat single colour.
 */
object GlyphArt {
    private class Look(val top: Int, val bottom: Int, val glow: Int? = null, val shadow: Int = 0x66000000, val shine: Boolean = true)

    private fun c(h: String) = android.graphics.Color.parseColor(h)

    private fun look(t: AppTheme): Look = when (t.id) {
        "vintage" -> Look(c("#FFF4CC"), c("#D69A3A"), shadow = 0x99301000.toInt())       // brass / gold
        "future" -> Look(c("#F2FFFF"), c("#38E6FF"), glow = c("#33F0FF"), shadow = 0x00000000) // neon
        "duck" -> Look(c("#7A4416"), c("#3E1D06"), shadow = 0x55FFF3B0, shine = false)   // brown on the yellow duck
        "flowers" -> Look(c("#C2588A"), c("#7A2550"), glow = c("#FFFFFF"), shadow = 0x33000000)
        "mountain" -> Look(c("#FFF9E3"), c("#E2CC8E"), shadow = 0x88000000.toInt())
        "sea" -> Look(c("#147C8A"), c("#053A42"), glow = c("#FFFFFF"), shadow = 0x22000000)
        else -> {
            val ink = t.iconInk
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(ink, hsv)
            val light = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1] * 0.6f, minOf(1f, hsv[2] * 1.25f + 0.1f)))
            Look(light, ink)
        }
    }

    /** a vector mark → white shape on transparent */
    fun maskOf(d: android.graphics.drawable.Drawable): Bitmap? = try {
        val b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val x = d.constantState?.newDrawable()?.mutate() ?: d
        x.setTint(android.graphics.Color.WHITE)
        x.setBounds(0, 0, 160, 160); x.draw(Canvas(b)); b
    } catch (_: Throwable) { null }

    fun draw(canvas: Canvas, mask: Bitmap, r: android.graphics.RectF, t: AppTheme) {
        val lk = look(t)
        val pad = 24
        val w = r.width().toInt() + pad * 2
        val h = r.height().toInt() + pad * 2
        val inner = android.graphics.RectF(pad.toFloat(), pad.toFloat(), (w - pad).toFloat(), (h - pad).toFloat())
        val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // 1) the shape, filled with the gradient
        val fill = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fc = Canvas(fill)
        fc.drawBitmap(mask, null, inner, bp)
        val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, inner.top, 0f, inner.bottom, lk.top, lk.bottom, android.graphics.Shader.TileMode.CLAMP)
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        }
        fc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), grad)
        // shine: a lighter band over the top third
        if (lk.shine) {
            val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, inner.top, 0f, inner.top + inner.height() * 0.45f,
                    0x66FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
            }
            fc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shine)
        }

        val ox = r.left - pad; val oy = r.top - pad
        // 2) glow (neon themes) and drop shadow, made from the shape's alpha
        val shape = fill.extractAlpha()
        lk.glow?.let { gc ->
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = gc; alpha = 170
                maskFilter = android.graphics.BlurMaskFilter(9f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawBitmap(shape, ox, oy, gp)
        }
        if (android.graphics.Color.alpha(lk.shadow) > 0) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lk.shadow
                maskFilter = android.graphics.BlurMaskFilter(4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawBitmap(shape, ox, oy + 3f, sp)
        }
        // 3) the symbol on top
        canvas.drawBitmap(fill, ox, oy, bp)
    }
}
