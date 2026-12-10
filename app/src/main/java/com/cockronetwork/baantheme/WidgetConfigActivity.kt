package com.cockronetwork.baantheme

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** Opens when a widget is dragged onto the home screen from the launcher's widget list. */
class WidgetConfigActivity : AppCompatActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }

        // Theme was already chosen inside the app ("เพิ่มวิดเจ็ต") moments ago → don't ask again.
        val pending = Prefs.pendingPin(this)
        if (pending != null && savedInstanceState == null && isFreshWidget()) {
            Prefs.clearPendingPin(this)
            apply(pending); return
        }

        setContentView(R.layout.activity_widget_config)
        findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = GridLayoutManager(this@WidgetConfigActivity, 2)
            adapter = ThemeAdapter { apply(it.id) }
        }
    }

    /** reconfiguring an existing widget should always show the picker */
    private fun isFreshWidget(): Boolean = Prefs.widgetTheme(this, widgetId) == null

    private fun apply(themeId: String) {
        Prefs.setWidgetTheme(this, widgetId, themeId)
        WidgetRenderer.update(this, widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
