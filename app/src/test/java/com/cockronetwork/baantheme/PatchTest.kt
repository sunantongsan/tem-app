package com.cockronetwork.baantheme

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Loads a content patch the way a phone does after downloading it, then renders it.
 * Point PATCH_DIR at a folder that holds a content/ patch (skipped when not set).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PatchTest {
    private val out = File("build/screens").apply { mkdirs() }

    private fun draw(v: View, w: Int, h: Int, name: String) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun patchThemes() {
        val src = System.getenv("PATCH_DIR")?.let { File(it, "content") } ?: return
        val app = RuntimeEnvironment.getApplication()
        val dst = File(app.filesDir, "content")
        src.copyRecursively(dst, overwrite = true)
        ContentPatch.loadSaved(app)

        val all = Themes.all
        assertTrue("patch theme listed", all.any { it.id == "testsnow" })
        assertEquals("built-in count kept", 7, all.size)
        val duck = Themes.byId("duck")
        assertTrue("duck scene replaced by patch", duck.scene is Img.File)
        assertTrue("duck wall still built-in", duck.wall is Img.Res)

        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        draw(main.window.decorView, 1080, 2340, "patch_main")

        val th = Robolectric.buildActivity(ThemeActivity::class.java, Intent().putExtra(ThemeActivity.EXTRA_THEME, "testsnow")).setup().get()
        ShadowLooper.idleMainLooper(); Thread.sleep(400); ShadowLooper.idleMainLooper()
        draw(th.window.decorView, 1080, 2340, "patch_theme")

        // every widget kind of the patch theme + the patched duck large widget
        val row = FrameLayout(app)
        WidgetKind.values().forEachIndexed { i, k ->
            val box = FrameLayout(app)
            box.addView(WidgetRenderer.build(app, k, "testsnow").apply(app, box),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val (w, h) = if (k == WidgetKind.CLOCK || k == WidgetKind.CALENDAR) 420 to 420 else if (k == WidgetKind.VIEW) 860 to 420 else 860 to 860
            draw(box, w, h, "patch_widget_${k.name.lowercase()}")
        }
        val box = FrameLayout(app)
        box.addView(WidgetRenderer.build(app, WidgetKind.LARGE, "duck").apply(app, box),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        draw(box, 860, 860, "patch_widget_duck_large")
        row.toString()
    }
}
