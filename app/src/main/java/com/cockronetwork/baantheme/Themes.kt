package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Color

data class AppTheme(
    val id: String,
    val name: String,
    val desc: String,
    val font: Int,
    val wall: Int,
    val thumb: Int,
    val banner: Int,
    val motif: Int,
    val iconPlate: Int,
    val iconInk: Int,
)

object Themes {
    val all = listOf(
        AppTheme(
            "vintage", "ย้อนยุค", "กระดาษเก่า แผนที่โบราณ เข็มทิศ",
            R.font.charm_bold, R.drawable.wall_vintage, R.drawable.thumb_vintage, R.drawable.banner_vintage, R.drawable.motif_vintage,
            R.drawable.plate_vintage, Color.parseColor("#FFF1D3"),
        ),
        AppTheme(
            "future", "อนาคต", "แสงนีออน ตารางดิจิทัล โลกไซเบอร์",
            R.font.chakra_petch, R.drawable.wall_future, R.drawable.thumb_future, R.drawable.banner_future, R.drawable.motif_future,
            R.drawable.plate_future, Color.parseColor("#99F9FF"),
        ),
        AppTheme(
            "duck", "เป็ดเป็ด", "ฝูงเป็ดจาก Duck War สงคราม เป็ด เป็ด",
            R.font.itim, R.drawable.wall_duck, R.drawable.thumb_duck, R.drawable.banner_duck, R.drawable.motif_duck,
            R.drawable.plate_duck, Color.parseColor("#553019"),
        ),
        AppTheme(
            "flowers", "ดอกไม้", "ดอกไม้หวาน ๆ โทนชมพูพาสเทล",
            R.font.mali, R.drawable.wall_flowers, R.drawable.thumb_flowers, R.drawable.banner_flowers, R.drawable.motif_flowers,
            R.drawable.plate_flowers, Color.parseColor("#73314F"),
        ),
        AppTheme(
            "mountain", "วิวภูเขา", "ทิวเขายามเช้า หมอกบาง ๆ",
            R.font.kanit_light, R.drawable.wall_mountain, R.drawable.thumb_mountain, R.drawable.banner_mountain, R.drawable.motif_mountain,
            R.drawable.plate_mountain, Color.parseColor("#FCEDC0"),
        ),
        AppTheme(
            "sea", "วิวทะเล", "พระอาทิตย์ตกริมทะเล ต้นมะพร้าว",
            R.font.mitr, R.drawable.wall_sea, R.drawable.thumb_sea, R.drawable.banner_sea, R.drawable.motif_sea,
            R.drawable.plate_sea, Color.parseColor("#093F49"),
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
