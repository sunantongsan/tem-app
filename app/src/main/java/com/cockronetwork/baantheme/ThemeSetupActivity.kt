package com.cockronetwork.baantheme

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

/** "ใช้ธีมนี้": 1 wallpaper → 2 icons → 3 widgets, like the big theme apps. */
class ThemeSetupActivity : AppCompatActivity() {
    companion object {
        /** true = "เปลี่ยนทั้งหมด" (icons + colours + wallpaper), false = only the wallpaper */
        const val EXTRA_FULL = "full"
    }
    private var full = false

    private lateinit var theme: AppTheme
    private val done = BooleanArray(3)
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val pickOld = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Wallpapers.saveBackup(this, uri)
        Prefs.setBackupAsked(this)
        doWallpaper()
    }

    private val icons = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) markDone(1)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        theme = Themes.byId(intent.getStringExtra(ThemeActivity.EXTRA_THEME))
        full = intent.getBooleanExtra(EXTRA_FULL, false)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.title).apply {
            text = getString(R.string.setup_title, theme.name)
            typeface = ResourcesCompat.getFont(this@ThemeSetupActivity, theme.font)
        }
        theme.thumb.into(findViewById(R.id.thumb), 480)

        bindStep(R.id.step1, 1, R.string.step_wall, R.string.step_wall_desc, R.string.set_wallpaper) { startWallpaper() }
        // step 2: "แต่งทั้งหน้าจอ" — every app icon in this theme (Baan Theme as the home screen)
        bindStep(R.id.step2, 2, R.string.step_home, R.string.step_home_desc, R.string.step_home_btn) {
            HomeSafety.openPreview(this)
        }
        bindStep(R.id.step3, if (full) 3 else 2, R.string.step_widgets, R.string.step_widgets_desc, R.string.add_widget) { askWidget() }
        if (!full) {
            // "แค่ภาพพื้นหลัง": the phone's own home screen stays exactly as it is
            findViewById<View>(R.id.step2).visibility = View.GONE
            done[1] = true
        }
        findViewById<View>(R.id.btn_finish).setOnClickListener {
            // not using the full-screen look yet: show it once or twice (like other theme apps do)
            val offer = full && !HomeSafety.isDefaultHome(this)
            val next = {
                if (offer) HomeSafety.openPreview(this)
                finish()
            }
            // full-screen ad once the theme is set up (inside the app only)
            if (done.any { it }) Ads.interstitial(this) { next() } else next()
        }

        // re-dress widgets already on the home screen in this theme
        Prefs.setCurrentTheme(this, theme.id)
        // our live wallpaper is on → the wallpaper (and keyboard colour) switches right now
        if (Wallpapers.liveActive(this)) {
            Prefs.setLiveTheme(this, theme.id)
            markDone(0)
        }
        val app = applicationContext
        io.execute {
            val w = WidgetRenderer.retheme(app, theme.id)
            main.post {
                if (isDestroyed || w == 0) return@post
                findViewById<TextView>(R.id.banner).apply {
                    text = getString(R.string.rethemed_widgets, w)
                    visibility = View.VISIBLE
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (HomeSafety.isDefaultHome(this) && !done[1]) markDone(1)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    private fun bindStep(id: Int, n: Int, title: Int, desc: Int, btn: Int, action: () -> Unit) {
        val v = findViewById<View>(id)
        v.findViewById<TextView>(R.id.num).text = n.toString()
        v.findViewById<TextView>(R.id.step_title).setText(title)
        v.findViewById<TextView>(R.id.step_desc).setText(desc)
        v.findViewById<MaterialButton>(R.id.step_btn).apply { setText(btn); setOnClickListener { action() } }
    }

    private fun markDone(i: Int) {
        done[i] = true
        val v = findViewById<View>(listOf(R.id.step1, R.id.step2, R.id.step3)[i])
        v.findViewById<TextView>(R.id.num).apply { text = "✓"; setBackgroundResource(R.drawable.bg_num_done) }
        v.findViewById<MaterialButton>(R.id.step_btn).setText(R.string.again)
        if (done.all { it }) findViewById<MaterialButton>(R.id.btn_finish).setText(R.string.setup_all_done)
    }

    private fun startWallpaper() {
        if (Prefs.backupAsked(this) || Wallpapers.hasBackup(this)) { doWallpaper(); return }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.backup_title)
            .setMessage(R.string.backup_msg)
            .setPositiveButton(R.string.backup_pick) { _, _ ->
                pickOld.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .setNegativeButton(R.string.skip) { _, _ -> Prefs.setBackupAsked(this); doWallpaper() }
            .show()
    }

    private fun doWallpaper() {
        Wallpapers.askWhere(this) { flags -> Wallpapers.apply(this, theme, flags) { ok -> if (ok) markDone(0) } }
    }

    private fun askWidget() {
        val kinds = WidgetKind.values()
        val labels = kinds.map { "${getString(it.label)} · ${getString(it.size)}" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_which)
            .setItems(labels) { _, which ->
                ShortcutPermission.check(this) {
                    if (WidgetPinnedReceiver.requestPin(this, kinds[which], theme.id)) {
                        markDone(2)
                    } else {
                        Prefs.setPendingPin(this, theme.id)
                        MaterialAlertDialogBuilder(this).setMessage(R.string.widget_manual).setPositiveButton(R.string.ok, null).show()
                    }
                }
            }
            .show()
    }
}
