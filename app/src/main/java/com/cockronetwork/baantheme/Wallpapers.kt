package com.cockronetwork.baantheme

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.concurrent.Executors

object Wallpapers {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun backupFile(c: Context) = File(c.filesDir, "original_wallpaper.img")
    fun hasBackup(c: Context) = backupFile(c).length() > 0

    /** keep a copy of the photo the user says was their old wallpaper */
    fun saveBackup(c: Context, uri: Uri) {
        val app = c.applicationContext
        io.execute {
            try {
                val tmp = File(app.filesDir, "original_wallpaper.tmp")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                } ?: error("Cannot read picture")
                check(tmp.length() > 0 && tmp.renameTo(backupFile(app)))
                main.post { Toast.makeText(app, R.string.quick_saved, Toast.LENGTH_SHORT).show() }
            } catch (_: Exception) {
                main.post { Toast.makeText(app, R.string.quick_save_failed, Toast.LENGTH_SHORT).show() }
            }
        }
    }

    fun askWhere(a: Activity, onPick: (Int) -> Unit) {
        val opts = arrayOf(a.getString(R.string.wall_home), a.getString(R.string.wall_lock), a.getString(R.string.wall_both))
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.wall_where)
            .setItems(opts) { _, which ->
                onPick(
                    when (which) {
                        0 -> WallpaperManager.FLAG_SYSTEM
                        1 -> WallpaperManager.FLAG_LOCK
                        else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    }
                )
            }
            .show()
    }

    /** is our live wallpaper the current home-screen wallpaper? */
    fun liveActive(c: Context): Boolean = try {
        WallpaperManager.getInstance(c).wallpaperInfo?.packageName == c.packageName
    } catch (e: Exception) { false }

    /**
     * Home screen goes through the live wallpaper, so the theme can choose the phone's colours
     * (keyboard etc.). The first time Android shows its own "set wallpaper" screen; after that
     * switching themes is instant. Lock screen gets the plain picture.
     */
    fun apply(a: Activity, theme: AppTheme, flags: Int, done: (Boolean) -> Unit = {}) {
        val home = flags and WallpaperManager.FLAG_SYSTEM != 0
        val lock = flags and WallpaperManager.FLAG_LOCK != 0
        if (lock) Prefs.setBackgroundTheme(a, null)
        if (!home) { applyPicture(a, theme, flags, done); return }
        Prefs.setLiveTheme(a, theme.id)
        if (liveActive(a)) {
            if (lock) applyPicture(a, theme, WallpaperManager.FLAG_LOCK, done)
            else { Toast.makeText(a, R.string.wall_done, Toast.LENGTH_SHORT).show(); done(true) }
            return
        }
        try {
            val pick = android.content.Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(a, ThemeWallpaperService::class.java))
            a.startActivity(pick)
            Toast.makeText(a, R.string.live_hint, Toast.LENGTH_LONG).show()
            if (lock) applyPicture(a, theme, WallpaperManager.FLAG_LOCK) {}
            done(true)
        } catch (e: Exception) {
            applyPicture(a, theme, flags, done) // phone without live wallpapers: plain picture
        }
    }

    fun applyPicture(c: Context, theme: AppTheme, flags: Int, done: (Boolean) -> Unit = {}) {
        val app = c.applicationContext
        Toast.makeText(app, R.string.wall_setting, Toast.LENGTH_SHORT).show()
        io.execute {
            val ok = try {
                val bmp = theme.wall.bitmap(app, 2600) ?: error("no wallpaper")
                WallpaperManager.getInstance(app).setBitmap(bmp, null, true, flags)
                true
            } catch (e: Exception) { false }
            main.post {
                Toast.makeText(app, if (ok) R.string.wall_done else R.string.wall_fail, Toast.LENGTH_SHORT).show()
                done(ok)
            }
        }
    }

    /** back to the saved photo, or the phone's own default wallpaper */
    fun restore(c: Context, done: (Boolean) -> Unit) {
        val app = c.applicationContext
        io.execute {
            val ok = try {
                val wm = WallpaperManager.getInstance(app)
                val f = backupFile(app)
                val flags = if (Prefs.quickHomeOnly(app)) WallpaperManager.FLAG_SYSTEM
                    else WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                if (f.length() > 0) {
                    val opts = BitmapFactory.Options()
                    val bmp = BitmapFactory.decodeFile(f.path, opts)
                    wm.setBitmap(bmp, null, true, flags)
                } else {
                    wm.clear(flags)
                }
                true
            } catch (e: Exception) { false }
            main.post { done(ok) }
        }
    }
}

object Help {
    fun twoIcons(a: Activity) {
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.two_icons_title)
            .setMessage(R.string.two_icons_msg)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    fun restore(a: Activity) {
        val home = HomeSafety.isDefaultHome(a)
        val msg = a.getString(if (Wallpapers.hasBackup(a)) R.string.restore_msg_backup else R.string.restore_msg_default) +
            if (home) "\n\n" + a.getString(R.string.restore_msg_home) else ""
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.restore_title)
            .setMessage(msg)
            .setPositiveButton(R.string.restore_go) { _, _ ->
                Wallpapers.restore(a) { ok ->
                    val icons = Shortcuts.disableAll(a)
                    Prefs.setCurrentTheme(a, null)
                    Prefs.setBackgroundTheme(a, null)
                    val d = MaterialAlertDialogBuilder(a)
                        .setTitle(if (ok) R.string.restore_done else R.string.wall_fail)
                        .setMessage(a.getString(R.string.restore_after, icons) +
                            if (home) "\n\n" + a.getString(R.string.restore_after_home) else "")
                    if (home) {
                        // last step: the user picks the phone's own home screen again
                        d.setPositiveButton(R.string.restore_pick_home) { _, _ -> HomeSafety.chooseHome(a) }
                    } else d.setPositiveButton(R.string.ok, null)
                    d.setCancelable(false).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

/** "ใช้ธีมนี้": change only the wallpaper (phone stays the same) or everything (icons + colours + wallpaper) */
object ApplyChoice {
    fun ask(a: Activity, go: (full: Boolean) -> Unit) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val box = android.widget.LinearLayout(a).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(4))
        }
        var dialog: androidx.appcompat.app.AlertDialog? = null
        fun card(title: Int, sub: Int, emoji: String, full: Boolean) = com.google.android.material.card.MaterialCardView(a).apply {
            radius = 18 * dp
            strokeWidth = px(2)
            strokeColor = 0xFFD9CFF5.toInt()
            cardElevation = 0f
            setContentPadding(px(16), px(14), px(16), px(14))
            isClickable = true
            setOnClickListener { dialog?.dismiss(); go(full) }
            addView(android.widget.LinearLayout(a).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(android.widget.TextView(a).apply { text = emoji; textSize = 30f; setPadding(0, 0, px(14), 0) })
                addView(android.widget.LinearLayout(a).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    addView(android.widget.TextView(a).apply {
                        setText(title); textSize = 18f; setTextColor(0xFF1E1633.toInt())
                        typeface = androidx.core.content.res.ResourcesCompat.getFont(a, R.font.kanit_medium)
                    })
                    addView(android.widget.TextView(a).apply { setText(sub); textSize = 14f; setTextColor(0xFF6B6385.toInt()) })
                })
            })
        }
        box.addView(card(R.string.choice_wall, R.string.choice_wall_sub, "🖼️", false),
            android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(12) })
        box.addView(card(R.string.choice_full, if (HomeSafety.isDefaultHome(a)) R.string.quick_ready else R.string.choice_full_sub, "✨", true),
            android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(12) })
        box.addView(android.widget.TextView(a).apply {
            setText(R.string.choice_undo); textSize = 13f; setTextColor(0xFF6B6385.toInt())
            gravity = android.view.Gravity.CENTER
        })
        dialog = MaterialAlertDialogBuilder(a)
            .setTitle(R.string.choice_title)
            .setView(android.widget.ScrollView(a).apply { addView(box) })
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
