package com.cockronetwork.baantheme

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

enum class WidgetKind(val label: Int, val size: Int) {
    CLOCK(R.string.widget_clock, R.string.size_small),
    CALENDAR(R.string.widget_calendar, R.string.size_small),
    VIEW(R.string.widget_view, R.string.size_medium),
    LARGE(R.string.widget_large, R.string.size_large),
}

object WidgetRenderer {

    fun layout(kind: WidgetKind, themeId: String): Int = when (kind) {
        WidgetKind.CLOCK -> when (themeId) {
            "vintage" -> R.layout.w_clock_vintage
            "future" -> R.layout.w_clock_future
            "flowers" -> R.layout.w_clock_flowers
            "mountain" -> R.layout.w_clock_mountain
            "sea" -> R.layout.w_clock_sea
            else -> R.layout.w_clock_duck
        }
        WidgetKind.CALENDAR -> when (themeId) {
            "vintage" -> R.layout.w_calendar_vintage
            "future" -> R.layout.w_calendar_future
            "flowers" -> R.layout.w_calendar_flowers
            "mountain" -> R.layout.w_calendar_mountain
            "sea" -> R.layout.w_calendar_sea
            else -> R.layout.w_calendar_duck
        }
        WidgetKind.VIEW -> when (themeId) {
            "vintage" -> R.layout.w_view_vintage
            "future" -> R.layout.w_view_future
            "flowers" -> R.layout.w_view_flowers
            "mountain" -> R.layout.w_view_mountain
            "sea" -> R.layout.w_view_sea
            else -> R.layout.w_view_duck
        }
        WidgetKind.LARGE -> when (themeId) {
            "vintage" -> R.layout.w_large_vintage
            "future" -> R.layout.w_large_future
            "flowers" -> R.layout.w_large_flowers
            "mountain" -> R.layout.w_large_mountain
            "sea" -> R.layout.w_large_sea
            else -> R.layout.w_large_duck
        }
    }

    fun providerClass(kind: WidgetKind): Class<*> = when (kind) {
        WidgetKind.CLOCK -> ClockWidget::class.java
        WidgetKind.CALENDAR -> CalendarWidget::class.java
        WidgetKind.VIEW -> ViewWidget::class.java
        WidgetKind.LARGE -> LargeWidget::class.java
    }

    /** every widget of ours that is on the home screen */
    fun allIds(c: Context): List<Pair<Int, WidgetKind>> {
        val mgr = AppWidgetManager.getInstance(c)
        return WidgetKind.values().flatMap { k ->
            mgr.getAppWidgetIds(ComponentName(c, providerClass(k))).map { it to k }
        }
    }

    /** switch every placed widget to [themeId]; returns how many changed */
    fun retheme(c: Context, themeId: String): Int {
        val ids = allIds(c)
        ids.forEach { (id, kind) ->
            Prefs.setWidgetTheme(c, id, themeId)
            update(c, id, kind)
        }
        return ids.size
    }

    fun kindOf(c: Context, widgetId: Int): WidgetKind? {
        val info = AppWidgetManager.getInstance(c).getAppWidgetInfo(widgetId) ?: return null
        return WidgetKind.values().firstOrNull { info.provider.className == providerClass(it).name }
    }

    fun build(c: Context, kind: WidgetKind, themeId: String, widgetId: Int = 0): RemoteViews {
        val rv = RemoteViews(c.packageName, layout(kind, themeId))
        if (widgetId != 0) {
            val open = Intent(c, ThemeActivity::class.java)
                .putExtra(ThemeActivity.EXTRA_THEME, themeId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                c, widgetId, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.root, pi)
        }
        return rv
    }

    fun update(c: Context, widgetId: Int, kind: WidgetKind? = kindOf(c, widgetId)) {
        kind ?: return
        val theme = Prefs.widgetTheme(c, widgetId) ?: Prefs.lastTheme(c) ?: "duck"
        AppWidgetManager.getInstance(c).updateAppWidget(widgetId, build(c, kind, theme, widgetId))
    }
}

abstract class ThemedWidget(private val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { WidgetRenderer.update(context, it, kind) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { Prefs.removeWidget(context, it) }
    }
}

class ClockWidget : ThemedWidget(WidgetKind.CLOCK)
class CalendarWidget : ThemedWidget(WidgetKind.CALENDAR)
class ViewWidget : ThemedWidget(WidgetKind.VIEW)
class LargeWidget : ThemedWidget(WidgetKind.LARGE)

/** Called back by the launcher after the user accepts "add widget" from inside the app. */
class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val theme = intent.getStringExtra(ThemeActivity.EXTRA_THEME) ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        Prefs.setWidgetTheme(context, id, theme)
        WidgetRenderer.update(context, id)
    }

    companion object {
        fun requestPin(c: Context, kind: WidgetKind, themeId: String): Boolean {
            val mgr = AppWidgetManager.getInstance(c)
            if (!mgr.isRequestPinAppWidgetSupported) return false
            Prefs.setPendingPin(c, themeId)
            val cb = Intent(c, WidgetPinnedReceiver::class.java).putExtra(ThemeActivity.EXTRA_THEME, themeId)
            val pi = PendingIntent.getBroadcast(
                c, kind.ordinal * 10 + Themes.all.indexOfFirst { it.id == themeId }, cb,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, WidgetRenderer.build(c, kind, themeId))
            }
            return mgr.requestPinAppWidget(ComponentName(c, WidgetRenderer.providerClass(kind)), extras, pi)
        }
    }
}
