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
                app.contentResolver.openInputStream(uri)?.use { input ->
                    backupFile(app).outputStream().use { input.copyTo(it) }
                }
            } catch (_: Exception) {}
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
                if (f.length() > 0) {
                    val opts = BitmapFactory.Options()
                    val bmp = BitmapFactory.decodeFile(f.path, opts)
                    wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                } else {
                    wm.clear(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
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
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.restore_title)
            .setMessage(if (Wallpapers.hasBackup(a)) R.string.restore_msg_backup else R.string.restore_msg_default)
            .setPositiveButton(R.string.restore_go) { _, _ ->
                Wallpapers.restore(a) { ok ->
                    val icons = Shortcuts.disableAll(a)
                    Prefs.setCurrentTheme(a, null)
                    MaterialAlertDialogBuilder(a)
                        .setTitle(if (ok) R.string.restore_done else R.string.wall_fail)
                        .setMessage(a.getString(R.string.restore_after, icons))
                        .setPositiveButton(R.string.ok, null)
                        .show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
