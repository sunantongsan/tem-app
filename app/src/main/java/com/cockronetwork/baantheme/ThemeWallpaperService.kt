package com.cockronetwork.baantheme

import android.app.WallpaperColors
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * The theme wallpaper as a (still) live wallpaper.
 *
 * A normal picture wallpaper lets Android guess the phone's colours (keyboard, quick settings…)
 * from the picture — for the duck theme it picks the sky blue, so Gboard turns pale/white.
 * A live wallpaper can tell Android the colours itself, so the duck theme gets a yellow keyboard.
 * Switching themes afterwards is instant: no system screen, no new wallpaper to set.
 */
class ThemeWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ThemeEngine()

    inner class ThemeEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private var bitmap: Bitmap? = null
        private var themeId: String? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            Prefs.listen(this@ThemeWallpaperService, this)
            load()
        }

        override fun onDestroy() {
            Prefs.unlisten(this@ThemeWallpaperService, this)
            bitmap = null
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            if (key == Prefs.LIVE_THEME) {
                load()
                draw()
                if (Build.VERSION.SDK_INT >= 27) notifyColorsChanged()
            }
        }

        private fun load() {
            val id = Prefs.liveTheme(this@ThemeWallpaperService) ?: Prefs.currentTheme(this@ThemeWallpaperService) ?: "duck"
            if (id == themeId && bitmap != null) return
            themeId = id
            val dm = resources.displayMetrics
            bitmap = Themes.byId(id).wall.bitmap(this@ThemeWallpaperService, maxOf(dm.widthPixels, dm.heightPixels) + 200)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            draw()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) draw()
        }

        private fun draw() {
            val b = bitmap ?: return
            val holder = surfaceHolder
            val canvas = try { holder.lockCanvas() } catch (e: Exception) { null } ?: return
            try {
                val w = canvas.width.toFloat(); val h = canvas.height.toFloat()
                // centre-crop the picture to the screen
                val scale = maxOf(w / b.width, h / b.height)
                val sw = w / scale; val sh = h / scale
                val left = (b.width - sw) / 2f; val top = (b.height - sh) / 2f
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(b, Rect(left.toInt(), top.toInt(), (left + sw).toInt(), (top + sh).toInt()), RectF(0f, 0f, w, h), paint)
            } finally {
                try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) {}
            }
        }

        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < 27) return null
            val t = Themes.byId(themeId)
            val fromPicture = bitmap?.let { b ->
                try { WallpaperColors.fromBitmap(Bitmap.createScaledBitmap(b, 112, 200, true)) } catch (e: Exception) { null }
            }
            val seed = t.seedColor ?: return fromPicture
            // theme colour first, the picture's own main colour as the second choice
            return WallpaperColors(Color.valueOf(seed), fromPicture?.primaryColor, fromPicture?.secondaryColor)
        }
    }
}
