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

    private val setup = ThemeSetup(this)
    private lateinit var theme: AppTheme
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setup.restore(savedInstanceState)
        setContentView(R.layout.activity_theme)
        theme = Themes.byId(intent.getStringExtra(EXTRA_THEME))

        findViewById<android.view.View>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.title).apply {
            text = theme.name
            typeface = ResourcesCompat.getFont(this@ThemeActivity, theme.font)
        }
        findViewById<TextView>(R.id.desc).text = theme.desc
        theme.thumb.into(findViewById(R.id.wall), 480)
        // load the sharp wallpaper after the screen is up
        io.execute {
            val bmp = theme.wall.bitmap(this, 1100)
            main.post { if (!isDestroyed) findViewById<ImageView>(R.id.wall).setImageBitmap(bmp) }
        }

        findViewById<FrameLayout>(R.id.pv_view).addView(ThemeClock.create(this, theme),
            FrameLayout.LayoutParams(-1, -1))
        showIconPreview()
        Ads.banner(this, findViewById(R.id.ad_banner))

        findViewById<android.view.View>(R.id.btn_apply).setOnClickListener {
            ApplyChoice.ask(this) { full -> setup.apply(theme, full) }
        }
        findViewById<android.view.View>(R.id.btn_wall).setOnClickListener {
            Wallpapers.askWhere(this) { Wallpapers.apply(this, theme, it) }
        }
        findViewById<android.view.View>(R.id.btn_widget).setOnClickListener { askWidget() }
        findViewById<android.view.View>(R.id.btn_icons).setOnClickListener { pickIconStyle() }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        setup.save(outState)
        super.onSaveInstanceState(outState)
    }

    /** "แบบไอคอน": the app's symbol in the theme colour, or the app's own icon on the theme frame */
    private fun pickIconStyle() {
        val keys = arrayOf("tint", "frame")
        val names = arrayOf(getString(R.string.icon_style_tint), getString(R.string.icon_style_frame))
        val cur = keys.indexOf(Prefs.iconStyle(this)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.icon_style_title)
            .setSingleChoiceItems(names, cur) { d, which ->
                Prefs.setIconStyle(this, keys[which])
                showIconPreview()
                d.dismiss()
            }
            .show()
    }

    private var previewDock: Array<String?>? = null
    private var request = 0
    private fun showIconPreview() {
        val row = findViewById<LinearLayout>(R.id.pv_icons)
        row.background = ThemeClock.dock(this, theme)
        val id = ++request
        val app = applicationContext
        val style = Prefs.iconStyle(this)
        io.execute {
            val dock = previewDock ?: runCatching {
                if (HomeStore.exists(app)) HomeStore.load(app).dock
                else HomeStore.firstLayout(app, HomeApps.load(app)).dock
            }.getOrNull()?.also { previewDock = it } ?: return@execute
            main.post {
                if (isDestroyed || isFinishing || id != request) return@post
                row.removeAllViews()
                dock.forEach { key ->
                    val iv = ImageView(this)
                    key?.let { android.content.ComponentName.unflattenFromString(it) }?.let {
                        Icons.bind(iv, theme, HomeApp("", it), style)
                    }
                    row.addView(iv, LinearLayout.LayoutParams(0, -1, 1f))
                }
            }
        }
    }

    private fun askWidget() {
        val kinds = WidgetKind.values()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_which)
            .setItems(kinds.map { "${getString(it.label)} · ${getString(it.size)}" }.toTypedArray()) { _, which ->
              ShortcutPermission.check(this) {
                val ok = WidgetPinnedReceiver.requestPin(this, kinds[which], theme.id)
                if (ok) {
                    Toast.makeText(this, R.string.widget_sent, Toast.LENGTH_LONG).show()
                } else {
                    Prefs.setPendingPin(this, theme.id)
                    MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.widget_manual)
                        .setPositiveButton(R.string.ok, null)
                        .show()
                }
              }
            }
            .show()
    }
}
