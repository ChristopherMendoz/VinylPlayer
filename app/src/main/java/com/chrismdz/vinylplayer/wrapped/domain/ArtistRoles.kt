package com.chrismdz.vinylplayer.wrapped.domain

import com.chrismdz.vinylplayer.data.AliasMap
import com.chrismdz.vinylplayer.data.artistIdentity
import com.chrismdz.vinylplayer.data.parseArtistCredits
import kotlin.math.roundToLong

enum class ArtistRole { PRIMARY, COLLABORATOR, FEATURED }

data class CreditedArtist(val artist: ArtistRef, val role: ArtistRole)

/** Who takes part in a song, in which role, and how one play is divided between them. */
object ArtistRoles {
    /** Credit of one whole play. Integers keep sums exact and ties deterministic. */
    const val UNITS_PER_PLAY = 1_000_000L

    /** What MediaStore reports for files without an artist tag; not an artist to rank. */
    private const val UNKNOWN_ARTIST_KEY = "<unknown>"

    private const val MARKER = "(?:featuring|feat\\.?|ft\\.)"
    private val inArtistTag = Regex("""\s+[(\[]?\s*$MARKER\s+""", RegexOption.IGNORE_CASE)
    private val bracketedInTitle = Regex("""[(\[]\s*$MARKER\s+([^)\]]+)[)\]]""", RegexOption.IGNORE_CASE)
    private val trailingInTitle = Regex("""\s(?:featuring|feat\.|ft\.)\s+([^(\[]+?)(?:\s+-\s.*)?\s*(?:[(\[].*)?$""", RegexOption.IGNORE_CASE)

    /**
     * Roles come from "feat." marks in the artist tag or the title. The main artist is the one the
     * album-artist tag names among the unmarked ones, or else the first one written in the file.
     */
    fun resolve(track: TrackInfo): List<CreditedArtist> {
        val credited = LinkedHashMap<String, ArtistRef>()
        val featured = HashSet<String>()
        val guestLists = mutableListOf<String>()

        fun add(name: String): String? {
            val clean = name.trim()
            val key = artistIdentity(clean)
            if (key.isEmpty() || key == UNKNOWN_ARTIST_KEY || key == "artista desconocido") return null
            credited.putIfAbsent(key, ArtistRef(key, clean))
            return key
        }

        track.artists.forEach { ref ->
            val parts = ref.name.split(inArtistTag, limit = 2)
            if (parts.size == 1) {
                if (ref.key != UNKNOWN_ARTIST_KEY) credited.putIfAbsent(ref.key, ref)
            } else {
                add(parts[0])
                guestLists += parts[1].trimEnd(')', ']', ' ')
                // Everything written after the mark is a guest too, including later comma entries.
                track.artists.dropWhile { it != ref }.drop(1).forEach { guestLists += it.name.trimEnd(')', ']', ' ') }
            }
        }
        (bracketedInTitle.find(track.title) ?: trailingInTitle.find(track.title))?.let { guestLists += it.groupValues[1] }

        guestLists.flatMap { it.split(',') }.forEach { entry ->
            // "A & B" is two guests, unless the song already credits an artist with that very name.
            val names = if (artistIdentity(entry) in credited) listOf(entry) else entry.split(" & ")
            names.forEach { name -> add(name)?.let(featured::add) }
        }
        // A later comma entry may carry the mark's closing bracket; it is already listed without it.
        credited.keys.filter { key -> key.endsWith(")") && key.dropLast(1) in credited }.forEach(credited::remove)

        val unmarked = credited.keys.filterNot { it in featured }
        val albumOwners = parseArtistCredits(track.albumArtist).map { it.artistId }
        val primary = albumOwners.firstOrNull { it in unmarked } ?: unmarked.firstOrNull() ?: credited.keys.firstOrNull()

        return credited.values
            .map { ref ->
                val role = when (ref.key) {
                    primary -> ArtistRole.PRIMARY
                    in featured -> ArtistRole.FEATURED
                    else -> ArtistRole.COLLABORATOR
                }
                CreditedArtist(ref, role)
            }
            .sortedBy { it.role != ArtistRole.PRIMARY }
    }

    /**
     * Credits under names of one identity become a single one, with the strongest of their roles, so
     * a play is never counted twice for the same person.
     */
    fun unify(credits: List<CreditedArtist>, aliases: AliasMap): List<CreditedArtist> = credits
        .groupBy { aliases.mainId(it.artist.key) }
        .map { (id, group) ->
            val main = aliases.main(id)
            val artist = if (main != null) ArtistRef(main.artistId, main.name) else group.first().artist
            CreditedArtist(artist, group.minOf { it.role })
        }
        .sortedBy { it.role != ArtistRole.PRIMARY }

    /** Units of one play for each artist of [credits]; they always add up to [UNITS_PER_PLAY]. */
    fun split(credits: List<CreditedArtist>, methodology: WrappedMethodology): Map<String, Long> {
        if (credits.isEmpty()) return emptyMap()
        val primary = credits.firstOrNull { it.role == ArtistRole.PRIMARY } ?: credits.first()
        val others = credits.filter { it.artist.key != primary.artist.key }
        fun weight(role: ArtistRole) =
            if (role == ArtistRole.FEATURED) methodology.featuredWeight else methodology.collaboratorWeight
        val totalWeight = others.sumOf { weight(it.role) }
        val pool = ((1.0 - methodology.primaryArtistShare) * UNITS_PER_PLAY).roundToLong()
        val shares = others.associate { it.artist.key to (pool * weight(it.role) / totalWeight).toLong() }
        // The main artist keeps the rounding remainder.
        return shares + (primary.artist.key to UNITS_PER_PLAY - shares.values.sum())
    }
}
