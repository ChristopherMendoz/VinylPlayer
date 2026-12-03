package com.chrismdz.vinylplayer.wrapped

import com.chrismdz.vinylplayer.wrapped.domain.PreviewRotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class PreviewRotationTest {
    private fun PreviewRotation.next(songs: List<String>) =
        order("ambient", songs) { it }.first().also { markHeard("ambient", it) }

    @Test
    fun noSongRepeatsUntilTheOthersWereHeardAndNeverTwiceInARow() {
        val rotation = PreviewRotation(Random(7))
        val songs = listOf("a", "b", "c", "d")
        var previous = ""
        repeat(5) {
            val round = List(songs.size) {
                rotation.next(songs).also { song ->
                    assertNotEquals(previous, song)
                    previous = song
                }
            }
            assertEquals(songs, round.sorted())
        }
    }

    @Test
    fun aSingleSongMayRepeat() {
        val rotation = PreviewRotation(Random(1))

        assertEquals(listOf("a", "a"), List(2) { rotation.next(listOf("a")) })
    }
}
