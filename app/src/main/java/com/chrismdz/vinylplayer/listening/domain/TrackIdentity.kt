package com.chrismdz.vinylplayer.listening.domain

import com.chrismdz.vinylplayer.data.artistIdentity
import com.chrismdz.vinylplayer.data.parseArtistCredits
import kotlin.math.abs

/** How songs and albums are recognised in the listening history. */
object TrackIdentity {
    private const val SEPARATOR = '\u001F'
    private const val DURATION_TOLERANCE_MS = 2_000L
    private val unknownAlbums = setOf("", "álbum desconocido", "<unknown>")

    /** Recognises a song again after its file was moved or re-indexed under another URI. */
    fun fingerprint(title: String, artist: String, album: String, durationMs: Long): String = listOf(
        artistIdentity(title),
        artistIdentity(artist),
        artistIdentity(album),
        ((durationMs + 500L) / 1_000L).toString()
    ).joinToString(SEPARATOR.toString())

    /**
     * Whether a stored song found under the same URI is still that song: Android may reuse an id for
     * another file, while editing tags keeps the duration and leaves some of the metadata in place.
     */
    fun isSameFile(
        storedTitle: String,
        storedArtist: String,
        storedAlbum: String,
        storedDurationMs: Long,
        media: PlayedMedia
    ): Boolean {
        val bothKnown = storedDurationMs > 0 && media.durationMs > 0
        if (bothKnown && abs(storedDurationMs - media.durationMs) > DURATION_TOLERANCE_MS) return false
        return artistIdentity(storedTitle) == artistIdentity(media.title) ||
            artistIdentity(storedArtist) == artistIdentity(media.artist) ||
            artistIdentity(storedAlbum) == artistIdentity(media.album)
    }

    /**
     * Album identity: name plus owner, so equally named albums of different artists stay apart. The
     * owner is the file's album-artist tag, or the song's primary artist. Null when there is no album.
     */
    fun albumKey(album: String, albumArtist: String?, artist: String): String? {
        val name = artistIdentity(album)
        if (name in unknownAlbums) return null
        val owner = albumArtist?.takeIf(String::isNotBlank)?.let(::artistIdentity)
            ?: parseArtistCredits(artist).firstOrNull()?.artistId.orEmpty()
        return "$name$SEPARATOR$owner"
    }
}
