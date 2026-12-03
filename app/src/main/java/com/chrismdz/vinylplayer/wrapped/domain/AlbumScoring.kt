package com.chrismdz.vinylplayer.wrapped.domain

import com.chrismdz.vinylplayer.data.artistIdentity
import kotlin.math.min

/** One listened song of a release with its valid plays in the period. */
data class AlbumTrackPlays(val track: TrackInfo, val plays: Int)

data class AlbumEvaluation(
    val eligible: Boolean,
    /** Different tracks with at least one valid play. */
    val distinctTracks: Int,
    /** Length of the release according to its tags, or null when they don't settle it. */
    val totalTracks: Int?,
    /** 1 when every played track was played equally often, near 0 when one takes everything. */
    val evenness: Double,
    val score: Double
)

/** Which releases count as listened albums, and how they compare. */
object AlbumScoring {
    private val variousArtists = setOf("various artists", "varios artistas", "various", "va")
    private val shortReleaseName = Regex("""(\s-\s(single|ep)|[(\[](single|ep)[)\]]|\sEP)\s*$""", RegexOption.IGNORE_CASE)
    private val excludedTypes = setOf("single", "ep", "compilation")

    /**
     * Splits the songs sharing an album key into releases: different release identifiers are
     * different editions. Songs without identifier join the only edition when there is just one.
     */
    fun <T> editions(items: List<T>, releaseId: (T) -> String?): Map<String?, List<T>> {
        val ids = items.mapNotNull(releaseId).distinct()
        return if (ids.size <= 1) mapOf(ids.firstOrNull() to items) else items.groupBy(releaseId)
    }

    fun evaluate(songs: List<AlbumTrackPlays>, methodology: WrappedMethodology): AlbumEvaluation {
        // Two files of the same song are one track of the album.
        val counts = songs
            .groupBy { (it.track.release.discNumber ?: 1) to artistIdentity(it.track.title) }
            .values.map { copies -> copies.sumOf { it.plays } }
            .filter { it > 0 }
        val distinct = counts.size
        val total = totalTracks(songs.map { it.track.release }, distinct)

        val required = if (total != null) {
            min((total * methodology.albumCoveragePercent + 99) / 100, methodology.albumEnoughTracks)
        } else {
            min(methodology.unknownTotalMinTracks, methodology.albumEnoughTracks)
        }
        val shortRelease = total != null && total <= methodology.shortReleaseMaxTracks
        val eligible = distinct >= required && !shortRelease && !excludedByTags(songs.map { it.track })

        if (distinct == 0) return AlbumEvaluation(false, 0, total, 0.0, 0.0)
        val plays = counts.sumOf { it.toDouble() }
        // Inverse Simpson index over the number of tracks: how many tracks the plays are really spread over.
        val evenness = plays * plays / counts.sumOf { it.toDouble() * it } / distinct
        val cap = methodology.trackPlaysCapOverMedian * median(counts)
        val volume = counts.sumOf { min(it.toDouble(), cap) }
        val coverage = if (total != null) distinct.toDouble() / total else methodology.unknownTotalCoverage
        val score = volume *
            (methodology.evennessFloor + (1 - methodology.evennessFloor) * evenness) *
            (methodology.coverageFloor + (1 - methodology.coverageFloor) * coverage)
        return AlbumEvaluation(eligible, distinct, total, evenness, score)
    }

    /**
     * Only what the tags state. A multi-disc release needs the total of every disc, and totals that
     * contradict what was played are discarded.
     */
    fun totalTracks(infos: List<ReleaseInfo>, distinctPlayed: Int): Int? {
        val byDisc = infos.groupBy { it.discNumber ?: 1 }
        val discTotal = mostCommon(infos.mapNotNull { it.discTotal })
        val discs = maxOf(discTotal ?: 1, byDisc.keys.maxOrNull() ?: 1)
        if (discs > 1 && discTotal != discs) return null
        var sum = 0
        for (disc in 1..discs) {
            val onDisc = byDisc[disc].orEmpty()
            val tracks = mostCommon(onDisc.mapNotNull { it.trackTotal }) ?: return null
            if (onDisc.any { (it.trackNumber ?: 0) > tracks }) return null
            sum += tracks
        }
        return sum.takeIf { it >= distinctPlayed }
    }

    private fun excludedByTags(tracks: List<TrackInfo>): Boolean = tracks.any { track ->
        track.release.compilation ||
            track.release.releaseType?.split(Regex("[^a-z]+"))?.any { it in excludedTypes } == true ||
            track.albumArtist?.let(::artistIdentity) in variousArtists ||
            shortReleaseName.containsMatchIn(track.album)
    }

    /** The most repeated value; between equally repeated ones, the largest. */
    private fun mostCommon(values: List<Int>): Int? = values.groupingBy { it }.eachCount().entries
        .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })?.key

    private fun median(values: List<Int>): Double {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle].toDouble() else (sorted[middle - 1] + sorted[middle]) / 2.0
    }
}
