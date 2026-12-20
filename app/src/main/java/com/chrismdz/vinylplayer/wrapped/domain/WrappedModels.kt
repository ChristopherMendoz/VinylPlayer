package com.chrismdz.vinylplayer.wrapped.domain

data class ArtistRef(val key: String, val name: String)

/** A song of the listening history. */
data class TrackInfo(
    val trackId: Long,
    val uri: String,
    val title: String,
    /** Raw artist metadata, as shown in the library. */
    val artist: String,
    val album: String,
    val albumArtist: String?,
    val albumKey: String?,
    val durationMs: Long,
    /** Credits as parsed from the artist tag, in the file's order. */
    val artists: List<ArtistRef>,
    val release: ReleaseInfo = ReleaseInfo(),
    /** Who the user says the album is by; only used while a summary is being built. */
    val albumLabel: String? = null
)

/** Listening of one song in one month (1–12) of the period being summarised. */
data class MonthlyTotal(
    val month: Int,
    val trackId: Long,
    val listenedMs: Long,
    val plays: Int,
    /** First time the song was heard in that month of the period; null if unknown. */
    val firstHeardMs: Long? = null
)

data class RankedSong(
    val position: Int,
    val track: TrackInfo,
    val plays: Int,
    val listenedMs: Long,
    /** Share of the period's listening time, 0–1. */
    val share: Float,
    /** Listening per month, index 0 = January. */
    val monthlyMs: List<Long>,
    /** First listen within the period, whatever happened before it. */
    val firstHeardMs: Long? = null
)

data class RankedArtist(
    val position: Int,
    val artist: ArtistRef,
    /** Weighted plays, by role: what the ranking is ordered by. */
    val credit: Double,
    /** Valid plays of songs that credit the artist, in any role. */
    val plays: Int,
    val listenedMs: Long,
    /** Share of the period's listening time in which the artist was credited. Shares overlap. */
    val share: Float,
    val monthlyMs: List<Long>,
    val topSongs: List<RankedSong>,
    /** Every song of the period that credits the artist. */
    val trackIds: List<Long> = emptyList()
)

data class RankedAlbum(
    val position: Int,
    val key: String,
    val name: String,
    val artistLabel: String,
    /** What the ranking is ordered by; see [AlbumScoring]. */
    val score: Double,
    val distinctTracks: Int,
    /** Null when the files don't say how many tracks the release has. */
    val totalTracks: Int?,
    val plays: Int,
    val listenedMs: Long,
    val share: Float,
    val monthlyMs: List<Long>,
    /** The album's listened songs, most listened first; their files provide the cover. */
    val tracks: List<TrackInfo>
)

data class PeriodStats(
    val listenedMs: Long,
    val plays: Int,
    val distinctSongs: Int,
    val songs: List<RankedSong>,
    val artists: List<RankedArtist>,
    val albums: List<RankedAlbum>,
    /** Every credited artist with a valid play, beyond those that fit in the ranking. */
    val artistCount: Int = artists.size
) {
    val isEmpty: Boolean get() = listenedMs <= 0L
}

data class MonthStats(val month: Int, val stats: PeriodStats)

/** The listening of one calendar day. */
data class DayRecord(val epochDay: Long, val listenedMs: Long)

data class FirstListen(val track: TrackInfo, val startedAtMs: Long)

/** The previous period. Present only when the history covers it and it has listening. */
data class Comparison(val previousListenedMs: Long)

/** What the period before added up to. */
data class PreviousFigures(
    val listenedMs: Long,
    val plays: Int,
    val distinctSongs: Int,
    val artistCount: Int,
    val days: Int,
    val topArtist: String?,
    val topSong: String?,
    /** False when the history doesn't cover that whole period, so the two are not on equal terms. */
    val complete: Boolean
)

/** The summary of one period, weekly or yearly. Once published it is stored and never recomputed. */
data class WrappedSummary(
    val period: WrappedPeriod,
    val total: PeriodStats,
    /** The months of a year; empty for a week. */
    val months: List<MonthStats>,
    /** Month number, or null for a week or when nothing was listened. */
    val busiestMonth: Int?,
    /** Only of a year. */
    val firstListen: FirstListen?,
    val comparison: Comparison?,
    /** Epoch day of the oldest record of the whole history. */
    val recordingSinceDay: Long?,
    /** Every song with a recorded listen in the period, ranked or not: the pool of the ambient music. */
    val heard: List<TrackInfo> = emptyList(),
    /** The day with the most listening. */
    val recordDay: DayRecord? = null,
    /** The seven days of a week, silent ones included; empty for a year. */
    val days: List<DayRecord> = emptyList(),
    /** Epoch days on which each song was heard. */
    val songDays: Map<Long, List<Long>> = emptyMap(),
    /** The week or year before, if anything was listened in it. */
    val previous: PreviousFigures? = null,
    /** [WrappedMethodology.stamp] of the rules that ranked this summary. */
    val methodology: String = WrappedMethodology.DEFAULT.stamp
) {
    /**
     * Whether the top artists get their full experience. A year needs enough different artists; a
     * week shows whoever there is. It never changes positions or scores.
     */
    val hasFullArtistTop: Boolean
        get() = isWeekly || total.artistCount >= WrappedMethodology.DEFAULT.minArtistsForYear

    val year: Int get() = period.year
    val isWeekly: Boolean get() = period.isWeekly

    /** The different days on which any of the songs was heard. */
    fun daysWith(trackIds: Collection<Long>): Set<Long> = trackIds.flatMapTo(HashSet()) { songDays[it].orEmpty() }
}
