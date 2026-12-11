package com.chrismdz.vinylplayer.wrapped.audio

import com.chrismdz.vinylplayer.data.MusicFile
import com.chrismdz.vinylplayer.wrapped.domain.FirstListen
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.RankedArtist
import com.chrismdz.vinylplayer.wrapped.domain.RankedSong
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.ui.LibraryIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A local file a fragment can be taken from. */
data class PreviewTrack(val uri: String, val title: String, val durationMs: Long, val artist: String = "")

/**
 * What should sound for one card. [key] identifies the card, [group] shares the no-repeat rotation,
 * and [candidates] is only evaluated when the card is actually going to sound. [settleMs] and
 * [fadeInMs] override the usual timing. With [loop], the song starts over when it ends, until the
 * card is left. An [ambient] cue plays one song after another, and so does a [continuous] one,
 * which never gives way to background music: only its own candidates may sound.
 */
class PreviewCue(
    val key: String,
    val group: String,
    val settleMs: Long? = null,
    val fadeInMs: Long? = null,
    val loop: Boolean = false,
    val ambient: Boolean = false,
    val continuous: Boolean = false,
    /** With [continuous], each song sounds only as a fragment, as in any other card. */
    val fragments: Boolean = false,
    val candidates: suspend () -> List<PreviewTrack>
)

/** The background music of one period: any song listened to in it that is still on the device. */
class Ambience(private val scope: String, private val candidates: suspend () -> List<PreviewTrack>) {
    /** The ambient music of one view; every view asks for its own, which brings a new song. */
    fun cue(view: String) =
        PreviewCue("$scope:ambient:$view", group = "$scope:ambient", settleMs = 0L, fadeInMs = 150L, ambient = true, candidates = candidates)
}

/** Which local files may represent each kind of card. */
internal object PreviewCues {
    private const val SONGS_PER_ARTIST = 5

    fun ambience(scope: String, heard: List<TrackInfo>, library: LibraryIndex) =
        Ambience(scope) { withContext(Dispatchers.Default) { heard.mapNotNull { local(it, library) } } }

    /** The song that opened the period, looping while its story is on screen. */
    fun firstListen(scope: String, item: FirstListen, library: LibraryIndex) =
        cue("$scope:first:${item.track.trackId}", settleMs = 0L, fadeInMs = 150L, loop = true) {
            listOfNotNull(local(item.track, library))
        }

    /** Exactly the ranked song, as soon as possible: it plays while its cover is still being found. */
    fun song(scope: String, item: RankedSong, library: LibraryIndex) =
        cue("$scope:song:${item.track.trackId}", settleMs = 0L, fadeInMs = 250L) { listOfNotNull(local(item.track, library)) }

    /** The most played song, looping while what is on screen is about it, so no other song takes its place. */
    fun topSong(scope: String, item: RankedSong, library: LibraryIndex) =
        cue("$scope:top-song:${item.track.trackId}", settleMs = 0L, fadeInMs = 250L, loop = true) { listOfNotNull(local(item.track, library)) }

    /** Fragments of the album's songs, one after another, and no other album's: it stays until the view changes. */
    fun album(scope: String, item: RankedAlbum, library: LibraryIndex) =
        cue("$scope:album:${item.key}", continuous = true, fragments = true) { item.tracks.mapNotNull { local(it, library) } }

    /** Songs on the device that credit the artist, one after another, and nobody else's. */
    fun artist(scope: String, item: RankedArtist, library: LibraryIndex) =
        cue("$scope:artist:${item.artist.key}", continuous = true) { library.byArtist(item.artist.key).map(::preview) }

    /** Songs of any of the top artists, a few of each so a large catalogue doesn't drown the rest. */
    fun topArtists(scope: String, artists: List<RankedArtist>, library: LibraryIndex) =
        cue("$scope:artists:top", continuous = true) {
            artists.flatMap { library.byArtist(it.artist.key).shuffled().take(SONGS_PER_ARTIST) }.map(::preview)
        }

    private fun cue(
        key: String,
        settleMs: Long? = null,
        fadeInMs: Long? = null,
        loop: Boolean = false,
        continuous: Boolean = false,
        fragments: Boolean = false,
        candidates: () -> List<PreviewTrack>
    ) = PreviewCue(key, key.substringAfter(':'), settleMs, fadeInMs, loop, continuous = continuous, fragments = fragments) {
        withContext(Dispatchers.Default) { candidates() }
    }

    private fun local(track: TrackInfo, library: LibraryIndex): PreviewTrack? =
        library.find(track)?.let(::preview)
            // Files opened from outside the media library are not indexed; their URI may still work.
            ?: track.takeIf { !it.uri.startsWith("content://media/") }?.let { PreviewTrack(it.uri, it.title, it.durationMs, it.artist) }

    private fun preview(file: MusicFile) = PreviewTrack(file.uri.toString(), file.title, file.durationMs, file.artist)
}
