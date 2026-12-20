package com.chrismdz.vinylplayer.wrapped.domain

import com.chrismdz.vinylplayer.data.AliasMap
import com.chrismdz.vinylplayer.data.consolidateAlbumArtists

/** Every ranking rule of Vinyl Wrapped. All screens and cards read the results of this object. */
object WrappedCalculator {
    const val MAX_RANKING = 20
    private const val ARTIST_TOP_SONGS = 5

    /** Slack after 1 January for the history to count as covering a previous year. A week gets none. */
    private const val COVERAGE_SLACK_DAYS = 30L

    private class Tally {
        /** Weighted credit in [ArtistRoles.UNITS_PER_PLAY] units; only artists use it. */
        var units = 0L
        var listenedMs = 0L
        var plays = 0
        /** Plays of songs on which the artist is the main one; only artists use it. */
        var primaryPlays = 0
        var firstHeardMs = Long.MAX_VALUE
        val monthlyMs = LongArray(12)

        fun add(row: MonthlyTotal) {
            listenedMs += row.listenedMs
            plays += row.plays
            monthlyMs[row.month - 1] += row.listenedMs
            row.firstHeardMs?.let { firstHeardMs = minOf(firstHeardMs, it) }
        }
    }

    fun period(
        rows: List<MonthlyTotal>,
        tracks: Map<Long, TrackInfo>,
        methodology: WrappedMethodology = WrappedMethodology.DEFAULT,
        aliases: AliasMap = AliasMap.EMPTY
    ): PeriodStats {
        val valid = rows.filter { it.month in 1..12 && it.trackId in tracks }
        val total = valid.sumOf { it.listenedMs }
        val songTallies = LinkedHashMap<Long, Tally>()
        val artistTallies = LinkedHashMap<String, Tally>()
        val artistNames = HashMap<String, String>()
        val artistSongs = HashMap<String, LinkedHashSet<Long>>()
        val albumSongs = LinkedHashMap<String, LinkedHashSet<Long>>()
        val trackCredits = HashMap<Long, Pair<List<CreditedArtist>, Map<String, Long>>>()

        valid.forEach { row ->
            val track = tracks.getValue(row.trackId)
            songTallies.getOrPut(row.trackId) { Tally() }.add(row)
            // Each play is divided between the credited artists; real plays and time are counted whole.
            val (credits, shares) = trackCredits.getOrPut(row.trackId) {
                ArtistRoles.unify(ArtistRoles.resolve(track), aliases).let { it to ArtistRoles.split(it, methodology) }
            }
            credits.forEach { credit ->
                val artist = credit.artist
                val tally = artistTallies.getOrPut(artist.key) { Tally() }
                tally.add(row)
                tally.units += shares.getValue(artist.key) * row.plays
                if (credit.role == ArtistRole.PRIMARY) tally.primaryPlays += row.plays
                artistNames.putIfAbsent(artist.key, artist.name)
                artistSongs.getOrPut(artist.key) { LinkedHashSet() }.add(row.trackId)
            }
            track.albumKey?.let { albumSongs.getOrPut(it) { LinkedHashSet() }.add(row.trackId) }
        }

        fun share(ms: Long): Float = if (total > 0) (ms.toDouble() / total).toFloat() else 0f

        val songOrder = compareByDescending<Pair<TrackInfo, Tally>> { it.second.plays }
            .thenByDescending { it.second.listenedMs }
            .thenBy { it.second.firstHeardMs }
            .thenBy { it.first.trackId }

        fun rankSongs(ids: Collection<Long>, limit: Int): List<RankedSong> = ids
            .map { tracks.getValue(it) to songTallies.getValue(it) }
            .filter { it.second.plays > 0 }
            .sortedWith(songOrder)
            .take(limit)
            .mapIndexed { index, (track, tally) ->
                RankedSong(
                    index + 1, track, tally.plays, tally.listenedMs, share(tally.listenedMs), tally.monthlyMs.toList(),
                    tally.firstHeardMs.takeIf { it != Long.MAX_VALUE }
                )
            }

        val artists = artistTallies.entries
            .filter { it.value.plays > 0 }
            .sortedWith(
                compareByDescending<Map.Entry<String, Tally>> { it.value.units }
                    .thenByDescending { it.value.primaryPlays }
                    .thenByDescending { it.value.listenedMs }
                    .thenBy { it.value.firstHeardMs }
                    .thenBy { it.key }
            )
            .take(MAX_RANKING)
            .mapIndexed { index, (key, tally) ->
                // An artist's songs keep their place among that artist's songs, not the global one.
                RankedArtist(
                    index + 1, ArtistRef(key, artistNames.getValue(key)),
                    tally.units.toDouble() / ArtistRoles.UNITS_PER_PLAY, tally.plays, tally.listenedMs,
                    share(tally.listenedMs), tally.monthlyMs.toList(),
                    rankSongs(artistSongs.getValue(key), ARTIST_TOP_SONGS),
                    artistSongs.getValue(key).toList()
                )
            }

        class Release(val key: String, val ids: List<Long>, val tally: Tally, val evaluation: AlbumEvaluation)

        val releases = albumSongs.entries.flatMap { (albumKey, ids) ->
            AlbumScoring.editions(ids.toList()) { tracks.getValue(it).release.releaseId }.map { (releaseId, songs) ->
                val tally = Tally()
                songs.forEach { id ->
                    val song = songTallies.getValue(id)
                    tally.listenedMs += song.listenedMs
                    tally.plays += song.plays
                    for (month in 0 until 12) tally.monthlyMs[month] += song.monthlyMs[month]
                }
                val played = songs.map { AlbumTrackPlays(tracks.getValue(it), songTallies.getValue(it).plays) }
                val key = if (releaseId == null) albumKey else "$albumKey\u001F$releaseId"
                Release(key, songs, tally, AlbumScoring.evaluate(played, methodology))
            }
        }

        val albums = releases
            .filter { it.evaluation.eligible }
            .sortedWith(
                compareByDescending<Release> { it.evaluation.score }
                    .thenByDescending { it.tally.plays }
                    .thenByDescending { it.tally.listenedMs }
                    .thenBy { it.key }
            )
            .take(MAX_RANKING)
            .mapIndexed { index, release ->
                val tally = release.tally
                val songs = release.ids
                    .sortedByDescending { songTallies.getValue(it).listenedMs }
                    .map { tracks.getValue(it) }
                val artistLabel = songs.firstNotNullOfOrNull { it.albumLabel }
                    ?: songs.firstNotNullOfOrNull { it.albumArtist?.takeIf(String::isNotBlank) }
                    ?: consolidateAlbumArtists(songs.map { it.artist }).primaryArtist
                    ?: "Artista desconocido"
                RankedAlbum(
                    index + 1, release.key, songs.first().album, artistLabel, release.evaluation.score,
                    release.evaluation.distinctTracks, release.evaluation.totalTracks, tally.plays,
                    tally.listenedMs, share(tally.listenedMs), tally.monthlyMs.toList(), songs
                )
            }

        return PeriodStats(
            listenedMs = total,
            plays = valid.sumOf { it.plays },
            distinctSongs = songTallies.size,
            songs = rankSongs(songTallies.keys, MAX_RANKING),
            artists = artists,
            albums = albums,
            artistCount = artistTallies.values.count { it.plays > 0 }
        )
    }

    /**
     * The summary of [span] from the history of its days only. Weeks and years are ranked by the
     * very same rules; they differ in the stretch of time and in how it is broken down.
     */
    fun summary(
        span: WrappedPeriod,
        rows: List<MonthlyTotal>,
        tracks: Map<Long, TrackInfo>,
        dayTotals: List<DayRecord>,
        firstListen: FirstListen? = null,
        comparison: Comparison? = null,
        recordingSinceDay: Long? = null,
        songDays: Map<Long, List<Long>> = emptyMap(),
        previous: PreviousFigures? = null,
        methodology: WrappedMethodology = WrappedMethodology.DEFAULT,
        aliases: AliasMap = AliasMap.EMPTY
    ): WrappedSummary {
        val byMonth = rows.groupBy { it.month }
        val months = if (span.isWeekly) emptyList() else {
            (span.start.monthValue..span.lastDay.monthValue).map { MonthStats(it, period(byMonth[it].orEmpty(), tracks, methodology, aliases)) }
        }
        val busiest = months.filter { it.stats.listenedMs > 0 }
            // maxBy keeps the first of equal values: the earliest month wins a tie.
            .maxByOrNull { it.stats.listenedMs }?.month
        val inPeriod = dayTotals.filter { it.epochDay in span.epochDays }.sortedBy { it.epochDay }
        val days = if (!span.isWeekly) emptyList() else {
            val totals = inPeriod.associate { it.epochDay to it.listenedMs }
            span.epochDays.map { DayRecord(it, totals[it] ?: 0L) }
        }
        return WrappedSummary(
            period = span,
            total = period(rows, tracks, methodology, aliases),
            months = months,
            busiestMonth = busiest,
            firstListen = firstListen,
            comparison = comparison,
            recordingSinceDay = recordingSinceDay,
            heard = rows.map { it.trackId }.distinct().mapNotNull(tracks::get),
            recordDay = inPeriod.filter { it.listenedMs > 0 }.maxByOrNull { it.listenedMs },
            days = days,
            songDays = songDays,
            previous = previous,
            methodology = methodology.stamp
        )
    }

    /** The figures of the period before, or null if nothing was listened in it. */
    fun previousFigures(stats: PeriodStats, listenedDays: Int, complete: Boolean): PreviousFigures? =
        if (stats.isEmpty) null else PreviousFigures(
            stats.listenedMs, stats.plays, stats.distinctSongs, stats.artistCount, listenedDays,
            stats.artists.firstOrNull()?.artist?.name, stats.songs.firstOrNull()?.track?.title, complete
        )

    /** Days of the previous period that [period] can be compared with, or null if the history doesn't cover them. */
    fun comparisonRange(period: WrappedPeriod, firstRecordedDay: Long?): LongRange? {
        if (firstRecordedDay == null) return null
        val previous = WrappedCalendar.previous(period)
        val slack = if (period.isWeekly) 0L else COVERAGE_SLACK_DAYS
        if (firstRecordedDay > previous.start.toEpochDay() + slack) return null
        return previous.epochDays
    }
}
