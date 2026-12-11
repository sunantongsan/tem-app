package com.cockronetwork.baantheme

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : AppCompatActivity() {
    private val backup = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Wallpapers.saveBackup(this, uri)
    }
    private lateinit var page: FrameLayout
    private lateinit var header: TextView
    private var tab = R.id.tab_themes
    private lateinit var gallerySize: ImageView
    private lateinit var themeCount: TextView
    private val galleryPrefs by lazy { getSharedPreferences("gallery", MODE_PRIVATE) }
    private var large = false
    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        page = findViewById(R.id.page)
        header = findViewById(R.id.header)
        themeCount = findViewById(R.id.theme_count)
        gallerySize = findViewById(R.id.gallery_size)
        large = galleryPrefs.getBoolean("large", false)
        gallerySize.setOnClickListener {
            large = !large
            galleryPrefs.edit().putBoolean("large", large).apply()
            show(R.id.tab_themes)
        }
        val nav = findViewById<BottomNavigationView>(R.id.nav)
        nav.setOnItemSelectedListener { show(it.itemId); true }
        tab = savedInstanceState?.getInt("tab") ?: R.id.tab_themes
        nav.selectedItemId = tab
        if (page.childCount == 0) show(tab)

        Ads.init(this)
        Ads.banner(this, findViewById(R.id.ad_banner))
        if (savedInstanceState == null) Ads.appOpen(this)

        if (savedInstanceState == null) showLastCrash()

        // icons placed by older versions get redrawn once in the new adaptive style (no white box)
        if (Prefs.iconFormat(this) < 2) {
            val app = applicationContext
            Thread {
                try { Shortcuts.refreshAll(app) } catch (e: Throwable) { CrashLog.record(app, "icon refresh", e) }
                Prefs.setIconFormat(app, 2)
            }.start()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        if (tab == R.id.tab_settings) show(tab)
        if (tab == R.id.tab_themes) refreshGallery()
        try { Battery.updateAll(this) } catch (_: Exception) {}
        // new themes / pictures from the content patch (no app update needed):
        // checked every time the app comes to the front (at most once per 10 minutes)
        ContentPatch.sync(this) {
            if (!isDestroyed) {
                if (tab == R.id.tab_themes) refreshGallery() else show(tab)
            }
        }
    }

    private fun showLastCrash() {
        val report = CrashLog.take(this) ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.crash_title)
            .setMessage(R.string.crash_msg)
            .setPositiveButton(R.string.crash_send) { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "บ้านธีม crash")
                    .putExtra(Intent.EXTRA_TEXT, report)
                startActivity(Intent.createChooser(send, getString(R.string.crash_send)))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun show(id: Int) {
        tab = id
        val controls = if (id == R.id.tab_themes) View.VISIBLE else View.GONE
        themeCount.visibility = controls
        gallerySize.visibility = controls
        page.removeAllViews()
        when (id) {
            R.id.tab_widgets -> { header.setText(R.string.tab_widgets); page.addView(widgetsPage()) }
            R.id.tab_settings -> { header.setText(R.string.tab_settings); page.addView(settingsPage()) }
            else -> { header.setText(R.string.app_name); page.addView(themesPage()) }
        }
    }

    private fun openTheme(t: AppTheme) =
        startActivity(Intent(this, ThemeActivity::class.java).putExtra(ThemeActivity.EXTRA_THEME, t.id))

    // ---------------------------------------------------------------- ธีม
    private fun refreshGallery() {
        val rv = page.getChildAt(0) as? RecyclerView ?: return
        val adapter = rv.adapter as? ThemeAdapter ?: return
        adapter.update(Themes.gallery, Prefs.backgroundTheme(this), Prefs.iconStyle(this))
        themeCount.text = getString(R.string.gallery_count, adapter.itemCount)
    }

    private fun themesPage(): View {
        val columns = if (large) 2 else 3
        val cards = ThemeAdapter(Themes.gallery, Prefs.backgroundTheme(this), Prefs.iconStyle(this), large) {
            openTheme(it)
        }
        gallerySize.setImageResource(if (large) R.drawable.ic_apps else R.drawable.ic_gallery_large)
        gallerySize.setContentDescription(getString(if (large) R.string.gallery_compact else R.string.gallery_enlarge))
        themeCount.text = getString(R.string.gallery_count, cards.itemCount)
        return RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, columns)
            setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), (4 * dp).toInt())
            clipToPadding = false
            itemAnimator = null
            adapter = cards
            // Measure the space remaining after system bars, banner and navigation.
            addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                val cell = (view.width - paddingLeft - paddingRight) / columns
                val room = (view.height - paddingTop - paddingBottom) / 5
                val margin = 2 * (3 * dp + 0.5f).toInt()
                val target = if (columns == 2) (cell * 1.56f).toInt()
                    else room.coerceIn((90 * dp).toInt(), maxOf((90 * dp).toInt(), (cell * 1.55f).toInt()))
                cards.resize(target - margin)
            }
        }
    }

    // ---------------------------------------------------------------- วิดเจ็ต
    private fun sectionTitle(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 18f
            typeface = ResourcesCompat.getFont(this@MainActivity, R.font.kanit_medium)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink))
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (6 * dp).toInt())
        })
    }

    private fun widgetsPage(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, (16 * dp).toInt()) }
        WidgetKind.values().forEach { kind ->
            sectionTitle(col, "${getString(kind.label)} · ${getString(kind.size)}")
            val row = LinearLayout(this).apply { setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0) }
            val (w, h) = when (kind) {
                WidgetKind.CLOCK, WidgetKind.CALENDAR, WidgetKind.BATTERY -> 150 to 150
                WidgetKind.VIEW -> 300 to 140
                WidgetKind.LARGE -> 280 to 210
            }
            Themes.all.forEachIndexed { ti, t ->
                val box = FrameLayout(this)
                // build previews a few at a time so the screen never freezes
                buildQueue += {
                try {
                    val v = WidgetRenderer.build(this, kind, t.id).apply(applicationContext, box)
                    box.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                } catch (e: Throwable) {
                    // one bad preview must not close the app; keep the details for the developer
                    CrashLog.record(this, "widget preview ${kind.name} ${t.id}", e)
                    box.setBackgroundResource(R.drawable.bg_chip)
                }
                }
                // a clickable cover so taps don't go to the widget's own views
                val cover = View(this).apply {
                    isClickable = true
                    background = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.list_selector_background)
                    setOnClickListener { addWidget(kind, t) }
                }
                box.addView(cover, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
                item.addView(box, LinearLayout.LayoutParams((w * dp).toInt(), (h * dp).toInt()))
                item.addView(TextView(this).apply {
                    text = t.name; textSize = 12f; gravity = Gravity.CENTER
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink_soft))
                    setPadding(0, (4 * dp).toInt(), 0, 0)
                })
                row.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = (6 * dp).toInt(); marginEnd = (6 * dp).toInt()
                })
            }
            col.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        }
        runQueue(col)
        return ScrollView(this).apply { addView(col) }
    }

    private val buildQueue = ArrayList<() -> Unit>()

    private fun runQueue(owner: View) {
        val jobs = ArrayList(buildQueue); buildQueue.clear()
        var i = 0
        fun step() {
            if (isDestroyed || owner.parent == null && i > 0) return
            val end = minOf(i + 3, jobs.size)
            while (i < end) jobs[i++]()
            if (i < jobs.size) owner.postDelayed({ step() }, 16)
        }
        owner.post { step() }
    }

    private fun addWidget(kind: WidgetKind, t: AppTheme) {
        ShortcutPermission.check(this) {
            if (WidgetPinnedReceiver.requestPin(this, kind, t.id)) {
                Toast.makeText(this, R.string.widget_sent, Toast.LENGTH_LONG).show()
            } else {
                Prefs.setPendingPin(this, t.id)
                MaterialAlertDialogBuilder(this).setMessage(R.string.widget_manual).setPositiveButton(R.string.ok, null).show()
            }
        }
    }

    // ---------------------------------------------------------------- ไอคอน
    private fun iconsPage(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (4 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
        }
        val sample = AppList.sample(this, 5)
        Themes.all.forEach { t ->
            val card = LayoutInflater.from(this).inflate(R.layout.item_iconset, col, false)
            card.findViewById<TextView>(R.id.name).apply {
                text = t.name; typeface = ResourcesCompat.getFont(this@MainActivity, t.font)
            }
            t.banner.into(card.findViewById(R.id.bg), 900)
            val row = card.findViewById<LinearLayout>(R.id.icons)
            sample.forEach { app ->
                row.addView(ImageView(this).apply { setImageBitmap(IconMaker.make(this@MainActivity, t, app.icon, app.component.packageName)) },
                    LinearLayout.LayoutParams(0, (52 * dp).toInt(), 1f))
            }
            val go = {
                startActivity(Intent(this, IconInstallActivity::class.java).putExtra(ThemeActivity.EXTRA_THEME, t.id))
            }
            card.findViewById<MaterialButton>(R.id.btn).setOnClickListener { go() }
            card.setOnClickListener { go() }
            col.addView(card)
        }
        return ScrollView(this).apply { addView(col) }
    }

    // ---------------------------------------------------------------- ตั้งค่า
    private fun settingsPage(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (4 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
        }
        fun row(icon: Int, title: Int, sub: Int, onClick: () -> Unit) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_setting, col, false)
            v.findViewById<ImageView>(R.id.icon).setImageResource(icon)
            v.findViewById<TextView>(R.id.title).setText(title)
            v.findViewById<TextView>(R.id.sub).setText(sub)
            v.setOnClickListener { onClick() }
            col.addView(v)
        }
        val isHome = HomeSafety.isDefaultHome(this)
        row(R.drawable.ic_apps, if (isHome) R.string.home_row_on else R.string.home_row,
            if (isHome) R.string.home_row_on_sub else R.string.home_row_sub) { askHome(isHome) }
        row(R.drawable.ic_widget, R.string.perm_title, R.string.perm_row_sub) { ShortcutPermission.check(this, force = true) {} }
        row(R.drawable.ic_wall, R.string.backup_pick, R.string.quick_backup) {
            backup.launch(androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        row(R.drawable.ic_restore, R.string.restore_title, R.string.restore_row_sub) { Help.restore(this) }
        row(R.drawable.ic_palette, R.string.check_new, R.string.check_new_sub) {
            Toast.makeText(this, R.string.checking, Toast.LENGTH_SHORT).show()
            ContentPatch.sync(this, force = true) {
                Toast.makeText(this, R.string.new_themes_arrived, Toast.LENGTH_LONG).show()
                if (!isDestroyed && tab == R.id.tab_themes) refreshGallery()
            }
        }
        row(R.drawable.ic_wall, R.string.about, R.string.about_sub) {}
        return ScrollView(this).apply { addView(col) }
    }
}

/** turn "แต่งทั้งหน้าจอ" on (show it with the "ใช้เลย" card) or off */
private fun MainActivity.askHome(isHome: Boolean) {
    if (!isHome) { HomeSafety.openPreview(this); return }
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.home_intro_title)
        .setMessage(R.string.home_off_msg)
        .setPositiveButton(R.string.home_intro_go) { _, _ -> HomeSafety.chooseHome(this) }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

/** Bind a single catalog snapshot even if a background update arrives mid-scroll. */
class ThemeAdapter(
    private var items: List<AppTheme> = Themes.gallery,
    private var current: String? = null,
    private var style: String = "",
    private val large: Boolean = true,
    private val onPick: (AppTheme) -> Unit
) : RecyclerView.Adapter<ThemeAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val frame: View = v.findViewById(R.id.frame)
        val thumb: ImageView = v.findViewById(R.id.thumb)
        val name: TextView = v.findViewById(R.id.name)
        val using: TextView = v.findViewById(R.id.using)
        val icons: LinearLayout = v.findViewById(R.id.icons)
    }

    private var heightPx = 0
    private val iconCache = HashMap<String, List<android.graphics.Bitmap>>()

    fun resize(height: Int) {
        if (height <= 0 || heightPx == height) return
        heightPx = height
        notifyItemRangeChanged(0, itemCount, "size")
    }

    fun update(next: List<AppTheme>, active: String?, iconStyle: String) {
        if (items == next && current == active && style == iconStyle) return
        if (items != next || style != iconStyle) iconCache.clear()
        items = next
        current = active
        style = iconStyle
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_theme, parent, false)
        val h = VH(v)
        if (large) {
            val width = parent.measuredWidth - parent.paddingLeft - parent.paddingRight
            if (width > 0) h.frame.layoutParams.height = (width * 0.75f).toInt()
            h.name.textSize = 18f
            v.findViewById<View>(R.id.gallery_shade).layoutParams.height =
                (v.resources.displayMetrics.density * 98).toInt()
        }
        return h
    }

    private fun applyHeight(h: VH) {
        if (heightPx > 0 && h.frame.layoutParams.height != heightPx) {
            h.frame.layoutParams = h.frame.layoutParams.apply { height = heightPx }
        }
    }

    override fun onBindViewHolder(h: VH, pos: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == "size" }) applyHeight(h)
        else onBindViewHolder(h, pos)
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        applyHeight(h)
        val t = items[pos]
        val c = h.itemView.context
        h.name.text = t.name
        h.using.visibility = if (t.id == current) View.VISIBLE else View.GONE
        h.itemView.setOnClickListener { onPick(t) }
        h.thumb.setBackgroundColor(t.panel)
        if (h.thumb.tag != t.thumb) {
            h.thumb.tag = t.thumb
            h.thumb.setImageDrawable(null)
            val photo = t.thumb
            val app = c.applicationContext
            val size = if (large) 640 else 380
            val cacheKey = "$photo/$size"
            val ready = photos.get(cacheKey)
            if (ready != null) h.thumb.setImageBitmap(ready)
            else workers.execute {
                val bmp = photos.get(cacheKey) ?: photo.bitmap(app, size)?.also { photos.put(cacheKey, it) }
                main.post { if (h.thumb.tag == photo) h.thumb.setImageBitmap(bmp) }
            }
        }
        if (!large) return
        val bmps = iconCache.getOrPut(t.id) {
            try {
                AppList.sample(c, 4).take(4).map { IconMaker.make(c, t, it.icon, it.component.packageName) }
            } catch (e: Exception) { emptyList() }
        }
        h.icons.visibility = if (bmps.isEmpty()) View.GONE else View.VISIBLE
        h.icons.removeAllViews()
        bmps.forEach { b ->
            h.icons.addView(ImageView(c).apply { setImageBitmap(b) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    companion object {
        private val workers = java.util.concurrent.Executors.newFixedThreadPool(2)
        private val main = android.os.Handler(android.os.Looper.getMainLooper())
        private val photos = object : android.util.LruCache<String, android.graphics.Bitmap>(12 * 1024) {
            override fun sizeOf(key: String, value: android.graphics.Bitmap) = maxOf(1, value.byteCount / 1024)
        }
    }
}
