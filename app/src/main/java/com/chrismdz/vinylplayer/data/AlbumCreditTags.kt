package com.chrismdz.vinylplayer.data

import android.content.Context
import android.media.MediaMetadataRetriever
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File

/**
 * The album artists written in [files], to start the album editor from. Read only; the files are
 * never changed. Prefers the multi-value ALBUMARTISTS tag where the format and library offer it.
 */
fun readAlbumArtistNames(context: Context, files: List<MusicFile>): List<String> {
    val names = LinkedHashMap<String, String>()
    files.forEach { file ->
        val values = albumArtistsTag(file.filePath).ifEmpty { listOfNotNull(albumArtistTag(context, file)) }
        values.forEach { value ->
            parseArtistCredits(value.replace(';', ',').replace('\u0000', ',')).forEach { credit ->
                names.putIfAbsent(credit.artistId, credit.name)
            }
        }
    }
    return names.values.toList()
}

private fun albumArtistsTag(path: String?): List<String> = try {
    val file = path?.let(::File)?.takeIf { it.canRead() }
    val tag = file?.let { AudioFileIO.read(it).tag }
    if (tag == null) emptyList() else {
        // Not every version of the tag library knows this key.
        val key = FieldKey.values().firstOrNull { it.name == "ALBUM_ARTISTS" }
        key?.let { tag.getAll(it) }.orEmpty().filter { it.isNotBlank() }
    }
} catch (_: Exception) {
    emptyList()
} catch (_: LinkageError) {
    emptyList()
}

private fun albumArtistTag(context: Context, file: MusicFile): String? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, file.uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.takeIf(String::isNotBlank)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
