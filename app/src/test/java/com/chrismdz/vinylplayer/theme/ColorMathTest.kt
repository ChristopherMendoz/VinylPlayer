package com.chrismdz.vinylplayer.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {
    @Test
    fun parsesShortAndLongHex() {
        assertEquals(0xFFFF0000.toInt(), ColorMath.parseHex("#F00"))
        assertEquals(0xFF336699.toInt(), ColorMath.parseHex("#336699"))
    }

    @Test
    fun alphaComesLastLikeCss() {
        // #RRGGBBAA: red at 50% opacity.
        assertEquals(0x80FF0000.toInt(), ColorMath.parseHex("#FF000080"))
    }

    @Test
    fun rejectsInvalidText() {
        assertNull(ColorMath.parseHex("#GGGGGG"))
        assertNull(ColorMath.parseHex("#12345"))
        assertNull(ColorMath.parseHex(""))
    }

    @Test
    fun hexRoundTrips() {
        val color = 0x80336699.toInt()
        assertEquals(color, ColorMath.parseHex(ColorMath.toHex(color, includeAlpha = true)))
    }

    @Test
    fun hsvRoundTripsPrimaries() {
        val hsv = ColorMath.toHsv(0xFF00FF00.toInt())
        assertEquals(120f, hsv.hue, 0.5f)
        assertEquals(0xFF00FF00.toInt(), ColorMath.fromHsv(hsv.hue, hsv.saturation, hsv.value))
    }

    @Test
    fun contrastOfBlackOnWhiteIsMaximal() {
        assertEquals(21.0, ColorMath.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ColorMath.contrast(0xFF777777.toInt(), 0xFF777777.toInt()), 0.001)
    }

    @Test
    fun readableOnReachesTarget() {
        val background = 0xFF202020.toInt()
        val fixed = ColorMath.readableOn(0xFF303030.toInt(), background, 4.5)
        assertTrue(ColorMath.contrast(fixed, background) >= 4.5)
    }
}
