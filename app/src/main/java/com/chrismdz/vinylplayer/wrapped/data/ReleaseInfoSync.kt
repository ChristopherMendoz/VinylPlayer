package com.chrismdz.vinylplayer.wrapped.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.chrismdz.vinylplayer.listening.data.ListeningDao
import com.chrismdz.vinylplayer.listening.data.ListeningReleaseEntity
import com.chrismdz.vinylplayer.listening.data.ListeningTrackEntity
import com.chrismdz.vinylplayer.wrapped.domain.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFile
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.util.UUID
import kotlin.math.abs

/**
 * Reads the release tags of listened songs that MediaStore doesn't expose. Each file is read once,
 * and again only if it changes. Songs no longer on the device keep whatever was read before.
 */
internal class ReleaseInfoSync(context: Context, private val dao: ListeningDao) {
    private val appContext = context.applicationContext

    private data class MediaFile(val path: String?, val name: String, val modified: Long, val durationMs: Long)

    suspend fun sync(tracks: List<ListeningTrackEntity>, known: List<ListeningReleaseEntity>) = withContext(Dispatchers.IO) {
        val albumTracks = tracks.filter { it.albumKey != null }
        if (albumTracks.isEmpty()) return@withContext
        val files = mediaFiles()
        val cached = known.associateBy { it.trackId }
        albumTracks.forEach { track ->
            ensureActive()
            val file = files[track.songUri] ?: return@forEach
            // Android may reuse an id for another file.
            if (track.durationMs > 0 && file.durationMs > 0 && abs(track.durationMs - file.durationMs) > DURATION_TOLERANCE_MS) {
                return@forEach
            }
            if (cached[track.trackId]?.fileModified == file.modified) return@forEach
            // A file whose tags can't be parsed is remembered as having none.
            val info = read(Uri.parse(track.songUri), file) ?: return@forEach
            dao.saveReleaseInfo(
                ListeningReleaseEntity(
                    track.trackId, info.trackNumber, info.discNumber, info.trackTotal, info.discTotal,
                    info.releaseId, info.releaseType, info.compilation, file.modified
                )
            )
        }
    }

    private fun mediaFiles(): Map<String, MediaFile> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DURATION
        )
        val result = HashMap<String, MediaFile>()
        appContext.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0))
                result[uri.toString()] = MediaFile(cursor.getString(1), cursor.getString(2).orEmpty(), cursor.getLong(3), cursor.getLong(4))
            }
        }
        return result
    }

    /** Null when the file couldn't be opened, so it is tried again another time. */
    private fun read(uri: Uri, file: MediaFile): ReleaseInfo? {
        val direct = file.path?.let(::File)?.takeIf { it.canRead() }
        if (direct != null) return parse(direct)
        // Without direct access to the path, the tag library needs a private copy.
        val copy = File(appContext.cacheDir, "wrapped-tags-${UUID.randomUUID()}.${file.name.substringAfterLast('.', "")}")
        return try {
            val input = appContext.contentResolver.openInputStream(uri) ?: return null
            input.use { source -> copy.outputStream().use { source.copyTo(it) } }
            parse(copy)
        } catch (_: Exception) {
            null
        } finally {
            copy.delete()
        }
    }

    private fun parse(file: File): ReleaseInfo = try {
        val audio: AudioFile = AudioFileIO.read(file)
        val tag = audio.tag
        fun value(key: FieldKey): String? = tag?.let { runCatching { it.getFirst(key) }.getOrNull() }
        ReleaseInfo.fromTags(
            track = value(FieldKey.TRACK),
            trackTotal = value(FieldKey.TRACK_TOTAL),
            disc = value(FieldKey.DISC_NO),
            discTotal = value(FieldKey.DISC_TOTAL),
            releaseId = value(FieldKey.MUSICBRAINZ_RELEASEID),
            releaseType = value(FieldKey.MUSICBRAINZ_RELEASE_TYPE),
            compilation = value(FieldKey.IS_COMPILATION)
        )
    } catch (_: Exception) {
        ReleaseInfo()
    } catch (_: LinkageError) {
        // Parts of the tag library rely on desktop Java classes missing on Android.
        ReleaseInfo()
    }

    private companion object {
        const val DURATION_TOLERANCE_MS = 2_000L
    }
}
