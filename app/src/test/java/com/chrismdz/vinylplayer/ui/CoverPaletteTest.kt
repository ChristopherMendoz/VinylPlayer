package com.chrismdz.vinylplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPaletteTest {
    @Test
    fun emptyAndTransparentPixelsHaveNoPalette() {
        assertTrue(CoverPalette.fromPixels(intArrayOf()).isEmpty())
        assertTrue(CoverPalette.fromPixels(intArrayOf(0x00112233, 0x7F445566)).isEmpty())
    }

    @Test
    fun returnsDominantColorWhenItIsClear() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        assertEquals(listOf(red), CoverPalette.fromPixels(IntArray(8) { if (it < 7) red else blue }))
    }

    @Test
    fun combinesRepresentativeColorsWhenThereIsNoDominantColor() {
        val colors = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt())
        assertEquals(3, CoverPalette.fromPixels(colors).size)
    }

    @Test
    fun smallVividLetteringWinsOverAMutedPhotograph() {
        val mountain = 0xFF5F7488.toInt()
        val green = 0xFF37E04B.toInt()
        val accents = CoverPalette.accentsFromPixels(IntArray(1_000) { if (it < 15) green else mountain })

        assertEquals(green, accents?.primary)
    }

    @Test
    fun greyCoversAndStrayPixelsHaveNoAccent() {
        val grey = 0xFF808080.toInt()
        assertNull(CoverPalette.accentsFromPixels(IntArray(1_000) { grey }))
        assertNull(CoverPalette.accentsFromPixels(IntArray(1_000) { if (it < 2) 0xFFFF0000.toInt() else grey }))
    }

    @Test
    fun albumColorsStayLegibleOverTheirBackdrop() {
        val background = 0xFF090909.toInt()
        val deepRed = 0xFF5A0A0A.toInt()
        val colors = AlbumTintRules.colors(
            CoverPalette.Accents(0xFFB01010.toInt(), null), deepRed, deepRed, background, 0xFFE4B45B.toInt()
        )

        assertTrue(AlbumTintRules.contrast(colors.title, background) >= 3f)
        assertTrue(AlbumTintRules.contrast(colors.trackTitle, background) >= 4.5f)
        assertTrue(AlbumTintRules.contrast(colors.muted, background) >= 4.5f)
        assertTrue(AlbumTintRules.contrast(colors.chrome, deepRed) >= 3f)
    }
}
