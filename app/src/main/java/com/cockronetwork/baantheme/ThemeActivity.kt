package com.cockronetwork.baantheme

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

class ThemeActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_THEME = "theme"
    }

    private lateinit var theme: AppTheme
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_theme)
        theme = Themes.byId(intent.getStringExtra(EXTRA_THEME))

        findViewById<android.view.View>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.title).apply {
            text = theme.name
            typeface = ResourcesCompat.getFont(this@ThemeActivity, theme.font)
        }
        findViewById<TextView>(R.id.desc).text = theme.desc
        findViewById<ImageView>(R.id.wall).setImageResource(theme.thumb)
        // load the sharp wallpaper after the screen is up
        io.execute {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = BitmapFactory.decodeResource(resources, theme.wall, opts)
            main.post { if (!isDestroyed) findViewById<ImageView>(R.id.wall).setImageBitmap(bmp) }
        }

        showHomePreview()
        showWidgetPreview(R.id.pv_calendar, WidgetKind.CALENDAR)
        showWidgetPreview(R.id.pv_view, WidgetKind.VIEW)


        findViewById<android.view.View>(R.id.btn_wall).setOnClickListener { askWallpaper() }
        findViewById<android.view.View>(R.id.btn_widget).setOnClickListener { askWidget() }
        findViewById<android.view.View>(R.id.btn_icons).setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java).putExtra(EXTRA_THEME, theme.id))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    private fun showWidgetPreview(containerId: Int, kind: WidgetKind) {
        val box = findViewById<FrameLayout>(containerId)
        val v = WidgetRenderer.build(this, kind, theme.id).apply(this, box)
        box.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun showHomePreview() {
        val phone = findViewById<FrameLayout>(R.id.phone)
        val clock = WidgetRenderer.build(this, WidgetKind.CLOCK, theme.id).apply(this, phone)
        phone.addView(clock)
        val shortcuts = AppList.sample(this, 4).map { app ->
            ImageView(this).apply {
                contentDescription = app.label
                setImageBitmap(IconMaker.make(theme, app.icon))
                phone.addView(this)
            }
        }
        // Coordinates describe a suggested arrangement on a 100 × 100 home screen.
        val (clockBox, spots) = when (theme.id) {
            "vintage" -> HomeLayout(7, 61, 56, 17) to listOf(12 to 84, 32 to 84, 54 to 84, 74 to 84)
            "future" -> HomeLayout(5, 7, 35, 28) to listOf(6 to 56, 23 to 65, 61 to 74, 78 to 83)
            "duck" -> HomeLayout(60, 5, 33, 19) to listOf(6 to 74, 26 to 77, 51 to 81, 73 to 85)
            "flowers" -> HomeLayout(5, 7, 44, 18) to listOf(7 to 33, 7 to 48, 7 to 63, 7 to 78)
            "mountain" -> HomeLayout(53, 73, 42, 22) to listOf(7 to 15, 29 to 31, 18 to 48, 36 to 62)
            else -> HomeLayout(5, 6, 48, 20) to listOf(7 to 76, 27 to 76, 55 to 84, 75 to 84)
        }
        phone.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            val w = r - l
            val h = b - t
            if (w == or - ol && h == ob - ot) return@addOnLayoutChangeListener
            fun place(view: android.view.View, x: Int, y: Int, width: Int, height: Int) {
                view.layoutParams = FrameLayout.LayoutParams(width, height).apply {
                    leftMargin = w * x / 100
                    topMargin = h * y / 100
                }
            }
            place(clock, clockBox.x, clockBox.y, w * clockBox.w / 100, h * clockBox.h / 100)
            val size = minOf(w * 17 / 100, h / 8)
            shortcuts.zip(spots).forEach { (icon, spot) -> place(icon, spot.first, spot.second, size, size) }
        }
    }

    private data class HomeLayout(val x: Int, val y: Int, val w: Int, val h: Int)

    private fun askWallpaper() {
        val opts = arrayOf(getString(R.string.wall_home), getString(R.string.wall_lock), getString(R.string.wall_both))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.wall_where)
            .setItems(opts) { _, which ->
                val flags = when (which) {
                    0 -> WallpaperManager.FLAG_SYSTEM
                    1 -> WallpaperManager.FLAG_LOCK
                    else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                setWallpaper(flags)
            }
            .show()
    }

    private fun setWallpaper(flags: Int) {
        Toast.makeText(this, R.string.wall_setting, Toast.LENGTH_SHORT).show()
        val app = applicationContext
        io.execute {
            val ok = try {
                val bmp = BitmapFactory.decodeResource(app.resources, theme.wall)
                WallpaperManager.getInstance(app).setBitmap(bmp, null, true, flags)
                true
            } catch (e: Exception) {
                false
            }
            main.post {
                Toast.makeText(app, if (ok) R.string.wall_done else R.string.wall_fail, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun askWidget() {
        val kinds = WidgetKind.values()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_which)
            .setItems(kinds.map { getString(it.label) }.toTypedArray()) { _, which ->
                val ok = WidgetPinnedReceiver.requestPin(this, kinds[which], theme.id)
                if (ok) {
                    Toast.makeText(this, R.string.widget_hint, Toast.LENGTH_LONG).show()
                } else {
                    Prefs.setPendingPin(this, theme.id)
                    MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.widget_manual)
                        .setPositiveButton(R.string.ok, null)
                        .show()
                }
            }
            .show()
    }
}
