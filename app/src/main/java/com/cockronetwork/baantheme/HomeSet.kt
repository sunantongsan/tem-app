package com.cockronetwork.baantheme

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.widget.RemoteViews
import android.widget.Toast

enum class HomeAction(val viewId: Int) {
    CLOCK(R.id.set_clock), DATE(R.id.set_date), DIAL(R.id.set_dial),
    MESSAGES(R.id.set_messages), CAMERA(R.id.set_camera), BROWSER(R.id.set_browser);

    fun intent(): Intent = when (this) {
        CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        DATE -> Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time").appendPath(System.currentTimeMillis().toString()).build())
        DIAL -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
        MESSAGES -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
        CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        BROWSER -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
    }
}

/** Resolve the user's preferred application at tap time, including after an app is removed. */
class HomeActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = HomeAction.values().firstOrNull { it.name == intent.action }
        if (action != null) {
            val fallbacks = when (action) {
                HomeAction.MESSAGES -> listOf(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))
                HomeAction.DATE -> listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
                else -> emptyList()
            }
            val opened = (listOf(action.intent()) + fallbacks).any { target ->
                try {
                    startActivity(target)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            if (!opened) Toast.makeText(this, R.string.set_no_app, Toast.LENGTH_LONG).show()
        }
        finish()
    }
}

class HomeSet : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, active(context)))
    }

    companion object {
        fun active(context: Context): String =
            context.getSharedPreferences("baan_theme", Context.MODE_PRIVATE).getString("home_set", null) ?: "duck"

        fun select(context: Context, theme: String) {
            context.getSharedPreferences("baan_theme", Context.MODE_PRIVATE).edit().putString("home_set", theme).apply()
        }

        fun views(context: Context, theme: String): RemoteViews {
            val layout = when (theme) {
                "vintage" -> R.layout.home_set_vintage
                "future" -> R.layout.home_set_future
                "flowers" -> R.layout.home_set_flowers
                "mountain" -> R.layout.home_set_mountain
                "sea" -> R.layout.home_set_sea
                else -> R.layout.home_set_duck
            }
            return RemoteViews(context.packageName, layout).apply {
                for (action in HomeAction.values()) {
                    val launch = Intent(context, HomeActionActivity::class.java).setAction(action.name)
                    val pending = PendingIntent.getActivity(context, action.ordinal, launch, PendingIntent.FLAG_IMMUTABLE)
                    setOnClickPendingIntent(action.viewId, pending)
                }
            }
        }

        fun refresh(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, HomeSet::class.java))
            if (ids.isEmpty()) return false
            manager.updateAppWidget(ids, views(context, active(context)))
            return true
        }

        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views(context, active(context))) }
            return manager.requestPinAppWidget(ComponentName(context, HomeSet::class.java), extras, null)
        }
    }
}
