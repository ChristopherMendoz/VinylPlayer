package com.chrismdz.vinylplayer.wrapped.domain

/**
 * Tunable numbers of the rankings. They are VinylPlayer's own: Spotify describes weighting artists
 * by role and scoring albums by frequency and distribution, but publishes no formula.
 */
data class WrappedMethodology(
    /** Part of a play that goes to the main artist when a song credits several. */
    val primaryArtistShare: Double = 0.70,
    /** Different artists with a valid play that a year needs for its full top-artists experience. */
    val minArtistsForYear: Int = 5,
    /** Relative weights inside the remaining part, for co-artists and for featured guests. */
    val collaboratorWeight: Double = 1.0,
    val featuredWeight: Double = 0.75,
    /** An album qualifies with this percentage of its tracks played... */
    val albumCoveragePercent: Int = 70,
    /** ...or with this many different tracks, however long it is. */
    val albumEnoughTracks: Int = 15,
    /** Releases with at most this many tracks are treated as singles or EPs. */
    val shortReleaseMaxTracks: Int = 6,
    /** Different tracks needed when the files don't say how long the album is. */
    val unknownTotalMinTracks: Int = 7,
    /** Coverage assumed by the score, never shown, when the total is unknown. */
    val unknownTotalCoverage: Double = 0.70,
    /** A track counts at most this many times the album's median plays per track. */
    val trackPlaysCapOverMedian: Double = 3.0,
    /** Part of the score that doesn't depend on how evenly the tracks were played. */
    val evennessFloor: Double = 0.5,
    /** Part of the score that doesn't depend on how much of the album was explored. */
    val coverageFloor: Double = 0.5
) {
    init {
        require(primaryArtistShare > 0.5 && primaryArtistShare < 1.0) { "The main artist must outweigh all guests together" }
        require(featuredWeight > 0 && collaboratorWeight >= featuredWeight)
        require(minArtistsForYear > 0)
        require(albumCoveragePercent in 1..100 && albumEnoughTracks > 0)
        require(unknownTotalMinTracks > shortReleaseMaxTracks)
        require(trackPlaysCapOverMedian >= 1.0)
        require(evennessFloor in 0.0..1.0 && coverageFloor in 0.0..1.0 && unknownTotalCoverage in 0.0..1.0)
    }

    /**
     * Names the rules a summary was ranked with; stored in it, so summaries made under different
     * rules can be told apart. Raise [VERSION] when an ordering rule changes.
     */
    val stamp: String get() = "v$VERSION;primary=$primaryArtistShare;collaborator=$collaboratorWeight;featured=$featuredWeight"

    companion object {
        /** 2: ties are settled by primary-artist plays and by the first listen of the period. */
        const val VERSION = 2
        val DEFAULT = WrappedMethodology()
    }
}
