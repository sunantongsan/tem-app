package com.cockronetwork.baantheme

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextClock
import androidx.core.content.res.ResourcesCompat

/** Shared by the preview and the launcher. No pin or widget-host permission needed. */
object ThemeClock {
    fun create(c: Context, theme: AppTheme): LinearLayout {
        val density = c.resources.displayMetrics.density
        val face = ResourcesCompat.getFont(c, R.font.kanit_medium)
        val ink = when (theme.id) {
            "novaduck3d" -> 0xFF492403.toInt()
            "flowers" -> 0xFF602545.toInt()
            "talay", "duck" -> 0xFF002E48.toInt()
            "doi", "malai" -> 0xFF33233B.toInt()
            else -> Color.WHITE
        }
        fun label(format: String, size: Int) = TextClock(c).apply {
            format12Hour = if (format == "HH:mm") "h:mm a" else format
            format24Hour = format
            typeface = face
            setTextColor(ink)
            setShadowLayer(4 * density, 0f, density, if (ink == Color.WHITE) 0xCC000000.toInt() else 0x99FFFFFF.toInt())
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            setAutoSizeTextTypeUniformWithConfiguration(11, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(label("HH:mm", 68), LinearLayout.LayoutParams(-1, 0, 2.7f))
            addView(label("EEEE  d MMMM", 17), LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    fun dock(c: Context, theme: AppTheme): GradientDrawable {
        val density = c.resources.displayMetrics.density
        val base = theme.panel and 0x00ffffff
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(base or 0x88000000.toInt(), base or 0xC0000000.toInt())).apply {
            cornerRadius = 29 * density
            setStroke(maxOf(1, density.toInt()), 0x60FFFFFF)
        }
    }
}
