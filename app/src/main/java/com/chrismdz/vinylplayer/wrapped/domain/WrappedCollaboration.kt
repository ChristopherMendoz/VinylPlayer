package com.chrismdz.vinylplayer.wrapped.domain

import com.chrismdz.vinylplayer.data.AlbumCollaboration
import com.chrismdz.vinylplayer.data.AlbumType
import com.chrismdz.vinylplayer.data.Collaboration
import com.chrismdz.vinylplayer.data.artistIdentity
import com.chrismdz.vinylplayer.data.parseArtistCredits

/**
 * Makes the songs of an album the user described count as one release. Only how the history is read
 * changes: what was recorded stays as it is, and so do published summaries.
 */
fun TrackInfo.describedBy(collaboration: Collaboration): TrackInfo {
    val config: AlbumCollaboration = collaboration.albums[album] ?: return this
    if (albumKey == null) return this
    val key = "${artistIdentity(album)}\u001Fcurated:${config.albumId}"
    return when (config.type) {
        AlbumType.SOLO -> this
        // Compilations are left out of the album ranking, as the ones tagged as such already are.
        AlbumType.COMPILATION -> copy(albumKey = key, albumLabel = config.label, release = release.copy(compilation = true))
        AlbumType.COLLABORATIVE -> {
            val aliases = collaboration.aliases
            val participants = (config.creditedIds + config.members.map { it.artistId }).mapTo(HashSet(), aliases::mainId)
            // An unrelated album that happens to share the title keeps its own identity.
            val related = ArtistRoles.resolve(this).any { aliases.mainId(it.artist.key) in participants } ||
                parseArtistCredits(albumArtist).any { aliases.mainId(it.artistId) in participants }
            if (related) copy(albumKey = key, albumLabel = config.label) else this
        }
    }
}
