package com.cockronetwork.baantheme

import android.app.Activity
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Themed home-screen icons. Each icon is a pinned shortcut (same as every theme app on Android). */
object Shortcuts {
    private const val EXTRA_TARGET = "target"

    private fun idFor(cn: ComponentName) = "app:" + cn.flattenToShortString()

    fun build(c: Context, app: LaunchApp, theme: AppTheme, id: String = idFor(app.component).take(250)): ShortcutInfoCompat {
        val open = Intent(c, ShortcutProxyActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_TARGET, app.component.flattenToString())
            .putExtra("theme", theme.id)
        return ShortcutInfoCompat.Builder(c, id)
            .setShortLabel(app.label)
            .setIcon(IconCompat.createWithAdaptiveBitmap(IconMaker.makeAdaptive(c, theme, app.icon, app.component.packageName)))
            .setIntent(open)
            .build()
    }

    fun supported(c: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(c)

    fun pin(c: Context, app: LaunchApp, theme: AppTheme): Boolean =
        ShortcutManagerCompat.requestPinShortcut(c, build(c, app, theme), null)

    /** icons already placed on the home screen by this app */
    fun pinned(c: Context) = ShortcutManagerCompat.getShortcuts(c, ShortcutManagerCompat.FLAG_MATCH_PINNED)

    /** redraw every placed icon in [theme], in the same spot. Returns how many changed. */
    fun retheme(c: Context, theme: AppTheme): Int {
        val pinned = pinned(c)
        if (pinned.isEmpty()) return 0
        val apps = AppList.load(c).associateBy { it.component }
        val updated = pinned.mapNotNull { info ->
            val target = info.intent.getStringExtra(EXTRA_TARGET)?.let { ComponentName.unflattenFromString(it) }
                ?: info.intent.component?.takeIf { it.packageName != c.packageName }
            val app = target?.let { apps[it] } ?: return@mapNotNull null
            build(c, app, theme, info.id)
        }
        if (updated.isNotEmpty()) {
            ShortcutManagerCompat.enableShortcuts(c, updated)
            ShortcutManagerCompat.updateShortcuts(c, updated)
        }
        return updated.size
    }

    /** apps that already have a themed icon on the home screen */
    fun pinnedTargets(c: Context): Set<ComponentName> = pinned(c).mapNotNull { info ->
        info.intent.getStringExtra(EXTRA_TARGET)?.let { ComponentName.unflattenFromString(it) }
            ?: info.intent.component?.takeIf { it.packageName != c.packageName }
    }.toSet()

    /** redraw every placed icon in its own theme (after an app update changed how icons are drawn) */
    fun refreshAll(c: Context): Int {
        val pinned = pinned(c)
        if (pinned.isEmpty()) return 0
        val apps = AppList.load(c).associateBy { it.component }
        val updated = pinned.mapNotNull { info ->
            val target = info.intent.getStringExtra(EXTRA_TARGET)?.let { ComponentName.unflattenFromString(it) }
                ?: info.intent.component?.takeIf { it.packageName != c.packageName }
            val app = target?.let { apps[it] } ?: return@mapNotNull null
            val theme = Themes.byId(info.intent.getStringExtra("theme") ?: Prefs.currentTheme(c))
            build(c, app, theme, info.id)
        }
        if (updated.isNotEmpty()) ShortcutManagerCompat.updateShortcuts(c, updated)
        return updated.size
    }

    /** used by "กลับเป็นธีมเดิม": grey out our icons so the user knows to remove them */
    fun disableAll(c: Context): Int {
        val ids = pinned(c).map { it.id }
        if (ids.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(c, ids, c.getString(R.string.icon_disabled_msg))
        return ids.size
    }

    fun target(i: Intent): ComponentName? = i.getStringExtra(EXTRA_TARGET)?.let { ComponentName.unflattenFromString(it) }
}

/** Opens the real app when a themed icon is tapped. */
class ShortcutProxyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cn = Shortcuts.target(intent)
        try {
            if (cn == null) throw ActivityNotFoundException()
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            )
        } catch (e: Exception) {
            Toast.makeText(this, R.string.app_missing, Toast.LENGTH_LONG).show()
        }
        finish()
    }
}

/**
 * Xiaomi / Redmi / POCO, Oppo / Realme, Vivo block "Home screen shortcuts" by default:
 * without it icons and widgets silently never appear.
 */
object ShortcutPermission {
    private val MAKERS = listOf("xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "vivo", "iqoo", "huawei", "honor")

    fun needsGuide(): Boolean = Build.MANUFACTURER.lowercase() in MAKERS || Build.BRAND.lowercase() in MAKERS

    private fun isXiaomi() = Build.MANUFACTURER.lowercase() in listOf("xiaomi", "redmi", "poco")

    /** true / false when we can tell, null when the phone doesn't say */
    fun granted(c: Context): Boolean? {
        if (!isXiaomi()) return null
        return try {
            val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            val mode = m.invoke(ops, 10017, c.applicationInfo.uid, c.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            null
        }
    }

    fun openSettings(a: Activity) {
        val pkg = a.packageName
        val tries = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", pkg),
            Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", pkg),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")),
        )
        for (i in tries) {
            try { a.startActivity(i); return } catch (_: Exception) {}
        }
    }

    /**
     * Shows the guide when this phone brand needs it and we haven't confirmed the permission.
     * [then] runs right away when no guide is needed, or after the user taps "เปิดแล้ว".
     */
    fun check(a: Activity, force: Boolean = false, then: () -> Unit) {
        val g = granted(a)
        if (!force && (g == true || (!needsGuide() && g == null) || (g == null && Prefs.shortcutPermissionSeen(a)))) {
            then(); return
        }
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.perm_title)
            .setMessage(R.string.perm_msg)
            .setPositiveButton(R.string.perm_open) { _, _ -> openSettings(a) }
            .setNeutralButton(R.string.perm_done) { _, _ -> Prefs.setShortcutPermissionSeen(a); then() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
