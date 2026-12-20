package com.chrismdz.vinylplayer.wrapped.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.chrismdz.vinylplayer.data.Collaboration
import com.chrismdz.vinylplayer.data.VinylDatabase
import com.chrismdz.vinylplayer.data.collaboration
import com.chrismdz.vinylplayer.listening.data.ListeningReleaseEntity
import com.chrismdz.vinylplayer.listening.data.ListeningTrackArtistEntity
import com.chrismdz.vinylplayer.listening.data.ListeningTrackEntity
import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.Comparison
import com.chrismdz.vinylplayer.wrapped.domain.DayRecord
import com.chrismdz.vinylplayer.wrapped.domain.FirstHeard
import com.chrismdz.vinylplayer.wrapped.domain.FirstListen
import com.chrismdz.vinylplayer.wrapped.domain.MonthlyTotal
import com.chrismdz.vinylplayer.wrapped.domain.PreviousFigures
import com.chrismdz.vinylplayer.wrapped.domain.ReleaseInfo
import com.chrismdz.vinylplayer.wrapped.domain.SessionStart
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalculator
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedPeriod
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.domain.describedBy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Publishes the summaries of finished periods and serves them. The history is only read; what a
 * summary said when it was published is stored and shown unchanged from then on.
 */
class WrappedRepository(context: Context) {
    private val database = VinylDatabase.get(context)
    private val history = database.listeningDao()
    private val snapshots = database.wrappedSnapshotDao()
    private val collaborationDao = database.collaborationDao()
    private val releaseSync = ReleaseInfoSync(context, history)

    /**
     * Stores every published period that has listening and no summary yet, however long the app was
     * not opened. Safe to call at any time and from anywhere in the process.
     */
    suspend fun publishPending(today: LocalDate = LocalDate.now()) = lock.withLock {
        withContext(Dispatchers.Default) {
            val day = today.toEpochDay()
            val stored = snapshots.headers()
            // A summary of a period that is still running can only come from a clock that was ahead.
            // It is incomplete, so it is discarded and published again when the period really ends.
            val premature = stored.filter { day >= it.startDay && day < it.endDay }.map { it.id }
            premature.forEach { snapshots.delete(it) }
            val known = stored.mapTo(HashSet()) { it.id } - premature.toSet()
            val missing = WrappedCalendar.finishedPeriods(history.recordedDays(), today).filter { it.id !in known }
            if (missing.isEmpty()) return@withContext
            syncReleases(missing.minOf { it.start.toEpochDay() }, missing.maxOf { it.end.toEpochDay() })
            missing.forEach { period ->
                ensureActive()
                try {
                    val summary = database.withTransaction { build(period) }
                    if (!summary.total.isEmpty) snapshots.insert(WrappedSnapshotCodec.encode(summary, System.currentTimeMillis()))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // The others are still published; this one is tried again next time.
                    Log.w(TAG, "No se pudo publicar ${period.id}", error)
                }
            }
        }
    }

    /** The summaries visible on [today], newest period first, the one still counting included. */
    suspend fun entries(today: LocalDate = LocalDate.now()): List<WrappedEntry> = withContext(Dispatchers.Default) {
        val live = WrappedCalendar.livePeriod(today)?.let { buildLive(it) }?.toLiveEntry()
        val stored = snapshots.headers().filter { it.publishDay <= today.toEpochDay() && it.id != live?.period?.id }
            .map { it.toEntry() }
        (stored + listOfNotNull(live)).sortedByDescending { it.period.end }
    }

    /** A stored summary exactly as it was, or the one still counting as of now; null if there is none. */
    suspend fun summary(id: String, today: LocalDate = LocalDate.now()): WrappedSummary? = withContext(Dispatchers.Default) {
        val live = WrappedCalendar.livePeriod(today)
        if (live?.id == id) buildLive(live) else snapshots.find(id)?.let(WrappedSnapshotCodec::decode)
    }

    private suspend fun buildLive(period: WrappedPeriod): WrappedSummary? {
        syncReleases(period.start.toEpochDay(), period.end.toEpochDay())
        return database.withTransaction { build(period) }.takeIf { !it.total.isEmpty }
    }

    suspend fun hasHistory(): Boolean = history.firstRecordedDay() != null

    private suspend fun syncReleases(fromDay: Long, untilDay: Long) {
        try {
            releaseSync.sync(history.tracksBetween(fromDay, untilDay), history.releaseInfoBetween(fromDay, untilDay))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Without the tags the albums fall back to the rules for unknown totals.
        }
    }

    /** The songs heard in `[from, until)` and what each one added up to, month by month. */
    private suspend fun read(
        from: Long,
        until: Long,
        collaboration: Collaboration
    ): Pair<Map<Long, TrackInfo>, List<MonthlyTotal>> {
        val artists = history.artistsBetween(from, until).groupBy { it.trackId }
        val releases = history.releaseInfoBetween(from, until).associateBy { it.trackId }
        val tracks = history.tracksBetween(from, until)
            .associate { it.trackId to it.toInfo(artists[it.trackId].orEmpty(), releases[it.trackId]).describedBy(collaboration) }
        val zone = ZoneId.systemDefault()
        val firsts = FirstHeard.byMonth(
            history.listeningDays(from, until).map { it.trackId to it.epochDay },
            history.sessionStarts(from, until).map { SessionStart(it.trackId, it.epochDay, it.startedAt) },
            dayStartMs = { LocalDate.ofEpochDay(it).atStartOfDay(zone).toInstant().toEpochMilli() }
        )
        val rows = history.monthTotals(from, until)
            .map { MonthlyTotal(it.month, it.trackId, it.listenedMs, it.playCount, firsts[it.month to it.trackId]) }
        return tracks to rows
    }

    private suspend fun previousOf(period: WrappedPeriod, recordingSince: Long?, collaboration: Collaboration): PreviousFigures? {
        val previous = WrappedCalendar.previous(period)
        val from = previous.start.toEpochDay()
        val until = previous.end.toEpochDay()
        val (tracks, rows) = read(from, until, collaboration)
        return WrappedCalculator.previousFigures(
            WrappedCalculator.period(rows, tracks, aliases = collaboration.aliases),
            listenedDays = history.dayTotals(from, until).count { it.totalMs > 0 },
            complete = WrappedCalculator.comparisonRange(period, recordingSince) != null
        )
    }

    private suspend fun build(period: WrappedPeriod): WrappedSummary {
        val from = period.start.toEpochDay()
        val until = period.end.toEpochDay()
        val collaboration = collaborationDao.collaboration()
        val (tracks, rows) = read(from, until, collaboration)

        val first = if (period.isWeekly) null else history.firstSession(from, until)?.let { session ->
            // A session started on 31 December may belong to a song with no row in this year.
            val track = tracks[session.trackId]
                ?: history.findTrack(session.trackId)?.toInfo(history.artistsOfTrack(session.trackId), null)
            track?.let { FirstListen(it, session.startedAt) }
        }
        val recordingSince = history.firstRecordedDay()
        val comparison = WrappedCalculator.comparisonRange(period, recordingSince)?.let { range ->
            history.listenedBetween(range.first, range.last).takeIf { it > 0 }?.let(::Comparison)
        }
        return WrappedCalculator.summary(
            period, rows, tracks,
            dayTotals = history.dayTotals(from, until).map { DayRecord(it.epochDay, it.totalMs) },
            firstListen = first,
            comparison = comparison,
            recordingSinceDay = recordingSince,
            songDays = history.listeningDays(from, until).groupBy({ it.trackId }, { it.epochDay }),
            previous = previousOf(period, recordingSince, collaboration),
            aliases = collaboration.aliases
        )
    }

    private fun ListeningTrackEntity.toInfo(artists: List<ListeningTrackArtistEntity>, release: ListeningReleaseEntity?) = TrackInfo(
        trackId = trackId,
        uri = songUri,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        albumKey = albumKey,
        durationMs = durationMs,
        artists = artists.sortedBy { it.position }.map { ArtistRef(it.artistKey, it.name) },
        release = release?.let {
            ReleaseInfo(it.trackNumber, it.discNumber, it.trackTotal, it.discTotal, it.releaseId, it.releaseType, it.compilation)
        } ?: ReleaseInfo()
    )

    private companion object {
        const val TAG = "WrappedRepository"

        /** One publisher at a time in the process: the app and the background worker share it. */
        val lock = Mutex()
    }
}
