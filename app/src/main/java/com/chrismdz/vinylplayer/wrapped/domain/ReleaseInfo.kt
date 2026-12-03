package com.chrismdz.vinylplayer.wrapped.domain

/** What a file's tags say about the release it belongs to. Null means the tag is missing. */
data class ReleaseInfo(
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    /** Tracks on this file's disc. */
    val trackTotal: Int? = null,
    val discTotal: Int? = null,
    val releaseId: String? = null,
    val releaseType: String? = null,
    val compilation: Boolean = false
) {
    companion object {
        /** Builds the info from raw tag texts; numbers may come as "3/12". */
        fun fromTags(
            track: String?,
            trackTotal: String?,
            disc: String?,
            discTotal: String?,
            releaseId: String?,
            releaseType: String?,
            compilation: String?
        ): ReleaseInfo = ReleaseInfo(
            trackNumber = number(track?.substringBefore('/')),
            discNumber = number(disc?.substringBefore('/')),
            trackTotal = number(trackTotal) ?: number(track?.substringAfter('/', "")),
            discTotal = number(discTotal) ?: number(disc?.substringAfter('/', "")),
            releaseId = releaseId?.trim()?.lowercase()?.takeIf(String::isNotEmpty),
            releaseType = releaseType?.trim()?.lowercase()?.takeIf(String::isNotEmpty),
            compilation = compilation?.trim()?.lowercase() in setOf("1", "true", "yes")
        )

        private fun number(text: String?): Int? = text?.trim()?.toIntOrNull()?.takeIf { it in 1..999 }
    }
}
