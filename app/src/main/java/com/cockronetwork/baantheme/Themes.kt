package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Color

enum class IconShape { TICKET, ORBIT, BUOY, FLOWER, TRAIL_SIGN, SPEECH }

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
            "vintage", "ย้อนยุค", "โรงหนังรอบค่ำ · ตั๋วชมภาพยนตร์",
            R.font.charm_bold, R.drawable.wall_vintage, R.drawable.thumb_vintage, R.drawable.banner_vintage, R.drawable.motif_vintage,
            Color.parseColor("#FFF0BE"), Color.parseColor("#F3BC74"), Color.parseColor("#8B271E"),
            IconShape.TICKET, sepiaIcons = true,
        ),
        AppTheme(
            "future", "อนาคต", "วงโคจร · สถานีเฝ้าดวงจันทร์",
            R.font.chakra_petch, R.drawable.wall_future, R.drawable.thumb_future, R.drawable.banner_future, R.drawable.motif_future,
            Color.parseColor("#17393C"), Color.parseColor("#07191B"), Color.parseColor("#6AF1DF"),
            IconShape.ORBIT,
        ),
        AppTheme(
            "duck", "เป็ดเป็ด", "Nova Duck · ท่าเรือผู้พันเป็ด",
            R.font.itim, R.drawable.wall_duck, R.drawable.thumb_duck, R.drawable.banner_duck, R.drawable.motif_duck,
            Color.parseColor("#FFF2D7"), Color.parseColor("#F6AC61"), Color.parseColor("#204751"),
            IconShape.BUOY,
        ),
        AppTheme(
            "flowers", "ดอกไม้", "สมุดพฤกษา · กล้วยไม้เก็บแห้ง",
            R.font.mali, R.drawable.wall_flowers, R.drawable.thumb_flowers, R.drawable.banner_flowers, R.drawable.motif_flowers,
            Color.parseColor("#FAF0E6"), Color.parseColor("#DEC3C1"), Color.parseColor("#753A51"),
            IconShape.FLOWER,
        ),
        AppTheme(
            "mountain", "วิวภูเขา", "ทางสันเขา · แผนที่เดินป่า",
            R.font.kanit_light, R.drawable.wall_mountain, R.drawable.thumb_mountain, R.drawable.banner_mountain, R.drawable.motif_mountain,
            Color.parseColor("#EEF0D3"), Color.parseColor("#A8BE98"), Color.parseColor("#294C47"),
            IconShape.TRAIL_SIGN,
        ),
        AppTheme(
            "sea", "วิวทะเล", "กัปตันเหมียว · การ์ตูนผจญทะเล",
            R.font.mitr, R.drawable.wall_sea, R.drawable.thumb_sea, R.drawable.banner_sea, R.drawable.motif_sea,
            Color.parseColor("#FFFBE0"), Color.parseColor("#F5D15C"), Color.parseColor("#1B293C"),
            IconShape.SPEECH,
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

    fun lastTheme(c: Context): String? = sp(c).getString("pending_theme", null)
}
