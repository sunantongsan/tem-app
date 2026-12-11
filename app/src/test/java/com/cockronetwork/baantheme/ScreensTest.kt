package com.cockronetwork.baantheme

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Renders the app's screens to PNG files in build/screens (run: ./gradlew testDebugUnitTest). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    private val out = File("build/screens").apply { mkdirs() }

    private fun snap(a: Activity, name: String) {
        ShadowLooper.idleMainLooper()
        Thread.sleep(300)
        ShadowLooper.idleMainLooper()
        val root: View = a.window.decorView
        val w = 1080; val h = 2340
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fakeApps() {
        val app0 = org.robolectric.RuntimeEnvironment.getApplication()
        val spm = org.robolectric.Shadows.shadowOf(app0.packageManager)
        listOf("LINE" to "jp.naver.line.android", "Facebook" to "com.facebook.katana", "YouTube" to "com.google.android.youtube",
            "Chrome" to "com.android.chrome", "Shopee" to "com.shopee.th", "กล้อง" to "com.android.camera", "แกลเลอรี" to "com.miui.gallery",
            "นาฬิกา" to "com.android.deskclock", "รายชื่อ" to "com.android.contacts", "ข้อความ" to "com.android.mms",
            "แผนที่" to "com.google.android.apps.maps", "Gmail" to "com.google.android.gm", "TikTok" to "com.zhiliaoapp.musically",
            "ตั้งค่า" to "com.android.settings", "เครื่องคิดเลข" to "com.android.calculator2", "Play Store" to "com.android.vending",
        ).forEach { (label, pkg) ->
            val ri = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = pkg; name = "$pkg.Main"; nonLocalizedLabel = label
                    applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg }
                }
                nonLocalizedLabel = label
            }
            spm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ri)
        }
    }

    @Test
    fun main() {
        fakeApps()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snap(a, "main")
        val nav = a.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.nav)
        listOf(R.id.tab_widgets to "tab_widgets", R.id.tab_settings to "tab_settings").forEach { (id, n) ->
            nav.selectedItemId = id
            snap(a, n)
        }
    }

    @Test
    fun setupAndInstall() {
        val i = Intent().putExtra(ThemeActivity.EXTRA_THEME, "duck")
        snap(Robolectric.buildActivity(ThemeSetupActivity::class.java, i).setup().get(), "setup_duck")
        snap(Robolectric.buildActivity(IconInstallActivity::class.java, i).setup().get(), "icons_install_duck")
    }

    @Test
    fun themes() {
        Themes.all.forEach { t ->
            val i = Intent().putExtra(ThemeActivity.EXTRA_THEME, t.id)
            val a = Robolectric.buildActivity(ThemeActivity::class.java, i).setup().get()
            snap(a, "theme_${t.id}")
        }
    }

    @Test
    fun icons() {
        Themes.all.forEach { t ->
            val ctx = org.robolectric.RuntimeEnvironment.getApplication()
            val ad = IconMaker.makeAdaptive(ctx, t, ctx.getDrawable(R.mipmap.ic_launcher)!!, "com.google.android.gm")
            File(out, "adaptive_${t.id}.png").outputStream().use { ad.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val bmp = IconMaker.make(ctx, t, ctx.getDrawable(R.mipmap.ic_launcher)!!)
            File(out, "icon_${t.id}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun home() {
        fakeApps()
        listOf("duck", "future", "flowers").forEach { id ->
            val app = org.robolectric.RuntimeEnvironment.getApplication()
            Prefs.setCurrentTheme(app, id)
            val a = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper(); Thread.sleep(600); ShadowLooper.idleMainLooper()
            // the real phone shows its wallpaper behind; draw the theme's wallpaper for the picture
            a.window.decorView.background = android.graphics.drawable.BitmapDrawable(a.resources, Themes.byId(id).wall.bitmap(a, 1200))
            snap(a, "home_$id")
            if (id == "duck") {
                val f = HomeActivity::class.java.getDeclaredField("previewCard").apply { isAccessible = true }
                (f.get(a) as View).visibility = View.VISIBLE
                snap(a, "home_try_duck")
            }
        }
    }

    @Test
    fun applyChoice() {
        val a = Robolectric.buildActivity(ThemeActivity::class.java,
            Intent().putExtra(ThemeActivity.EXTRA_THEME, "duck")).setup().get()
        ApplyChoice.ask(a) {}
        ShadowLooper.idleMainLooper()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val v = d.window!!.decorView
        v.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val b = android.graphics.Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
        b.eraseColor(0xFF888888.toInt()); v.draw(android.graphics.Canvas(b))
        java.io.File("build/screens").mkdirs()
        java.io.File("build/screens/apply_choice.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
