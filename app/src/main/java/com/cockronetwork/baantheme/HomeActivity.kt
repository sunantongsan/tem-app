package com.cockronetwork.baantheme

import android.app.ActivityOptions
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.DragEvent
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * "หน้าจอหลักบ้านธีม" — Baan Theme as the phone's home screen (a launcher).
 * Users see it as "แต่งทั้งหน้าจอ": every app icon follows the theme.
 *
 * Step 1: home pages (4x5), dock, app drawer with search, themed icons, drag to move.
 * An integrated clock and date sit above the app grid so no icon needs to move.
 */
class HomeActivity : AppCompatActivity() {
    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    private lateinit var root: FrameLayout
    private lateinit var clockSlot: FrameLayout
    private val changes = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "current_theme" || key == "icon_style") main.post {
            if (!isDestroyed && !isFinishing && ::pager.isInitialized) refreshTheme()
        }
    }
    private val smallScreen get() = resources.configuration.screenHeightDp < 690
    private lateinit var pager: RecyclerView
    private lateinit var dots: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var dropBar: LinearLayout
    private lateinit var drawer: FrameLayout
    private lateinit var drawerList: RecyclerView
    private lateinit var search: EditText
    private lateinit var leftEdge: View
    private lateinit var rightEdge: View
    private lateinit var previewCard: LinearLayout

    /** opened from the app while Baan Theme is not the phone's home screen yet: "try it, then ใช้เลย" */
    private var preview = false
    private var roleAskedAt = 0L

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var apps: Map<String, HomeApp> = emptyMap()
    private var sorted: List<HomeApp> = emptyList()
    private var data = HomeData(mutableListOf(arrayOfNulls(HomeData.CELLS)), arrayOfNulls(HomeData.DOCK))
    private var theme: AppTheme = Themes.byId(null)
    private var font: Typeface? = null
    private var currentPage = 0
    private var dragging = false
    private var loaded = false
    private var waitingForDrawer = false
    private var iconStyle = ""

    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }
    private val newPackages = mutableSetOf<String>()
    private val updateApps = Runnable {
        val added = newPackages.toSet()
        newPackages.clear()
        reload(added)
    }
    private fun changed(names: Array<out String>, added: Boolean = false) {
        if (isDestroyed || io.isShutdown) return
        if (added) newPackages.addAll(names)
        Icons.invalidate(names.toSet())
        main.removeCallbacks(updateApps)
        main.postDelayed(updateApps, 350)
    }
    private val appsChanged = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(arrayOf(packageName))
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed(arrayOf(packageName), true)
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed(arrayOf(packageName))
        override fun onPackagesAvailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = changed(p)
        override fun onPackagesUnavailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = changed(p)
    }

    // ------------------------------------------------------------------ start
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (HomeSafety.shouldStepAside(this)) {
            // crashed several times in a row: give the phone back its own home screen
            HomeSafety.openOtherHome(this)
            Toast.makeText(this, R.string.home_safe_mode, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        HomeSafety.visible = true
        WindowCompat.setDecorFitsSystemWindows(window, false)
        buildViews()
        Prefs.listen(this, changes)
        iconStyle = Prefs.iconStyle(this)
        applyTheme()
        data = HomeStore.load(this)
        // Existing users can open a dock app immediately, before the label scan ends.
        apps = data.dock.filterNotNull().mapNotNull { key ->
            ComponentName.unflattenFromString(key)?.let { HomeApp(it.packageName, it) }
        }.associateBy { it.key }
        buildDock()
        buildDots()
        reload()
        try { launcherApps?.registerCallback(appsChanged, main) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        Prefs.unlisten(this, changes)
        HomeSafety.visible = false
        try { launcherApps?.unregisterCallback(appsChanged) } catch (_: Exception) {}
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) Icons.trim()
    }

    override fun onResume() {
        super.onResume()
        if (!::previewCard.isInitialized) return
        preview = !HomeSafety.isDefaultHome(this)
        if (!preview) QuickTheme.take(this)
        previewCard.visibility = if (preview && !dragging) View.VISIBLE else View.GONE
        refreshTheme()
    }

    private fun refreshTheme() {
        val t = Themes.byId(Prefs.currentTheme(this))
        val style = Prefs.iconStyle(this)
        if (t != theme || style != iconStyle) {
            iconStyle = style
            theme = t
            applyTheme()
            refreshAll()
        }
    }

    /** the home button while already at home: close the drawer, go to the first page */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        waitingForDrawer = false
        if (drawer.visibility == View.VISIBLE) closeDrawer()
        pager.scrollToPosition(0)
        currentPage = 0
        buildDots()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer()
        else if (currentPage != 0) { pager.scrollToPosition(0); currentPage = 0; buildDots() }
        else if (preview) finish()
        // a real home screen has nowhere to go back to
    }

    // ------------------------------------------------------------------ "ใช้เลย"
    private fun buildPreviewCard() {
        previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(20), px(18), px(20), px(16))
            background = GradientDrawable().apply { cornerRadius = 26 * dp; setColor(Color.WHITE) }
            elevation = 12 * dp
            isClickable = true
            visibility = View.GONE
        }
        previewCard.addView(TextView(this).apply {
            setText(R.string.home_try_title)
            textSize = 19f
            setTextColor(0xFF1E1633.toInt())
            typeface = ResourcesCompat.getFont(this@HomeActivity, R.font.kanit_medium)
            gravity = Gravity.CENTER
        })
        previewCard.addView(TextView(this).apply {
            setText(R.string.home_try_sub)
            textSize = 14f
            setTextColor(0xFF6B6385.toInt())
            gravity = Gravity.CENTER
            setPadding(0, px(4), 0, px(12))
        })
        previewCard.addView(com.google.android.material.button.MaterialButton(this).apply {
            setText(R.string.home_try_go)
            textSize = 17f
            cornerRadius = px(24)
            setOnClickListener { makeDefault() }
        }, LinearLayout.LayoutParams(-1, px(54)))
        previewCard.addView(com.google.android.material.button.MaterialButton(this, null,
            com.google.android.material.R.attr.borderlessButtonStyle).apply {
            setText(R.string.home_try_later)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-1, -2))
        root.addView(previewCard, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(px(14), 0, px(14), px(14)) })
    }

    /** Android 10+: one small system question. Older phones / some Xiaomi: the phone's setting. */
    private fun makeDefault() {
        val rm = if (android.os.Build.VERSION.SDK_INT >= 29) getSystemService(android.app.role.RoleManager::class.java) else null
        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
            try {
                roleAskedAt = System.currentTimeMillis()
                @Suppress("DEPRECATION")
                startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), REQ_ROLE)
                return
            } catch (_: Exception) {}
        }
        viaSettings()
    }

    private fun viaSettings() {
        Toast.makeText(this, R.string.home_pick_hint, Toast.LENGTH_LONG).show()
        HomeSafety.chooseHome(this)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_ROLE) return
        when {
            HomeSafety.isDefaultHome(this) -> {
                preview = false
                previewCard.visibility = View.GONE
                Toast.makeText(this, R.string.home_done, Toast.LENGTH_LONG).show()
            }
            // came back at once without showing anything (some Xiaomi phones): use the setting instead
            System.currentTimeMillis() - roleAskedAt < 700 -> viaSettings()
        }
    }

    // ------------------------------------------------------------------ apps
    private fun reload(added: Set<String> = emptySet()) {
        if (io.isShutdown) return
        val app = applicationContext
        io.execute {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            val list = try { HomeApps.load(app) } catch (e: Exception) {
                CrashLog.record(app, "home apps", e)
                emptyList()
            }
            if (list.isEmpty() || Thread.currentThread().isInterrupted) return@execute
            val index = list.associateBy { it.key }
            val initial = if (!HomeStore.exists(app)) HomeStore.firstLayout(app, list) else null
            main.post {
                if (isDestroyed || isFinishing) return@post
                apps = index
                sorted = list
                val firstRun = initial != null && !loaded
                if (firstRun && initial != null) data = initial
                var dirty = data.removeMissing(index.keys) || firstRun
                if (added.isNotEmpty()) list.forEach { a ->
                    if (a.component.packageName in added && !data.contains(a.key)) {
                        data.addToFirstFree(a.key)
                        dirty = true
                    }
                }
                if (dirty) HomeStore.save(this, data)
                loaded = true
                filterDrawer(search.text.toString(), notify = false)
                refreshAll()
                if (waitingForDrawer) {
                    waitingForDrawer = false
                    if (hasWindowFocus()) openDrawer()
                }
            }
        }
    }

    private fun refreshAll() {
        if (!::pager.isInitialized) return
        pager.adapter?.notifyDataSetChanged()
        drawerList.adapter?.notifyDataSetChanged()
        buildDock()
        buildDots()
    }

    private fun launch(a: HomeApp, from: View) {
        try {
            val opts = ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width, from.height).toBundle()
            launcherApps?.startMainActivity(a.component, android.os.Process.myUserHandle(), null, opts)
                ?: startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(a.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), opts)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.app_missing, Toast.LENGTH_SHORT).show()
        }
    }

    private fun appInfo(key: String) {
        val a = apps[key] ?: return
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.component.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    // ------------------------------------------------------------------ views
    private fun buildViews() {
        root = FrameLayout(this)
        setContentView(root)

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(-1, -1))

        clockSlot = FrameLayout(this)
        val clockHeight = if (smallScreen) 72 else 108
        column.addView(clockSlot, LinearLayout.LayoutParams(-1, px(clockHeight)).apply {
            setMargins(px(16), if (smallScreen) 0 else px(12), px(16), 0)
        })

        pager = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false).apply {
                isItemPrefetchEnabled = false
            }
            setItemViewCacheSize(1)
            adapter = PageAdapter()
            overScrollMode = View.OVER_SCROLL_NEVER
            itemAnimator = null
        }
        PagerSnapHelper().attachToRecyclerView(pager)
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_IDLE) {
                    val p = (rv.layoutManager as LinearLayoutManager).findFirstCompletelyVisibleItemPosition()
                    if (p >= 0 && p != currentPage) { currentPage = p; buildDots() }
                }
            }
        })
        column.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = LinearLayout(this).apply { gravity = Gravity.CENTER }
        column.addView(dots, LinearLayout.LayoutParams(-1, px(18)))

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(px(6), px(5), px(6), px(5))
        }
        column.addView(dock, LinearLayout.LayoutParams(-1, -2).apply { setMargins(px(12), px(4), px(12), px(10)) })

        // drop targets shown while dragging an icon
        dropBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        dropBar.addView(dropTarget(R.string.home_remove) { info -> info.from?.let { data.clear(it) } }, LinearLayout.LayoutParams(0, -1, 1f))
        dropBar.addView(dropTarget(R.string.home_app_info) { info -> appInfo(info.key) }, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(dropBar, FrameLayout.LayoutParams(-1, px(64), Gravity.TOP))

        // edges: hold an icon here to go to the next / previous page
        leftEdge = edge(-1); rightEdge = edge(+1)
        root.addView(leftEdge, FrameLayout.LayoutParams(px(22), -1, Gravity.START))
        root.addView(rightEdge, FrameLayout.LayoutParams(px(22), -1, Gravity.END))

        buildDrawer()
        buildPreviewCard()

        // keep content clear of the status bar / navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            column.setPadding(0, bars.top, 0, bars.bottom)
            dropBar.setPadding(0, bars.top, 0, 0)
            (dropBar.layoutParams as FrameLayout.LayoutParams).height = px(64) + bars.top
            drawer.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        // long-press on empty space: home menu
        root.setOnLongClickListener { homeMenu(); true }
    }

    private fun applyTheme() {
        theme = Themes.byId(Prefs.currentTheme(this))
        font = try { ResourcesCompat.getFont(this, theme.font) } catch (_: Exception) { null }
        clockSlot.removeAllViews()
        clockSlot.addView(ThemeClock.create(this, theme), FrameLayout.LayoutParams(-1, -1))
        dock.background = ThemeClock.dock(this, theme)
        drawer.background = GradientDrawable().apply { setColor(withAlpha(theme.panel, 0xF2)) }
        search.background = GradientDrawable().apply {
            cornerRadius = 24 * dp
            setColor(withAlpha(theme.panelInk, 0x22))
        }
        search.setTextColor(theme.panelInk)
        search.setHintTextColor(withAlpha(theme.panelInk, 0x99))
        search.typeface = font
        dropBar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(theme.panel, 0xE6), withAlpha(theme.panel, 0x00)))
        for (i in 0 until dropBar.childCount) (dropBar.getChildAt(i) as TextView).apply {
            setTextColor(theme.panelInk); typeface = font
        }
    }

    private fun withAlpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    // ------------------------------------------------------------------ icon views
    private fun iconView(a: HomeApp, showLabel: Boolean = true, onLight: Boolean = false): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val img = ImageView(this).apply {
            Icons.bind(this, this@HomeActivity.theme, a, iconStyle)
            contentDescription = a.label
        }
        val side = px(when {
            !showLabel -> if (smallScreen) 46 else 54
            onLight -> 50
            smallScreen -> 40
            else -> 49
        })
        box.addView(img, LinearLayout.LayoutParams(side, side))
        if (showLabel) {
            box.addView(TextView(this).apply {
                text = a.label
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                typeface = font
                if (onLight) setTextColor(theme.panelInk)
                else { setTextColor(Color.WHITE); setShadowLayer(4 * dp, 0f, dp, 0xAA000000.toInt()) }
                setPadding(px(2), px(3), px(2), 0)
            }, LinearLayout.LayoutParams(-1, -2))
        }
        box.setOnClickListener { launch(a, img) }
        return box
    }

    /** a cell on a home page or in the dock: shows its app (if any) and accepts dropped icons */
    private fun cell(slot: Slot, showLabel: Boolean): FrameLayout {
        val f = FrameLayout(this)
        val key = data.get(slot)
        val a = key?.let { apps[it] }
        if (a != null) {
            val v = iconView(a, showLabel)
            v.setOnLongClickListener { if (loaded) startDrag(v, DragInfo(a.key, slot)); true }
            f.addView(v, FrameLayout.LayoutParams(-1, -1))
        } else {
            f.setOnLongClickListener { homeMenu(); true }
        }
        f.setOnDragListener { view, e ->
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    view.background = GradientDrawable().apply { cornerRadius = 18 * dp; setColor(0x33FFFFFF) }; true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> { view.background = null; true }
                DragEvent.ACTION_DROP -> {
                    view.background = null
                    (e.localState as? DragInfo)?.let { drop(it, slot) }
                    true
                }
                else -> true
            }
        }
        return f
    }

    private fun buildDock() {
        dock.removeAllViews()
        for (i in 0 until HomeData.DOCK) {
            dock.addView(cell(Slot.Dock(i), showLabel = false), LinearLayout.LayoutParams(0, px(if (smallScreen) 52 else 60), 1f))
        }
    }

    private fun buildDots() {
        dots.removeAllViews()
        val n = data.pages.size + 1
        if (n < 2) return
        val count = minOf(9, n)
        val start = (currentPage - count / 2).coerceIn(0, n - count)
        for (i in start until start + count) {
            dots.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i == currentPage) Color.WHITE else 0x77FFFFFF)
                }
            }, LinearLayout.LayoutParams(px(7), px(7)).apply { setMargins(px(4), 0, px(4), 0) })
        }
    }

    inner class PageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        // Position 0 has no stored slots. Saved pages keep their original indices.
        override fun getItemCount() = data.pages.size + 1
        override fun getItemViewType(position: Int) = if (position == 0) 0 else 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(-1, -1) // one page = the whole width
                setPadding(px(8), px(12), px(8), px(4))
            }
            return object : RecyclerView.ViewHolder(v) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, page: Int) {
            val col = h.itemView as LinearLayout
            col.removeAllViews()
            col.setOnLongClickListener { homeMenu(); true }
            if (page == 0) {
                col.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                col.addView(TextView(this@HomeActivity).apply {
                    text = getString(R.string.home_apps_button)
                    gravity = Gravity.CENTER
                    typeface = ResourcesCompat.getFont(context, R.font.kanit_medium)
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    setPadding(px(20), 0, px(20), 0)
                    background = GradientDrawable().apply {
                        cornerRadius = 25 * dp
                        setColor(0xA51A1924.toInt())
                        setStroke(px(1), 0x50FFFFFF)
                    }
                    setOnClickListener { openDrawer() }
                }, LinearLayout.LayoutParams(-2, px(44)))
                return
            }
            col.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x30101120, 0x64101120, 0x30101120)).apply { cornerRadius = 24 * dp }
            for (r in 0 until HomeData.ROWS) {
                val row = LinearLayout(this@HomeActivity).apply { orientation = LinearLayout.HORIZONTAL }
                for (c in 0 until HomeData.COLS) {
                    row.addView(cell(Slot.Page(page - 1, r * HomeData.COLS + c), showLabel = true), LinearLayout.LayoutParams(0, -1, 1f))
                }
                col.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
            }
        }
    }

    // ------------------------------------------------------------------ drawer
    private val drawerItems = ArrayList<HomeApp>()

    private fun buildDrawer() {
        drawer = FrameLayout(this).apply { visibility = View.GONE; isClickable = true }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        search = EditText(this).apply {
            setHint(R.string.home_search)
            textSize = 16f
            isSingleLine = true
            setPadding(px(18), px(10), px(18), px(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filterDrawer(s?.toString().orEmpty())
            })
            setOnEditorActionListener { _, _, _ -> drawerItems.firstOrNull()?.let { launch(it, this) }; true }
        }
        col.addView(search, LinearLayout.LayoutParams(-1, -2).apply { setMargins(px(16), px(12), px(16), px(8)) })
        drawerList = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@HomeActivity, HomeData.COLS)
            adapter = DrawerAdapter()
            itemAnimator = null
            clipToPadding = false
            setPadding(px(8), px(4), px(8), px(24))
        }
        col.addView(drawerList, LinearLayout.LayoutParams(-1, 0, 1f))
        drawer.addView(col, FrameLayout.LayoutParams(-1, -1))
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
    }

    private fun filterDrawer(q: String, notify: Boolean = true) {
        val s = q.trim().lowercase()
        drawerItems.clear()
        drawerItems.addAll(if (s.isEmpty()) sorted else sorted.filter { it.label.lowercase().contains(s) || it.component.packageName.contains(s) })
        if (notify) drawerList.adapter?.notifyDataSetChanged()
    }

    private fun openDrawer() {
        if (drawer.visibility == View.VISIBLE) return
        if (!loaded) { waitingForDrawer = true; return }
        drawer.visibility = View.VISIBLE
        drawer.bringToFront()
        drawer.animate().cancel()
        drawerList.scrollToPosition(0)
    }

    private fun closeDrawer() {
        if (drawer.visibility != View.VISIBLE) return
        hideKeyboard()
        drawer.visibility = View.GONE
        if (!search.text.isNullOrEmpty()) search.setText("")
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
    }

    inner class DrawerAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = drawerItems.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val f = FrameLayout(parent.context).apply { layoutParams = RecyclerView.LayoutParams(-1, px(96)) }
            return object : RecyclerView.ViewHolder(f) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
            val f = h.itemView as FrameLayout
            f.removeAllViews()
            val a = drawerItems[pos]
            val v = iconView(a, showLabel = true, onLight = true)
            v.setOnLongClickListener {
                // pick it up from the drawer and put it on the home screen
                hideKeyboard()
                startDrag(v, DragInfo(a.key, null))
                drawer.visibility = View.GONE
                search.setText("")
                true
            }
            f.addView(v, FrameLayout.LayoutParams(-1, -1))
        }
    }

    // ------------------------------------------------------------------ dragging
    private fun startDrag(v: View, info: DragInfo) {
        dragging = true
        // a spare empty page at the end, so an icon can be moved to a new page
        if (data.pages.last().any { it != null }) {
            data.pages.add(arrayOfNulls(HomeData.CELLS))
            pager.adapter?.notifyItemInserted(data.pages.size)
        }
        dropBar.visibility = View.VISIBLE
        previewCard.visibility = View.GONE
        (dropBar.getChildAt(0) as TextView).visibility = if (info.from != null) View.VISIBLE else View.GONE
        @Suppress("DEPRECATION")
        v.startDragAndDrop(ClipData.newPlainText("app", info.key), View.DragShadowBuilder(v), info, 0)
    }

    private fun endDrag() {
        if (!dragging) return
        dragging = false
        dropBar.visibility = View.GONE
        if (preview) previewCard.visibility = View.VISIBLE
        data.trimEmptyPages()
        currentPage = currentPage.coerceAtMost(data.pages.size)
        HomeStore.save(this, data)
        refreshAll()
    }

    private fun drop(info: DragInfo, to: Slot) {
        if (info.from == to) return
        data.move(info.key, info.from, to)
        // refresh after the drag system has finished with the views
        main.post { endDrag() }
    }

    private fun dropTarget(text: Int, onDrop: (DragInfo) -> Unit): TextView = TextView(this).apply {
        setText(text)
        textSize = 15f
        gravity = Gravity.CENTER
        setOnDragListener { v, e ->
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> { v.alpha = 0.55f; true }
                DragEvent.ACTION_DRAG_EXITED -> { v.alpha = 1f; true }
                DragEvent.ACTION_DROP -> {
                    v.alpha = 1f
                    (e.localState as? DragInfo)?.let(onDrop)
                    main.post { endDrag() }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    v.alpha = 1f
                    main.post { endDrag() } // dropped nowhere
                    true
                }
                else -> true
            }
        }
    }

    private fun edge(dir: Int): View = View(this).apply {
        var flip: Runnable? = null
        setOnDragListener { _, e ->
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    flip = object : Runnable {
                        override fun run() {
                            val next = (currentPage + dir).coerceIn(0, data.pages.size)
                            if (next != currentPage) {
                                currentPage = next
                                pager.smoothScrollToPosition(next)
                                buildDots()
                            }
                            main.postDelayed(this, 700)
                        }
                    }.also { main.postDelayed(it, 450) }
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED, DragEvent.ACTION_DROP -> {
                    flip?.let { main.removeCallbacks(it) }; flip = null; true
                }
                else -> true
            }
        }
    }

    // ------------------------------------------------------------------ gestures
    private val gestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (dragging || abs(vy) < 600 * dp || abs(vy) < abs(vx) * 1.4f) return false
                if (vy < 0 && drawer.visibility != View.VISIBLE) { openDrawer(); return true }
                // swipe down on the home screen: the notification panel, like the phone's own home screen
                if (vy > 0 && drawer.visibility != View.VISIBLE) { expandNotifications(); return true }
                if (vy > 0 && drawer.visibility == View.VISIBLE && !drawerList.canScrollVertically(-1)) { closeDrawer(); return true }
                return false
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::drawer.isInitialized) gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    @android.annotation.SuppressLint("WrongConstant")
    private fun expandNotifications() {
        try {
            val sb = getSystemService("statusbar") ?: return
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        } catch (_: Throwable) {}
    }

    private fun homeMenu() {
        if (dragging) return
        val items = arrayOf(
            getString(R.string.home_menu_themes),
            getString(R.string.home_menu_apps),
            getString(R.string.home_menu_other),
        )
        MaterialAlertDialogBuilder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, MainActivity::class.java))
                    1 -> openDrawer()
                    2 -> HomeSafety.chooseHome(this)
                }
            }
            .show()
    }
}

private const val REQ_ROLE = 7303

// ====================================================================== data

data class HomeApp(val label: String, val component: ComponentName) {
    val key: String get() = component.flattenToString()
}

sealed class Slot {
    data class Page(val page: Int, val cell: Int) : Slot()
    data class Dock(val cell: Int) : Slot()
}

data class DragInfo(val key: String, val from: Slot?)

class HomeData(val pages: MutableList<Array<String?>>, val dock: Array<String?>) {
    companion object {
        const val COLS = 4
        const val ROWS = 5
        const val CELLS = COLS * ROWS
        const val DOCK = 5
    }

    fun get(s: Slot): String? = when (s) {
        is Slot.Page -> pages.getOrNull(s.page)?.getOrNull(s.cell)
        is Slot.Dock -> dock.getOrNull(s.cell)
    }

    private fun set(s: Slot, v: String?) {
        when (s) {
            is Slot.Page -> { while (pages.size <= s.page) pages.add(arrayOfNulls(CELLS)); pages[s.page][s.cell] = v }
            is Slot.Dock -> dock[s.cell] = v
        }
    }

    fun clear(s: Slot) = set(s, null)

    fun contains(key: String) = dock.contains(key) || pages.any { it.contains(key) }

    /** move an icon; the icon already there swaps places (or, from the drawer, moves to a free cell) */
    fun move(key: String, from: Slot?, to: Slot) {
        val there = get(to)
        if (from != null) {
            set(from, there)
            set(to, key)
        } else {
            set(to, key)
            if (there != null && there != key) addToFirstFree(there)
        }
    }

    fun addToFirstFree(key: String) {
        for (p in pages) for (i in p.indices) if (p[i] == null) { p[i] = key; return }
        pages.add(arrayOfNulls<String>(CELLS).also { it[0] = key })
    }

    /** true when something was removed */
    fun removeMissing(installed: Set<String>): Boolean {
        var changed = false
        for (i in dock.indices) if (dock[i] != null && dock[i] !in installed) { dock[i] = null; changed = true }
        for (p in pages) for (i in p.indices) if (p[i] != null && p[i] !in installed) { p[i] = null; changed = true }
        return changed
    }

    fun trimEmptyPages() {
        // empty pages in the middle or at the end go away; always keep one page
        val kept = pages.filter { p -> p.any { it != null } }.toMutableList()
        if (kept.isEmpty()) kept.add(arrayOfNulls(CELLS))
        pages.clear(); pages.addAll(kept)
    }
}

object HomeStore {
    private fun sp(c: Context) = c.getSharedPreferences("baan_home", Context.MODE_PRIVATE)

    fun exists(c: Context) = sp(c).contains("layout")

    fun load(c: Context): HomeData {
        val empty = HomeData(mutableListOf(arrayOfNulls(HomeData.CELLS)), arrayOfNulls(HomeData.DOCK))
        val s = sp(c).getString("layout", null) ?: return empty
        return try {
            val o = JSONObject(s)
            fun arr(a: JSONArray, n: Int) = Array(n) { i -> if (i < a.length() && !a.isNull(i)) a.optString(i).ifBlank { null } else null }
            val pagesJ = o.getJSONArray("pages")
            val pages = MutableList(pagesJ.length()) { arr(pagesJ.getJSONArray(it), HomeData.CELLS) }
            if (pages.isEmpty()) pages.add(arrayOfNulls(HomeData.CELLS))
            HomeData(pages, arr(o.getJSONArray("dock"), HomeData.DOCK))
        } catch (e: Exception) { empty }
    }

    fun save(c: Context, d: HomeData) {
        fun arr(a: Array<String?>) = JSONArray().apply { a.forEach { put(it ?: JSONObject.NULL) } }
        val o = JSONObject()
            .put("pages", JSONArray().apply { d.pages.forEach { put(arr(it)) } })
            .put("dock", arr(d.dock))
        sp(c).edit().putString("layout", o.toString()).apply()
    }

    /** first time: phone / messages / browser / camera in the dock, popular apps on page 1 */
    fun firstLayout(c: Context, apps: List<HomeApp>): HomeData {
        val pm = c.packageManager
        fun default(i: Intent): String? = try {
            val r = pm.resolveActivity(i, 0)?.activityInfo ?: return null
            apps.firstOrNull { it.component.packageName == r.packageName }?.key
        } catch (_: Exception) { null }
        val dock = arrayOfNulls<String>(HomeData.DOCK)
        listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
            Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),
        ).mapNotNull { default(it) }.distinct().take(HomeData.DOCK).forEachIndexed { i, k -> dock[i] = k }
        val fav = AppList.FAVOURITES.flatMap { p -> apps.filter { it.component.packageName == p } }
        // fill the rest of the dock with popular apps
        val rest = (fav + apps).map { it.key }.distinct().filter { it !in dock }.iterator()
        for (i in dock.indices) if (dock[i] == null && rest.hasNext()) dock[i] = rest.next()
        val inDock = dock.filterNotNull().toSet()
        val page = arrayOfNulls<String>(HomeData.CELLS)
        val order = (fav + apps).map { it.key }.distinct().filter { it !in inDock }
        order.take(HomeData.CELLS - HomeData.COLS)
            .forEachIndexed { i, k -> page[HomeData.COLS + i] = k } // leave the top row free (for widgets)
        val d = HomeData(mutableListOf(page), dock)
        // like the phone's own home screen: Xiaomi / Oppo / Vivo / realme put every app on the home pages
        // (Samsung keeps most apps in the app drawer)
        if (!android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            order.drop(HomeData.CELLS - HomeData.COLS).forEach { d.addToFirstFree(it) }
        }
        return d
    }
}

object HomeApps {
    fun load(c: Context): List<HomeApp> {
        val la = c.getSystemService(LauncherApps::class.java)
        val list = try {
            la?.getActivityList(null, android.os.Process.myUserHandle())?.map { HomeApp(it.label.toString(), it.componentName) }
        } catch (_: Exception) { null }?.takeIf { it.isNotEmpty() } ?: AppList.load(c).map { HomeApp(it.label, it.component) }
        return list.filter { it.component.packageName != c.packageName || it.component.className == MainActivity::class.java.name }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
    }
}

/** Render on demand off the UI thread and cancel work for detached pages. */
object Icons {
    private const val LIMIT = 6 * 1024 * 1024
    private val cache = object : LruCache<String, Bitmap>(LIMIT) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val main = Handler(Looper.getMainLooper())
    private val render = Executors.newSingleThreadExecutor { task ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "HomeIcons")
    }

    fun invalidate(pkgs: Set<String>) {
        render.execute {
            cache.snapshot().keys.filter { it.substringBefore('/') in pkgs }.forEach { cache.remove(it) }
        }
    }

    fun trim() = cache.trimToSize(LIMIT / 3)

    fun bind(view: ImageView, theme: AppTheme, app: HomeApp, style: String) {
        val key = app.key + "|" + theme.id + "|" + style + "|" + theme.iconPlate + "|" +
            theme.icons[app.component.packageName]
        val context = view.context.applicationContext
        cache.get(key)?.let { view.setImageBitmap(it); return }
        val listener = object : View.OnAttachStateChangeListener {
            private var task: java.util.concurrent.Future<*>? = null
            override fun onViewDetachedFromWindow(v: View) {
                task?.cancel(false)
                task = null
                v.tag = null
            }
            override fun onViewAttachedToWindow(v: View) {
                val token = Any()
                v.tag = token
                task = render.submit {
                    val bitmap = cache.get(key) ?: runCatching {
                        val raw = context.packageManager.getActivityIcon(app.component)
                        IconMaker.make(context, theme, raw, app.component.packageName, style)
                            .also { cache.put(key, it) }
                    }.getOrNull()
                    main.post {
                        if (view.tag === token && view.isAttachedToWindow) {
                            if (bitmap != null) view.setImageBitmap(bitmap)
                            else view.setImageResource(android.R.drawable.sym_def_app_icon)
                            view.removeOnAttachStateChangeListener(this)
                        }
                    }
                }
            }
        }
        view.addOnAttachStateChangeListener(listener)
        if (view.isAttachedToWindow) listener.onViewAttachedToWindow(view)
    }
}

/**
 * If the home screen keeps crashing the phone becomes unusable, so after 2 crashes within
 * 2 minutes it steps aside and opens the phone's own home screen instead.
 */
object HomeSafety {
    @Volatile var visible = false
    private fun sp(c: Context) = c.getSharedPreferences("baan_home", Context.MODE_PRIVATE)

    /** called from the crash handler */
    fun onCrash(c: Context) {
        if (!visible) return
        val p = sp(c)
        val now = System.currentTimeMillis()
        val recent = p.getString("crashes", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < 120_000 }
        p.edit().putString("crashes", (recent + now).joinToString(",")).commit()
    }

    fun shouldStepAside(c: Context): Boolean {
        val now = System.currentTimeMillis()
        val recent = sp(c).getString("crashes", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < 120_000 }
        return recent.size >= 2
    }

    fun isDefaultHome(c: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val held = runCatching {
                c.getSystemService(android.app.role.RoleManager::class.java)
                    ?.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
            }.getOrNull()
            if (held == true) return true
        }
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            c.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName == c.packageName
        } catch (_: Exception) { false }
    }

    /** the phone's own home screen */
    fun openOtherHome(c: Context) {
        try {
            val pm = c.packageManager
            val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .filter { it.activityInfo.packageName != c.packageName && !it.activityInfo.name.contains("FallbackHome") }
            val pick = homes.firstOrNull { (it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 } ?: homes.firstOrNull()
            if (pick != null) {
                c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setClassName(pick.activityInfo.packageName, pick.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else chooseHome(c)
        } catch (_: Exception) { chooseHome(c) }
    }

    fun autoAsks(c: Context) = sp(c).getInt("auto_asks", 0)
    fun countAutoAsk(c: Context) = sp(c).edit().putInt("auto_asks", autoAsks(c) + 1).apply()

    /** show the home screen with the "ใช้เลย" card */
    fun openPreview(c: Context) {
        try { c.startActivity(Intent(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    /** the phone's "default home app" setting */
    fun chooseHome(c: Context) {
        val tries = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in tries) {
            try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
    }
}
