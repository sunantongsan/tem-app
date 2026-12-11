package com.cockronetwork.baantheme

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import java.util.UUID
import java.util.concurrent.Executors

/** Apply from the preview. No checklist or extra confirmation inside the app. */
class ThemeSetup(private val screen: ThemeActivity) {
    private var pending: String? = null
    private val chooser = screen.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val token = pending ?: return@registerForActivityResult
        pending = null
        // Settings can return RESULT_CANCELED even when the user changed the default.
        if (HomeSafety.isDefaultHome(screen)) {
            if (!QuickTheme.take(screen, token, ::finished)) {
                idle()
                // The new Home may have consumed the request while we were away.
                if (Prefs.currentTheme(screen) == screen.intent.getStringExtra(ThemeActivity.EXTRA_THEME)) screen.finish()
            }
        } else {
            QuickTheme.cancel(screen, token)
            idle()
        }
    }

    fun restore(state: Bundle?) {
        pending = state?.getString("home_request")
    }

    fun save(state: Bundle) {
        state.putString("home_request", pending)
    }

    private fun idle() {
        if (screen.isDestroyed || screen.isFinishing) return
        screen.findViewById<TextView>(R.id.btn_apply).apply {
            isEnabled = true
            setText(R.string.apply_theme)
        }
    }

    fun apply(theme: AppTheme, full: Boolean) {
        if (pending != null || screen.isFinishing || screen.isDestroyed) return
        screen.findViewById<TextView>(R.id.btn_apply).apply {
            isEnabled = false
            setText(R.string.quick_applying)
        }
        val manager = WallpaperManager.getInstance(screen)
        if (!runCatching { manager.isWallpaperSupported && manager.isSetWallpaperAllowed }.getOrDefault(false)) {
            idle()
            Toast.makeText(screen, R.string.wall_fail, Toast.LENGTH_LONG).show()
            return
        }
        if (!full || HomeSafety.isDefaultHome(screen)) {
            QuickTheme.start(screen, theme, full, ::finished)
            return
        }
        if (HomeSafety.shouldStepAside(screen)) {
            idle()
            Toast.makeText(screen, R.string.home_safe_mode, Toast.LENGTH_LONG).show()
            return
        }
        val token = QuickTheme.remember(screen, theme.id)
        pending = token
        // MIUI/HyperOS often closes the role request before showing it. Open its
        // Home picker directly, never reopen a picker after an explicit cancellation.
        val miui = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.lowercase() in setOf("xiaomi", "redmi", "poco")
        }
        val role = if (Build.VERSION.SDK_INT >= 29) runCatching {
            val rm = screen.getSystemService(RoleManager::class.java)
            if (rm?.isRoleAvailable(RoleManager.ROLE_HOME) == true)
                rm.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
        }.getOrNull() else null
        val settings = Intent(Settings.ACTION_HOME_SETTINGS)
        val choices = if (miui) listOfNotNull(settings, role) else listOfNotNull(role, settings)
        for (intent in choices) {
            try {
                chooser.launch(intent)
                if (intent === settings) Toast.makeText(screen, R.string.quick_pick, Toast.LENGTH_LONG).show()
                return
            } catch (_: android.content.ActivityNotFoundException) {
            } catch (_: SecurityException) {}
        }
        QuickTheme.cancel(screen, token)
        pending = null
        idle()
        Toast.makeText(screen, R.string.quick_unavailable, Toast.LENGTH_LONG).show()
    }

    private fun finished(ok: Boolean) {
        idle()
        if (!ok || screen.isDestroyed || screen.isFinishing ||
            !screen.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        // Show the result without making the user hunt for a Done button.
        runCatching {
            screen.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        screen.finish()
    }
}

/** Some devices open the new Home directly, without resuming the old app first.
 * Either activity can consume the pending choice, at most once, after system consent. */
object QuickTheme {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private fun state(c: Context) = c.getSharedPreferences("theme_setup", Context.MODE_PRIVATE)

    fun remember(c: Context, id: String): String {
        val token = UUID.randomUUID().toString()
        state(c).edit().putString("token", token).putString("id", id)
            .putLong("at", System.currentTimeMillis()).apply()
        return token
    }

    fun cancel(c: Context, token: String) {
        val p = state(c)
        if (p.getString("token", null) == token) p.edit().clear().apply()
    }

    // Called only on the main thread.
    fun take(c: Context, token: String? = null, done: (Boolean) -> Unit = {}): Boolean {
        val p = state(c)
        val saved = p.getString("token", null) ?: return false
        if (token != null && token != saved) return false
        if (!HomeSafety.isDefaultHome(c)) return false
        val id = p.getString("id", null)
        val age = System.currentTimeMillis() - p.getLong("at", 0)
        cancel(c, saved)
        if (age !in 0L..300_000L) return false
        val theme = Themes.all.firstOrNull { it.id == id } ?: return false
        start(c, theme, true, done)
        return true
    }

    fun start(c: Context, theme: AppTheme, full: Boolean, done: (Boolean) -> Unit) {
        val app = c.applicationContext
        worker.execute {
            val ok = try {
                val wm = WallpaperManager.getInstance(app)
                check(wm.isWallpaperSupported && wm.isSetWallpaperAllowed)
                val image = theme.wall.bitmap(app, 2600) ?: error("missing wallpaper")
                // Home only. No lock-screen write and no live wallpaper picker.
                wm.setBitmap(image, null, true, WallpaperManager.FLAG_SYSTEM) > 0
            } catch (_: Exception) { false }
            var partial = false
            if (ok) {
                Prefs.setBackgroundTheme(app, theme.id)
                if (full) {
                    Prefs.setCurrentTheme(app, theme.id)
                    try { WidgetRenderer.retheme(app, theme.id) } catch (_: Exception) { partial = true }
                    try { Shortcuts.retheme(app, theme) } catch (_: Exception) { partial = true }
                }
            }
            main.post {
                val msg = when {
                    !ok -> R.string.wall_fail
                    partial -> R.string.quick_partial
                    full -> R.string.quick_done
                    else -> R.string.wall_done
                }
                Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                done(ok)
            }
        }
    }
}
