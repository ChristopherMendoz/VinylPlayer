package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.wrapped.domain.PreviewSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PreviewStartTest {
    private val settings = PreviewSettings()

    @Test
    fun startsAtVariedPointsThatLeaveRoomForAFragment() {
        val random = Random(3)
        val starts = List(200) { settings.startMs(200_000, random) }

        assertTrue(starts.all { it in 16_000..140_000 })
        assertTrue(starts.distinct().size > 150)
    }

    @Test
    fun shortOrUnknownSongsStartAtTheBeginning() {
        assertEquals(0L, settings.startMs(15_000))
        assertEquals(0L, settings.startMs(0))
        assertTrue(settings.startMs(21_000, Random(1)) in 0..1_000)
    }
}
