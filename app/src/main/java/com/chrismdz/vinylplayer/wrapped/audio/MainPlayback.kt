package com.chrismdz.vinylplayer.wrapped.audio

import kotlinx.coroutines.flow.Flow

/**
 * The little Vinyl Wrapped needs from the app's player. Its queue, current song and position are
 * never touched: it is only paused while a fragment sounds.
 */
interface MainPlayback {
    val isPlaying: Flow<Boolean>

    /** Pauses the user's music if it is playing, remembering that Wrapped did it. */
    fun hold()

    /** Forgets the hold; with [resume], the music paused by [hold] continues where it was. */
    fun release(resume: Boolean)
}
