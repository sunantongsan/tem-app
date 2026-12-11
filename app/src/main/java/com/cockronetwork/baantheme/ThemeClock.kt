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
        fun dp(n: Int) = (n * density + 0.5f).toInt()
        val face = ResourcesCompat.getFont(c, theme.font)
        fun label(format: String, size: Int) = TextClock(c).apply {
            format12Hour = if (format == "HH:mm") "h:mm a" else format
            format24Hour = format
            typeface = face
            setTextColor(theme.panelInk)
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            setAutoSizeTextTypeUniformWithConfiguration(11, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dp(23).toFloat()
                setColor(Color.argb(225, Color.red(theme.panel), Color.green(theme.panel), Color.blue(theme.panel)))
                setStroke(dp(1), Color.argb(90, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent)))
            }
            addView(label("HH:mm", 33), LinearLayout.LayoutParams(0, -1, 1f))
            addView(android.view.View(c).apply { setBackgroundColor(theme.accent) },
                LinearLayout.LayoutParams(dp(2), dp(24)))
            addView(label("EEE d MMM", 19), LinearLayout.LayoutParams(0, -1, 1f))
        }
    }
}
