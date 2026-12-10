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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

data class LaunchApp(val label: String, val component: ComponentName, val icon: Drawable)

object AppList {
    val FAVOURITES = listOf(
        "jp.naver.line.android", "com.facebook.katana", "com.facebook.orca", "com.google.android.youtube",
        "com.android.chrome", "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.shopee.th", "com.lazada.android", "com.google.android.gm", "com.google.android.apps.photos",
        "com.google.android.apps.maps", "com.android.vending", "com.google.android.dialer", "com.android.contacts",
        "com.google.android.apps.messaging", "com.android.mms", "com.miui.gallery", "com.android.camera",
        "com.google.android.GoogleCamera", "com.android.settings", "com.android.deskclock", "com.android.calculator2",
    )

    fun load(c: Context): List<LaunchApp> {
        val pm = c.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .map { LaunchApp(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name), it.loadIcon(pm)) }
            .sortedBy { it.label.lowercase() }
    }

    /** well-known apps first, then the rest */
    fun popularFirst(all: List<LaunchApp>): List<LaunchApp> {
        val fav = FAVOURITES.flatMap { p -> all.filter { it.component.packageName == p } }
        return (fav + all).distinctBy { it.component }
    }

    @Volatile private var sampleCache: List<LaunchApp>? = null

    /**
     * A few well-known apps for previews. Fast: only the chosen apps' icons are loaded —
     * loading every app's icon (hundreds on some phones) froze the screen ("ไม่ตอบสนอง").
     */
    fun sample(c: Context, n: Int): List<LaunchApp> {
        sampleCache?.let { if (it.size >= n) return it.take(n) }
        val pm = c.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = pm.queryIntentActivities(main, 0).filter { it.activityInfo.packageName != c.packageName }
        val fav = FAVOURITES.mapNotNull { p -> infos.firstOrNull { it.activityInfo.packageName == p } }
        val picked = (fav + infos).distinctBy { it.activityInfo.packageName }.take(maxOf(n, 6))
        val out = picked.map {
            LaunchApp(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name), it.loadIcon(pm))
        }
        sampleCache = out
        return out.take(n)
    }
}

/** Pick apps → "ติดตั้ง (n)" places all their themed icons, one after another. */
class IconInstallActivity : AppCompatActivity() {
    companion object {
        const val RESULT_INSTALLED = "installed"
        const val EXTRA_FROM_SETUP = "from_setup"
    }

    private lateinit var theme: AppTheme
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var apps: List<LaunchApp> = emptyList()
    private val selected = LinkedHashSet<ComponentName>()
    /** apps that already have a themed icon — they are re-dressed in place, never added twice */
    private var already: Set<ComponentName> = emptySet()
    private val cache = HashMap<ComponentName, Bitmap>()
    private lateinit var adapter: AppAdapter
    private lateinit var installBtn: MaterialButton

    // install queue
    private var queue = ArrayDeque<LaunchApp>()
    private var installing = false
    private var paused = false
    private var done = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_icon_install)
        theme = Themes.byId(intent.getStringExtra(ThemeActivity.EXTRA_THEME))
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.title).text = getString(R.string.icons_title_theme, theme.name)
        installBtn = findViewById(R.id.btn_install)
        installBtn.setOnClickListener { startInstall() }
        findViewById<View>(R.id.btn_all).setOnClickListener { selected.addAll(adapter.items.map { it.component }); refresh() }
        findViewById<View>(R.id.btn_none).setOnClickListener { selected.clear(); refresh() }
        findViewById<View>(R.id.btn_two_icons).setOnClickListener { Help.twoIcons(this) }

        adapter = AppAdapter()
        findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = GridLayoutManager(this@IconInstallActivity, 4)
            adapter = this@IconInstallActivity.adapter
        }
        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val t = s?.toString().orEmpty().trim().lowercase()
                adapter.submit(if (t.isEmpty()) apps else apps.filter { it.label.lowercase().contains(t) })
            }
        })

        io.execute {
            val loaded = AppList.popularFirst(AppList.load(this))
            val placed = try { Shortcuts.pinnedTargets(this) } catch (e: Exception) { emptySet() }
            main.post {
                if (isDestroyed) return@post
                apps = loaded
                already = placed
                loaded.filter { it.component.packageName in AppList.FAVOURITES && it.component !in placed }
                    .take(12).forEach { selected.add(it.component) }
                findViewById<TextView>(R.id.hint).setText(R.string.icons_hint)
                adapter.submit(apps)
                refresh()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onPause() {
        super.onPause()
        paused = true
    }

    override fun onResume() {
        super.onResume()
        // the launcher's "add icon?" window closed → place the next one
        if (paused && installing) main.postDelayed({ next() }, 250)
        paused = false
    }

    private fun refresh() {
        installBtn.text = getString(R.string.install_n, selected.size)
        installBtn.isEnabled = selected.isNotEmpty() && !installing
        adapter.notifyItemRangeChanged(0, adapter.itemCount)
    }

    private fun iconFor(app: LaunchApp): Bitmap = cache.getOrPut(app.component) { IconMaker.make(this, theme, app.icon, app.component.packageName) }

    private fun startInstall() {
        val adding = selected.count { it !in already }
        if (adding > MANY && !confirmedMany) {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.many_title, adding))
                .setMessage(R.string.many_msg)
                .setPositiveButton(R.string.many_ok) { _, _ -> confirmedMany = true; startInstall() }
                .setNegativeButton(R.string.many_back, null)
                .show()
            return
        }
        confirmedMany = false
        if (!Shortcuts.supported(this)) {
            MaterialAlertDialogBuilder(this).setMessage(R.string.icon_manual).setPositiveButton(R.string.ok, null).show()
            return
        }
        ShortcutPermission.check(this) {
            // icons already on the home screen just change to this theme in place
            if (selected.any { it in already }) {
                val app = applicationContext
                io.execute { try { Shortcuts.retheme(app, theme) } catch (_: Exception) {} }
            }
            queue = ArrayDeque(apps.filter { it.component in selected && it.component !in already })
            done = 0
            installing = true
            refresh()
            next()
        }
    }

    private var step = 0
    private var confirmedMany = false
    private val MANY = 20

    private fun next() {
        if (!installing) return
        val app = queue.removeFirstOrNull()
        if (app == null) {
            finishInstall(); return
        }
        val mine = ++step
        if (Shortcuts.pin(this, app, theme)) done++
        installBtn.text = getString(R.string.installing_n, done, done + queue.size)
        // phones that add silently (Xiaomi with permission on) never pause us → keep going by timer
        main.postDelayed({ if (installing && !paused && step == mine) next() }, 900)
    }

    private fun finishInstall() {
        installing = false
        Prefs.setCurrentTheme(this, theme.id)
        refresh()
        setResult(RESULT_OK, Intent().putExtra(RESULT_INSTALLED, done))
        if (done > 0 && !intent.getBooleanExtra(EXTRA_FROM_SETUP, false)) {
            Ads.interstitial(this) { showDoneDialog() }
        } else showDoneDialog()
    }

    private fun showDoneDialog() {
        if (isFinishing || isDestroyed) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.icons_done_title)
            .setMessage(getString(R.string.icons_done_msg, done))
            .setPositiveButton(R.string.ok) { _, _ -> finish() }
            .setNeutralButton(R.string.two_icons_q) { _, _ -> Help.twoIcons(this) }
            .show()
    }

    inner class AppAdapter : RecyclerView.Adapter<AppAdapter.VH>() {
        var items: List<LaunchApp> = emptyList()
            private set

        fun submit(list: List<LaunchApp>) {
            items = list
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val icon: ImageView = v.findViewById(R.id.icon)
            val check: ImageView = v.findViewById(R.id.check)
            val label: TextView = v.findViewById(R.id.label)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val app = items[pos]
            h.icon.setImageBitmap(iconFor(app))
            h.label.text = if (app.component in already) getString(R.string.icon_have) else app.label
            val on = app.component in selected
            h.check.setImageResource(if (on) R.drawable.ic_check_on else R.drawable.ic_check_off)
            h.icon.alpha = if (on) 1f else 0.55f
            h.itemView.setOnClickListener {
                if (installing) return@setOnClickListener
                if (!selected.remove(app.component)) selected.add(app.component)
                refresh()
            }
        }
    }
}
