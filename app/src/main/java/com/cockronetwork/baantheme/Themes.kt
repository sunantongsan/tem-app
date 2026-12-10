package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Color

enum class IconShape { OLD_FRAME, HEXAGON, DUCK_CIRCLE, FLOWER, SQUIRCLE, SEA_CIRCLE }

data class AppTheme(
    val id: String,
    val name: String,
    val desc: String,
    val font: Int,
    val wall: Int,
    val thumb: Int,
    val banner: Int,
    val motif: Int,
    val frameStart: Int,
    val frameEnd: Int,
    val frameStroke: Int?,
    val shape: IconShape,
    val sepiaIcons: Boolean = false,
)

object Themes {
    val all = listOf(
        AppTheme(
            "vintage", "ย้อนยุค", "กระดาษเก่า แผนที่โบราณ เข็มทิศ",
            R.font.charm_bold, R.drawable.wall_vintage, R.drawable.thumb_vintage, R.drawable.banner_vintage, R.drawable.motif_vintage,
            Color.parseColor("#F6E9CB"), Color.parseColor("#D8B97E"), Color.parseColor("#6B4320"),
            IconShape.OLD_FRAME, sepiaIcons = true,
        ),
        AppTheme(
            "future", "อนาคต", "แสงนีออน ตารางดิจิทัล โลกไซเบอร์",
            R.font.chakra_petch, R.drawable.wall_future, R.drawable.thumb_future, R.drawable.banner_future, R.drawable.motif_future,
            Color.parseColor("#2A0B4A"), Color.parseColor("#07021A"), Color.parseColor("#21F3FF"),
            IconShape.HEXAGON,
        ),
        AppTheme(
            "duck", "เป็ดเป็ด", "ฝูงเป็ดจาก Duck War สงคราม เป็ด เป็ด",
            R.font.itim, R.drawable.wall_duck, R.drawable.thumb_duck, R.drawable.banner_duck, R.drawable.motif_duck,
            Color.parseColor("#FFF08A"), Color.parseColor("#FFC928"), Color.parseColor("#3B2A12"),
            IconShape.DUCK_CIRCLE,
        ),
        AppTheme(
            "flowers", "ดอกไม้", "ดอกไม้หวาน ๆ โทนชมพูพาสเทล",
            R.font.mali, R.drawable.wall_flowers, R.drawable.thumb_flowers, R.drawable.banner_flowers, R.drawable.motif_flowers,
            Color.parseColor("#FFF4F8"), Color.parseColor("#FFC2D8"), Color.parseColor("#F06292"),
            IconShape.FLOWER,
        ),
        AppTheme(
            "mountain", "วิวภูเขา", "ทิวเขายามเช้า หมอกบาง ๆ",
            R.font.kanit_light, R.drawable.wall_mountain, R.drawable.thumb_mountain, R.drawable.banner_mountain, R.drawable.motif_mountain,
            Color.parseColor("#4A4C8C"), Color.parseColor("#E2928A"), null,
            IconShape.SQUIRCLE,
        ),
        AppTheme(
            "sea", "วิวทะเล", "พระอาทิตย์ตกริมทะเล ต้นมะพร้าว",
            R.font.mitr, R.drawable.wall_sea, R.drawable.thumb_sea, R.drawable.banner_sea, R.drawable.motif_sea,
            Color.parseColor("#6A3D8A"), Color.parseColor("#F2766B"), null,
            IconShape.SEA_CIRCLE,
        ),
    )

    fun byId(id: String?): AppTheme = all.firstOrNull { it.id == id } ?: all[2]
}

object Prefs {
    private const val FILE = "baan_theme"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun widgetTheme(c: Context, widgetId: Int): String? = sp(c).getString("w_$widgetId", null)
    fun setWidgetTheme(c: Context, widgetId: Int, themeId: String) = sp(c).edit().putString("w_$widgetId", themeId).apply()
    fun removeWidget(c: Context, widgetId: Int) = sp(c).edit().remove("w_$widgetId").apply()

    /** theme picked in the app right before asking the launcher to pin a widget */
    fun setPendingPin(c: Context, themeId: String) =
        sp(c).edit().putString("pending_theme", themeId).putLong("pending_at", System.currentTimeMillis()).apply()

    fun pendingPin(c: Context): String? {
        val p = sp(c)
        val fresh = System.currentTimeMillis() - p.getLong("pending_at", 0) < 2 * 60_000
        return if (fresh) p.getString("pending_theme", null) else null
    }

    fun clearPendingPin(c: Context) = sp(c).edit().putLong("pending_at", 0).apply()

    fun lastTheme(c: Context): String? = sp(c).getString("current_theme", null) ?: sp(c).getString("pending_theme", null)

    /** theme the user applied with "ใช้ธีมนี้" */
    fun currentTheme(c: Context): String? = sp(c).getString("current_theme", null)
    fun setCurrentTheme(c: Context, id: String?) = sp(c).edit().putString("current_theme", id).apply()

    fun shortcutPermissionSeen(c: Context) = sp(c).getBoolean("perm_seen", false)
    fun setShortcutPermissionSeen(c: Context) = sp(c).edit().putBoolean("perm_seen", true).apply()

    fun backupAsked(c: Context) = sp(c).getBoolean("backup_asked", false)
    fun setBackupAsked(c: Context) = sp(c).edit().putBoolean("backup_asked", true).apply()
}
