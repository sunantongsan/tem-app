package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.widget.ImageView
import android.widget.RemoteViews

/** A picture: either built into the app, or a file that came with a content patch. */
sealed class Img {
    data class Res(val id: Int) : Img()
    data class Asset(val path: String) : Img()
    data class File(val path: String) : Img()

    /** decoded so that its longest side is about [maxSide] px */
    fun bitmap(c: Context, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decode(c, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        decode(c, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Throwable) { null }

    private fun decode(c: Context, o: BitmapFactory.Options): Bitmap? = when (this) {
        is Res -> BitmapFactory.decodeResource(c.resources, id, o)
        is Asset -> c.assets.open(path).use { BitmapFactory.decodeStream(it, null, o) }
        is File -> BitmapFactory.decodeFile(path, o)
    }

    fun into(v: ImageView, maxSide: Int = 1080) {
        when (this) {
            is Res -> v.setImageResource(id)
            is Asset, is File -> v.setImageBitmap(bitmap(v.context, maxSide))
        }
    }

    /** put this picture into a home-screen widget view */
    fun into(c: Context, rv: RemoteViews, viewId: Int, maxSide: Int) {
        when (this) {
            is Res -> rv.setImageViewResource(viewId, id)
            is Asset, is File -> bitmap(c, maxSide)?.let { rv.setImageViewBitmap(viewId, it) }
        }
    }
}

data class AppTheme(
    val id: String,
    val name: String,
    val desc: String,
    /** one of the bundled fonts: charm_bold, chakra_petch, itim, mali, kanit_light, mitr */
    val fontKey: String,
    val wall: Img,
    val thumb: Img,
    val banner: Img,
    val motif: Img,
    val iconPlate: Img,
    val almanac: Img,
    val vignette: Img,
    val scene: Img,
    val ink: Int,
    val calendarInk: Int,
    val panel: Int,
    val accent: Int,
    val iconInk: Int,
    /** main colour Android should use for the keyboard / system colours (null = take it from the picture) */
    val seedColor: Int? = null,
    /** text on the plain widget panel (left half of the wide widget) */
    val panelInk: Int = Color.WHITE,
    /** rounded widget background of a built-in theme; patch themes use [panel] instead */
    val widgetBg: Int? = null,
    /** came from a content patch (not built into the app) */
    val fromPatch: Boolean = false,
    /** hand-drawn icons from a content patch: package name → picture (replaces the whole icon) */
    val icons: Map<String, Img> = emptyMap(),
) {
    val font: Int get() = Fonts.res(fontKey)
}

object Fonts {
    fun res(key: String): Int = when (key) {
        "charm_bold" -> R.font.charm_bold
        "chakra_petch" -> R.font.chakra_petch
        "mali" -> R.font.mali
        "kanit_light" -> R.font.kanit_light
        "mitr" -> R.font.mitr
        else -> R.font.itim
    }
}

object Themes {
    private fun c(hex: String) = Color.parseColor(hex)

    private fun builtIn(
        id: String, name: String, desc: String, font: String,
        wall: Int, thumb: Int, banner: Int, motif: Int, plate: Int, almanac: Int, vignette: Int, scene: Int,
        ink: String, calendarInk: String, panel: String, accent: String, iconInk: String, bg: Int,
        panelInk: String = "#FFFFFF",
        seed: String? = null,
    ) = AppTheme(
        id, name, desc, font,
        Img.Res(wall), Img.Res(thumb), Img.Res(banner), Img.Res(motif), Img.Res(plate),
        Img.Res(almanac), Img.Res(vignette), Img.Res(scene),
        c(ink), c(calendarInk), c(panel), c(accent), c(iconInk), seed?.let { c(it) }, c(panelInk), bg,
    )

    val builtIns = listOf(
        builtIn("vintage", "ย้อนยุค", "กระดาษเก่า แผนที่โบราณ เข็มทิศ", "charm_bold",
            R.drawable.wall_vintage, R.drawable.thumb_vintage, R.drawable.banner_vintage, R.drawable.motif_vintage,
            R.drawable.plate_vintage, R.drawable.almanac_vintage, R.drawable.vignette_vintage, R.drawable.scene_vintage,
            "#FFF1D3", "#4B2B1B", "#42291E", "#F5D399", "#FFF1D3", R.drawable.wbg_vintage),
        builtIn("future", "อนาคต", "แสงนีออน ตารางดิจิทัล โลกไซเบอร์", "chakra_petch",
            R.drawable.wall_future, R.drawable.thumb_future, R.drawable.banner_future, R.drawable.motif_future,
            R.drawable.plate_future, R.drawable.almanac_future, R.drawable.vignette_future, R.drawable.scene_future,
            "#CFFFFF", "#EBFFFF", "#151731", "#70F3F2", "#99F9FF", R.drawable.wbg_future),
        builtIn("duck", "เป็ดเป็ด", "ฝูงเป็ดจาก Duck War สงคราม เป็ด เป็ด", "itim",
            R.drawable.wall_duck, R.drawable.thumb_duck, R.drawable.banner_duck, R.drawable.motif_duck,
            R.drawable.plate_duck, R.drawable.almanac_duck, R.drawable.vignette_duck, R.drawable.scene_duck,
            "#372610", "#442A1E", "#FFC928", "#A0430A", "#553019", R.drawable.wbg_duck, panelInk = "#3B2A12", seed = "#FCC920"),
        builtIn("flowers", "ดอกไม้", "ดอกไม้หวาน ๆ โทนชมพูพาสเทล", "mali",
            R.drawable.wall_flowers, R.drawable.thumb_flowers, R.drawable.banner_flowers, R.drawable.motif_flowers,
            R.drawable.plate_flowers, R.drawable.almanac_flowers, R.drawable.vignette_flowers, R.drawable.scene_flowers,
            "#642744", "#5B2941", "#643447", "#FFDFE3", "#73314F", R.drawable.wbg_flowers),
        builtIn("mountain", "วิวภูเขา", "ทิวเขายามเช้า หมอกบาง ๆ", "kanit_light",
            R.drawable.wall_mountain, R.drawable.thumb_mountain, R.drawable.banner_mountain, R.drawable.motif_mountain,
            R.drawable.plate_mountain, R.drawable.almanac_mountain, R.drawable.vignette_mountain, R.drawable.scene_mountain,
            "#FFF4CF", "#183C38", "#1C403E", "#D6E8B8", "#FCEDC0", R.drawable.wbg_mountain),
        builtIn("sea", "วิวทะเล", "พระอาทิตย์ตกริมทะเล ต้นมะพร้าว", "mitr",
            R.drawable.wall_sea, R.drawable.thumb_sea, R.drawable.banner_sea, R.drawable.motif_sea,
            R.drawable.plate_sea, R.drawable.almanac_sea, R.drawable.vignette_sea, R.drawable.scene_sea,
            "#093C44", "#103E44", "#0F4A54", "#CBEDE4", "#093F49", R.drawable.wbg_sea),
    )

    /** themes from the content patch; a patch theme with a built-in id replaces that theme */
    @Volatile
    var patch: List<AppTheme> = emptyList()

    val all: List<AppTheme>
        get() {
            val p = patch
            if (p.isEmpty()) return builtIns
            val byId = p.associateBy { it.id }
            return builtIns.map { b -> byId[b.id]?.copy(widgetBg = b.widgetBg) ?: b } + p.filter { x -> builtIns.none { it.id == x.id } }
        }

    // New arrivals lead the gallery, while keeping the original theme IDs stable.
    val gallery: List<AppTheme>
        get() {
            val firstCollection = listOf(
                "novaduck3d", "snow3d", "lotus", "talay", "flowers", "wat",
                "doi", "thong", "malai", "thungna", "future", "duck",
                "mountain", "vintage", "sea"
            )
            val byId = all.associateBy { it.id }
            val arrivals = byId.values.filter { it.id !in firstCollection }.asReversed()
            return arrivals + firstCollection.mapNotNull { byId[it] }
        }

    fun byId(id: String?): AppTheme = all.firstOrNull { it.id == id } ?: all.first { it.id == "duck" }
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

    fun quickHomeOnly(c: Context) = sp(c).contains("background_theme")
    fun backgroundTheme(c: Context): String? = sp(c).getString("background_theme", null) ?: currentTheme(c)
    fun setBackgroundTheme(c: Context, id: String?) = sp(c).edit().putString("background_theme", id).apply()

    const val LIVE_THEME = "live_theme"
    /** theme shown by the live wallpaper */
    fun liveTheme(c: Context): String? = sp(c).getString(LIVE_THEME, null)
    fun setLiveTheme(c: Context, id: String) = sp(c).edit().putString(LIVE_THEME, id).apply()
    fun listen(c: Context, l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) = sp(c).registerOnSharedPreferenceChangeListener(l)
    fun unlisten(c: Context, l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) = sp(c).unregisterOnSharedPreferenceChangeListener(l)

    fun iconFormat(c: Context) = sp(c).getInt("icon_format", 1)
    fun setIconFormat(c: Context, v: Int) = sp(c).edit().putInt("icon_format", v).apply()

    fun shortcutPermissionSeen(c: Context) = sp(c).getBoolean("perm_seen", false)
    fun setShortcutPermissionSeen(c: Context) = sp(c).edit().putBoolean("perm_seen", true).apply()

    /** how app icons are drawn: "tint" = the app's symbol in the theme colour (like big theme apps), "frame" = the app's own icon on the theme frame */
    fun iconStyle(c: Context): String = sp(c).getString("icon_style", "frame") ?: "frame"
    fun setIconStyle(c: Context, v: String) = sp(c).edit().putString("icon_style", v).apply()

    fun backupAsked(c: Context) = sp(c).getBoolean("backup_asked", false)
    fun setBackupAsked(c: Context) = sp(c).edit().putBoolean("backup_asked", true).apply()
}
