package com.cockronetwork.baantheme

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

data class LaunchApp(val label: String, val component: ComponentName, val icon: Drawable)

object AppList {
    private val FAVOURITES = listOf(
        "jp.naver.line.android", "com.facebook.katana", "com.google.android.youtube", "com.android.chrome",
        "com.google.android.dialer", "com.google.android.apps.messaging", "com.instagram.android",
        "com.google.android.gm", "com.google.android.apps.photos", "com.android.settings",
    )

    fun load(c: Context): List<LaunchApp> {
        val pm = c.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .map {
                LaunchApp(
                    it.loadLabel(pm).toString(),
                    ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                    it.loadIcon(pm),
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /** a few well-known apps for the preview row */
    fun sample(c: Context, n: Int): List<LaunchApp> {
        val all = load(c)
        val fav = FAVOURITES.mapNotNull { p -> all.firstOrNull { it.component.packageName == p } }
        return (fav + all).distinctBy { it.component }.take(n)
    }
}

class AppPickerActivity : AppCompatActivity() {
    private lateinit var theme: AppTheme
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var apps: List<LaunchApp> = emptyList()
    private val cache = HashMap<ComponentName, Bitmap>()
    private lateinit var adapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_picker)
        theme = Themes.byId(intent.getStringExtra(ThemeActivity.EXTRA_THEME))
        findViewById<View>(R.id.back).setOnClickListener { finish() }

        adapter = AppAdapter()
        findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = GridLayoutManager(this@AppPickerActivity, 4)
            adapter = this@AppPickerActivity.adapter
        }
        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })

        io.execute {
            val loaded = AppList.load(this)
            main.post {
                if (isDestroyed) return@post
                apps = loaded
                findViewById<TextView>(R.id.hint).setText(R.string.icons_hint)
                adapter.submit(apps)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    private fun filter(q: String) {
        val t = q.trim().lowercase()
        adapter.submit(if (t.isEmpty()) apps else apps.filter { it.label.lowercase().contains(t) })
    }

    private fun iconFor(app: LaunchApp): Bitmap = cache.getOrPut(app.component) { IconMaker.make(theme, app.icon) }

    private fun pin(app: LaunchApp) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(this, R.string.icon_manual, Toast.LENGTH_LONG).show()
            return
        }
        val launch = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val info = ShortcutInfoCompat.Builder(this, "t_${theme.id}_${app.component.flattenToShortString()}".take(200))
            .setShortLabel(app.label)
            .setIcon(IconCompat.createWithBitmap(iconFor(app)))
            .setIntent(launch)
            .build()
        ShortcutManagerCompat.requestPinShortcut(this, info, null)
    }

    inner class AppAdapter : RecyclerView.Adapter<AppAdapter.VH>() {
        private var items: List<LaunchApp> = emptyList()

        fun submit(list: List<LaunchApp>) {
            items = list
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val icon: ImageView = v.findViewById(R.id.icon)
            val label: TextView = v.findViewById(R.id.label)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val app = items[pos]
            h.icon.setImageBitmap(iconFor(app))
            h.label.text = app.label
            h.itemView.setOnClickListener { pin(app) }
        }
    }
}
