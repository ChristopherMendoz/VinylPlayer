package com.chrismdz.vinylplayer.wrapped.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import kotlin.random.Random

internal class CollageCover(val album: String, val bitmap: Bitmap)

/** Covers for a collage, filled in as they are read. */
internal class CollagePool {
    val covers = mutableStateListOf<CollageCover>()
    var complete by mutableStateOf(false)

    /**
     * The covers around a winner from [album]: never its own album, so it stays unique. Slots keep
     * their picture while the rest load; a small library repeats pictures once loading is over.
     */
    fun around(album: String, shift: Int): List<Bitmap?> {
        val usable = covers.filter { it.album != album }
        return List(CollageNeighbours) { slot ->
            val index = slot + shift
            when {
                usable.isEmpty() -> null
                usable.size >= CollageNeighbours -> usable[index % usable.size].bitmap
                else -> usable.getOrNull(slot)?.bitmap ?: if (complete) usable[index % usable.size].bitmap else null
            }
        }
    }
}

/**
 * One cover per album: first those of the year's [featured] songs, then others from the library.
 * Read once at thumbnail size and released with the screen.
 */
@Composable
internal fun rememberCollagePool(art: WrappedArt, featured: List<TrackInfo>, seed: Int): CollagePool {
    val pool = remember(art.library, featured) { CollagePool() }
    LaunchedEffect(pool) {
        if (pool.complete) return@LaunchedEffect
        val albums = pool.covers.mapTo(HashSet()) { it.album }
        for (track in featured) {
            if (pool.covers.size >= POOL_SIZE) break
            if (track.album in albums) continue
            art.images.song(track, art.library, TILE_SIDE)?.let {
                albums += track.album
                pool.covers += CollageCover(track.album, it)
            }
        }
        val others = art.library.files.distinctBy { it.album }.filter { it.album !in albums }.shuffled(Random(seed))
        for (file in others.take(MAX_ATTEMPTS)) {
            if (pool.covers.size >= POOL_SIZE) break
            art.images.file(file, TILE_SIDE)?.let { pool.covers += CollageCover(file.album, it) }
        }
        pool.complete = true
    }
    return pool
}

private const val POOL_SIZE = 20
private const val MAX_ATTEMPTS = 60
private const val TILE_SIDE = 200
