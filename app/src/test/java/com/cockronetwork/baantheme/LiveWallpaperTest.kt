package com.cockronetwork.baantheme

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LiveWallpaperTest {
    @Test
    fun duckGivesYellowKeyboardColour() {
        val svc = Robolectric.setupService(ThemeWallpaperService::class.java)
        Prefs.setLiveTheme(svc, "duck")
        val engine = svc.onCreateEngine()
        val m = engine.javaClass.getDeclaredMethod("load"); m.isAccessible = true; m.invoke(engine)
        val colors = engine.onComputeColors()
        assertNotNull(colors)
        assertEquals(Color.parseColor("#FCC920"), colors!!.primaryColor.toArgb())
        println("duck colours: " + colors)
        Prefs.setLiveTheme(svc, "flowers")
        m.invoke(engine)
        println("flowers colours: " + engine.onComputeColors())
    }
}
