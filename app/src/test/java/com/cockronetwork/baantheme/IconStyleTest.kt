package com.cockronetwork.baantheme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders sample app icons in every theme × icon style to build/screens/icon_styles.png */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconStyleTest {
    @Test
    fun styles() {
        val c = RuntimeEnvironment.getApplication()
        fun mark(res: Int, tint: Int): Drawable = c.getDrawable(res)!!.mutate().apply { setTint(tint) }
        // adaptive: coloured background + white symbol (like LINE / Facebook)
        fun adaptive(bg: Int, res: Int) = AdaptiveIconDrawable(ColorDrawable(bg), InsetDrawable(mark(res, Color.WHITE), 0.3f))
        // old-style icon: rounded coloured square with a white symbol (like many older apps)
        fun legacy(bg: Int, res: Int): Drawable {
            val sq = GradientDrawable().apply { cornerRadius = 40f; setColor(bg) }
            return LayerDrawable(arrayOf(sq, InsetDrawable(mark(res, Color.WHITE), 0.22f))).apply { setBounds(0, 0, 192, 192) }
        }
        val icons = listOf(
            adaptive(0xFF06C755.toInt(), R.drawable.mark_message),
            adaptive(0xFF1877F2.toInt(), R.drawable.mark_contacts),
            legacy(0xFFEE4D2D.toInt(), R.drawable.mark_gallery),
            legacy(0xFFFF0000.toInt(), R.drawable.mark_camera),
            adaptive(0xFF111111.toInt(), R.drawable.mark_clock),
        )
        val themes = Themes.all
        val cell = 120
        val out = Bitmap.createBitmap(cell * icons.size * 2 + 40, cell * themes.size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.drawColor(0xFF777777.toInt())
        themes.forEachIndexed { ti, t ->
            listOf("tint", "frame").forEachIndexed { si, style ->
                icons.forEachIndexed { ii, d ->
                    val b = IconMaker.make(c, t, d, "test.$ii.$ti", style)
                    val x = si * (cell * icons.size + 40) + ii * cell
                    cv.drawBitmap(b, null, android.graphics.Rect(x + 6, ti * cell + 6, x + cell - 6, ti * cell + cell - 6), null)
                }
            }
        }
        File("build/screens").mkdirs()
        File("build/screens/icon_styles.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
