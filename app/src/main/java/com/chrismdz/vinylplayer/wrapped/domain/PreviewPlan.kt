package com.chrismdz.vinylplayer.wrapped.domain

import kotlin.random.Random

/** How the fragments heard in Vinyl Wrapped are cut. */
data class PreviewSettings(
    val snippetMs: Long = 20_000L,
    /** Stretch of the song where playing may start: past the intro, well before the ending. */
    val earliestStart: Double = 0.08,
    val latestStart: Double = 0.7,
    /** Wait after a card settles, so flicking through cards starts nothing. */
    val settleMs: Long = 220L,
    val fadeInMs: Long = 600L,
    val fadeOutMs: Long = 900L,
    /** Files tried for one card before giving up. */
    val maxAttempts: Int = 3
) {
    /**
     * A random point to start from, leaving room for a whole fragment. The beginning when the length
     * is unknown or the song is short.
     */
    fun startMs(durationMs: Long, random: Random = Random.Default): Long {
        val room = durationMs - snippetMs
        if (room <= 0) return 0L
        val from = (durationMs * earliestStart).toLong().coerceAtMost(room)
        val until = (durationMs * latestStart).toLong().coerceIn(from, room)
        return random.nextLong(from, until + 1)
    }

    /** Volume at [elapsedMs] of a fragment that will last [lengthMs]: fades in and out. */
    fun volume(elapsedMs: Long, lengthMs: Long): Float {
        val rising = if (fadeInMs > 0) elapsedMs.toFloat() / fadeInMs else 1f
        val falling = if (fadeOutMs > 0) (lengthMs - elapsedMs).toFloat() / fadeOutMs else 1f
        return minOf(rising, falling, 1f).coerceAtLeast(0f)
    }
}

/**
 * Chooses which song accompanies a card. Within a group (an artist, an album) no song repeats until
 * the others have been heard, and the song just heard goes last even across groups.
 */
class PreviewRotation(private val random: Random = Random.Default) {
    private val heard = HashMap<String, MutableSet<String>>()
    private var last: String? = null

    /** [candidates] in the order they should be tried. */
    fun <T> order(group: String, candidates: List<T>, id: (T) -> String): List<T> {
        val unique = candidates.distinctBy(id)
        val used = heard.getOrPut(group) { HashSet() }
        if (unique.all { id(it) in used }) used.clear()
        return unique.shuffled(random).sortedWith(compareBy<T> { id(it) == last }.thenBy { id(it) in used })
    }

    fun markHeard(group: String, id: String) {
        heard.getOrPut(group) { HashSet() }.add(id)
        last = id
    }
}
