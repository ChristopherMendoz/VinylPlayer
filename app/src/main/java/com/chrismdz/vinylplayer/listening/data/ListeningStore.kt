package com.chrismdz.vinylplayer.listening.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.room.withTransaction
import com.chrismdz.vinylplayer.data.VinylDatabase
import com.chrismdz.vinylplayer.data.parseArtistCredits
import com.chrismdz.vinylplayer.listening.domain.ListeningRules
import com.chrismdz.vinylplayer.listening.domain.PlayedMedia
import com.chrismdz.vinylplayer.listening.domain.SessionUpdate
import com.chrismdz.vinylplayer.listening.domain.TrackIdentity
import java.time.Instant
import java.time.ZoneId

/**
 * Persists session updates: resolves which song was played, applies the validity rule and keeps the
 * daily totals in step with the sessions. Must be called from a single writer, in order.
 */
internal class ListeningStore(
    context: Context,
    private val rules: ListeningRules = ListeningRules.DEFAULT
) {
    private val appContext = context.applicationContext
    private val database by lazy { VinylDatabase.get(appContext) }
    private val dao by lazy { database.listeningDao() }

    /** Where an open tracker session is stored. [base] holds what a resumed row already had. */
    private data class Slot(
        val rowId: String,
        val media: PlayedMedia,
        val baseListenedMs: Long,
        val baseContentMs: Long,
        val basePauses: Int,
        val baseSeeks: Int
    )

    private val slots = HashMap<String, Slot>()

    suspend fun recoverInterrupted() = dao.closeOpenSessions()

    suspend fun save(update: SessionUpdate) {
        val known = slots[update.sessionId]
        if (known == null && update.listenedMs < rules.minStoredMs) return
        val mediaChanged = known == null || known.media != update.media
        // Read outside the transaction: opening the audio file is slow compared with the writes.
        val albumArtist = if (mediaChanged) albumArtistFor(update.media) else null

        val slot = database.withTransaction {
            val current = known ?: openSlot(update, albumArtist)
            val row = dao.findSession(current.rowId)
            val trackId = when {
                row == null -> resolveTrack(update.media, albumArtist, update.lastActiveAtMs)
                // Tags edited while the song was playing.
                mediaChanged && known != null -> row.trackId.also { refreshTrack(it, update.media, albumArtist, update.lastActiveAtMs) }
                else -> row.trackId
            }
            val listened = current.baseListenedMs + update.listenedMs
            val content = current.baseContentMs + update.contentMs
            val counted = row?.countedPlay == true || rules.isValidPlay(listened, content, update.media.durationMs)
            val saved = ListeningSessionEntity(
                sessionId = current.rowId,
                trackId = trackId,
                startedAt = row?.startedAt ?: update.startedAtMs,
                lastActiveAt = update.lastActiveAtMs,
                startDay = row?.startDay ?: localDay(update.startedAtMs),
                listenedMs = listened,
                contentMs = content,
                startPositionMs = row?.startPositionMs ?: update.startPositionMs,
                endPositionMs = update.endPositionMs,
                pauseCount = current.basePauses + update.pauseCount,
                seekCount = current.baseSeeks + update.seekCount,
                countedPlay = counted,
                endReason = update.endReason?.name
            )
            if (row == null) dao.insertSession(saved) else dao.updateSession(saved)

            val addedMs = (listened - (row?.listenedMs ?: 0L)).coerceAtLeast(0L)
            val addedPlays = if (counted && row?.countedPlay != true) 1 else 0
            if (addedMs > 0 || addedPlays > 0) addDaily(trackId, update.lastActiveAtMs, addedMs, addedPlays)
            current.copy(media = update.media)
        }
        // Remembered only once the transaction committed.
        if (update.endReason == null) slots[update.sessionId] = slot else slots.remove(update.sessionId)
    }

    /** A new tracker session, or the continuation of one that a killed process left behind. */
    private suspend fun openSlot(update: SessionUpdate, albumArtist: String?): Slot {
        val fresh = Slot(update.sessionId, update.media, 0L, 0L, 0, 0)
        if (update.startPositionMs <= rules.resumePositionToleranceMs) return fresh
        val trackId = resolveTrack(update.media, albumArtist, update.lastActiveAtMs)
        val previous = dao.findResumableSession(
            trackId = trackId,
            since = update.startedAtMs - rules.resumeWindowMs,
            minPosition = update.startPositionMs - rules.resumePositionToleranceMs,
            maxPosition = update.startPositionMs + rules.resumePositionToleranceMs
        ) ?: return fresh
        return Slot(
            rowId = previous.sessionId,
            media = update.media,
            baseListenedMs = previous.listenedMs,
            baseContentMs = previous.contentMs,
            basePauses = previous.pauseCount,
            baseSeeks = previous.seekCount
        )
    }

    /**
     * The song's own id. The file's URI identifies it; the metadata fingerprint is only used to
     * recognise a file that was re-indexed under a new URI, and only when exactly one stored song
     * matches and the file it was tied to is gone. Songs that merely share title, artist, album and
     * length (several "Bianca" in one album) are different songs and each gets its own id.
     */
    private suspend fun resolveTrack(media: PlayedMedia, albumArtist: String?, now: Long): Long {
        val sameUri = dao.findTracksByUri(media.uri).firstOrNull {
            TrackIdentity.isSameFile(it.title, it.artist, it.album, it.durationMs, media)
        }
        val existing = sameUri ?: reindexedTrack(media)
        if (existing != null) {
            refreshTrack(existing.trackId, media, albumArtist, now)
            return existing.trackId
        }
        val trackId = dao.insertTrack(trackEntity(0, media, albumArtist, firstSeenAt = now, updatedAt = now))
        dao.insertTrackArtists(credits(trackId, media.artist))
        return trackId
    }

    private suspend fun reindexedTrack(media: PlayedMedia): ListeningTrackEntity? {
        val matches = dao.findTracksByFingerprint(TrackIdentity.fingerprint(media.title, media.artist, media.album, media.durationMs))
        val orphans = matches.filter { it.songUri != media.uri && !fileExists(it.songUri) }
        // Ambiguous or still-present candidates: keep the songs apart rather than guess.
        return orphans.singleOrNull().takeIf { matches.size == orphans.size }
    }

    private fun fileExists(uri: String): Boolean = try {
        appContext.contentResolver.query(Uri.parse(uri), arrayOf(android.provider.BaseColumns._ID), null, null, null)
            ?.use { it.count > 0 } ?: false
    } catch (_: Exception) {
        false
    }

    private suspend fun refreshTrack(trackId: Long, media: PlayedMedia, albumArtist: String?, now: Long) {
        val stored = dao.findTrack(trackId) ?: return
        val duration = media.durationMs.takeIf { it > 0 } ?: stored.durationMs
        val updated = trackEntity(
            trackId, media.copy(durationMs = duration), albumArtist ?: stored.albumArtist,
            firstSeenAt = stored.firstSeenAt, updatedAt = now
        )
        dao.updateTrack(updated)
        if (stored.artist != updated.artist) {
            dao.deleteTrackArtists(trackId)
            dao.insertTrackArtists(credits(trackId, updated.artist))
        }
    }

    private fun trackEntity(trackId: Long, media: PlayedMedia, albumArtist: String?, firstSeenAt: Long, updatedAt: Long) =
        ListeningTrackEntity(
            trackId = trackId,
            songUri = media.uri,
            title = media.title,
            artist = media.artist,
            album = media.album,
            albumArtist = albumArtist,
            albumKey = TrackIdentity.albumKey(media.album, albumArtist, media.artist),
            durationMs = media.durationMs,
            fingerprint = TrackIdentity.fingerprint(media.title, media.artist, media.album, media.durationMs),
            firstSeenAt = firstSeenAt,
            updatedAt = updatedAt
        )

    private fun credits(trackId: Long, artist: String) = parseArtistCredits(artist).map {
        ListeningTrackArtistEntity(trackId, it.artistId, it.name, it.position)
    }

    private suspend fun addDaily(trackId: Long, atMs: Long, listenedMs: Long, plays: Int) {
        val date = Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val day = date.toEpochDay()
        dao.insertDaily(ListeningDailyEntity(day, trackId, date.year, date.monthValue, 0L, 0))
        dao.addToDaily(day, trackId, listenedMs, plays)
    }

    private fun localDay(atMs: Long): Long =
        Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private fun albumArtistFor(media: PlayedMedia): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, Uri.parse(media.uri))
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()?.takeIf(String::isNotEmpty)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
