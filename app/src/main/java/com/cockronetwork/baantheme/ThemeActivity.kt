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
import android.widget.LinearLayout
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

        showWidgetPreview(R.id.pv_clock, WidgetKind.CLOCK)
        showWidgetPreview(R.id.pv_calendar, WidgetKind.CALENDAR)
        showWidgetPreview(R.id.pv_view, WidgetKind.VIEW)
        showIconPreview()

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

    private fun showIconPreview() {
        val row = findViewById<LinearLayout>(R.id.pv_icons)
        val apps = AppList.sample(this, 4)
        val size = (resources.displayMetrics.density * 48).toInt()
        apps.forEach { app ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
            val iv = ImageView(this).apply { setImageBitmap(IconMaker.make(theme, app.icon)) }
            col.addView(iv, LinearLayout.LayoutParams(size, size))
            val tv = TextView(this).apply {
                text = app.label; textSize = 10f; maxLines = 1
                setTextColor(android.graphics.Color.WHITE)
                setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
                gravity = android.view.Gravity.CENTER
            }
            col.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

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
