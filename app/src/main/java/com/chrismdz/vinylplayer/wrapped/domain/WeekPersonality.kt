package com.chrismdz.vinylplayer.wrapped.domain

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One thing that can be said about a week, always backed by its figures. */
data class WeekTrait(val title: String, val detail: String)

/** The conclusions of a week. Nothing is guessed: no genres, no moods, no comparison with others. */
object WeekPersonality {
    const val MIN_PLAYS = 5
    private const val MAX_TRAITS = 3
    private const val DOMINANT_ARTIST = 0.4f
    private const val REPEATED_PLAYS = 5
    private const val ALBUM_SHARE = 0.3f
    private const val DOMINANT_DAY = 0.5
    private const val VARIED_ARTISTS = 8
    private const val VARIED_TOP_SHARE = 0.25f

    /** Strongest first; empty when there is too little listening to say anything. */
    fun traits(summary: WrappedSummary): List<WeekTrait> {
        val total = summary.total
        if (total.plays < MIN_PLAYS) return emptyList()
        val artist = total.artists.firstOrNull()
        val song = total.songs.firstOrNull()
        val album = total.albums.firstOrNull()
        val listenedDays = summary.days.count { it.listenedMs > 0 }
        val top = summary.recordDay
        val traits = mutableListOf<WeekTrait>()
        if (artist != null && total.artistCount > 1 && artist.share >= DOMINANT_ARTIST) {
            traits += WeekTrait("Una voz mandó", "«${artist.artist.name}» estuvo en el ${percent(artist.share.toDouble())} de tu escucha.")
        }
        if (song != null && song.plays >= REPEATED_PLAYS) {
            traits += WeekTrait("En repetición", "«${song.track.title}» sonó ${song.plays} veces.")
        }
        if (album != null && album.share >= ALBUM_SHARE) {
            traits += WeekTrait("Semana de álbum", "«${album.name}» ocupó el ${percent(album.share.toDouble())} de tu escucha.")
        }
        if (top != null && listenedDays > 1 && top.listenedMs >= total.listenedMs * DOMINANT_DAY) {
            val name = LocalDate.ofEpochDay(top.epochDay).dayOfWeek.getDisplayName(TextStyle.FULL, Locale("es", "ES"))
            traits += WeekTrait("Un día lo concentró", "El $name reunió el ${percent(top.listenedMs.toDouble() / total.listenedMs)} de la semana.")
        }
        if (total.artistCount >= VARIED_ARTISTS && artist != null && artist.share < VARIED_TOP_SHARE) {
            traits += WeekTrait("Oído curioso", "${total.artistCount} artistas distintos y ninguno se impuso.")
        }
        if (listenedDays == 7) traits += WeekTrait("Sin días en silencio", "Hubo música los siete días.")
        return traits.take(MAX_TRAITS)
    }

    private fun percent(share: Double): String = "${(share * 100).roundToInt()} %"
}
