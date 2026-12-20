package com.chrismdz.vinylplayer.wrapped.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import com.chrismdz.vinylplayer.data.AliasMap
import com.chrismdz.vinylplayer.data.ArtistImageRepository
import com.chrismdz.vinylplayer.data.ArtistImageWorkScheduler
import com.chrismdz.vinylplayer.data.MusicFile
import com.chrismdz.vinylplayer.data.MusicRepository
import com.chrismdz.vinylplayer.data.VinylDatabase
import com.chrismdz.vinylplayer.data.parseArtistCredits
import com.chrismdz.vinylplayer.listening.domain.PlayedMedia
import com.chrismdz.vinylplayer.listening.domain.TrackIdentity
import com.chrismdz.vinylplayer.ui.albumArtworkPreferenceKey
import com.chrismdz.vinylplayer.ui.chooseAlbumCoverTrack
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRoles
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/** The library as it is now, indexed to find the file behind a song of the history. */
class LibraryIndex(val files: List<MusicFile>, private val aliases: AliasMap = AliasMap.EMPTY) {
    private val byUri = files.associateBy { it.uri.toString() }
    private val byFingerprint by lazy {
        files.associateBy { TrackIdentity.fingerprint(it.title, it.artist, it.album, it.durationMs) }
    }
    val byAlbum by lazy { files.groupBy { it.album } }
    private val filesByArtist by lazy {
        val result = HashMap<String, MutableList<MusicFile>>()
        files.forEach { file ->
            // The same credit rules as the rankings, so guests named only in the title count too.
            val info = TrackInfo(
                0, file.uri.toString(), file.title, file.artist, file.album, null, null, file.durationMs,
                parseArtistCredits(file.artist).map { ArtistRef(it.artistId, it.name) }
            )
            ArtistRoles.unify(ArtistRoles.resolve(info), aliases).forEach { result.getOrPut(it.artist.key) { mutableListOf() }.add(file) }
        }
        result
    }

    fun byArtist(artistKey: String): List<MusicFile> = filesByArtist[aliases.mainId(artistKey)].orEmpty()

    fun find(track: TrackInfo): MusicFile? {
        // The URI alone isn't enough: Android may have given it to another file since.
        byUri[track.uri]?.let { file ->
            val media = PlayedMedia("", track.uri, file.title, file.artist, file.album, file.durationMs)
            if (TrackIdentity.isSameFile(track.title, track.artist, track.album, track.durationMs, media)) return file
        }
        return byFingerprint[TrackIdentity.fingerprint(track.title, track.artist, track.album, track.durationMs)]
    }
}

/** Pictures for Wrapped, from what is on the device. Missing ones are null and drawn as placeholders. */
internal class WrappedImages(context: Context) {
    private val appContext = context.applicationContext
    private val repository = MusicRepository()
    private val artworkPreferences = appContext.getSharedPreferences("vinylplayer_album_artwork", Context.MODE_PRIVATE)
    private val artistDao by lazy { VinylDatabase.get(appContext).artistDao() }
    private val artistImages by lazy {
        ArtistImageRepository(artistDao, emptyList(), File(appContext.filesDir, "artist-images"))
    }
    private val scheduler by lazy { ArtistImageWorkScheduler(appContext, artistDao) }
    private val requestedArtists = Collections.synchronizedSet(HashSet<String>())
    private val decoding = Semaphore(3)
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** The song's own embedded picture, never its album's. */
    suspend fun song(track: TrackInfo, library: LibraryIndex, minSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        val file = library.find(track)
        val uri = when {
            file != null -> file.uri
            // Files opened from outside the media library are not indexed; their URI is still theirs.
            !track.uri.startsWith("content://media/") -> android.net.Uri.parse(track.uri)
            else -> return@withContext null
        }
        embedded(uri, minSide)
    }

    /** The picture embedded in a library file. */
    suspend fun file(file: MusicFile, minSide: Int): Bitmap? = withContext(Dispatchers.IO) { embedded(file.uri, minSide) }

    /** The cover the user chose for the album, or its default one. */
    suspend fun album(album: RankedAlbum, library: LibraryIndex, minSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        val named = library.byAlbum[album.name].orEmpty()
        val owners = album.tracks.mapNotNullTo(HashSet()) { parseArtistCredits(it.artist).firstOrNull()?.artistId }
        // Equally named albums of other artists must not lend their cover.
        val own = named.filter { parseArtistCredits(it.artist).firstOrNull()?.artistId in owners }
        val chosen = if (own.isEmpty()) null else {
            val override = artworkPreferences.getString(albumArtworkPreferenceKey(album.name, named), null)
            chooseAlbumCoverTrack(own, override) { it.uri.toString() }
        }
        chosen?.let { embedded(it.uri, minSide) }
            ?: album.tracks.take(FALLBACK_TRACKS).firstNotNullOfOrNull { song(it, library, minSide) }
    }

    suspend fun artist(artistKey: String): Bitmap? = withContext(Dispatchers.IO) {
        val key = "artist:$artistKey"
        cache.get(key)?.let { return@withContext it }
        try {
            val image = artistImages.loadCachedImage(artistKey)
            if (image != null) cache.put(key, image)
            // The app's usual background download; nothing waits for it.
            else if (requestedArtists.add(artistKey)) scheduler.scheduleArtist(artistKey)
            image
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun embedded(uri: android.net.Uri, minSide: Int): Bitmap? {
        val key = "$uri:$minSide"
        cache.get(key)?.let { return it }
        return decoding.withPermit {
            cache.get(key) ?: repository.readHighResArtwork(appContext, uri, minSide)?.also { cache.put(key, it) }
        }
    }

    private companion object {
        const val CACHE_BYTES = 32 * 1024 * 1024
        const val FALLBACK_TRACKS = 5
    }
}
