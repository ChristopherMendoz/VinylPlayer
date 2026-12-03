package com.chrismdz.vinylplayer.wrapped.share

import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.ui.WrappedArt
import com.chrismdz.vinylplayer.wrapped.ui.WrappedFormat

enum class WrappedCardKind(private val yearTitle: String, private val weekTitle: String = yearTitle) {
    MINUTES("Minutos escuchados"),
    TOP_ARTIST("Artista del año", "Artista de la semana"),
    ARTISTS("Top 5 de artistas"),
    SONGS("Top 5 de canciones"),
    TOP_SONG("Canción del año", "Canción de la semana"),
    ALBUMS("Top de álbumes"),
    SUMMARY("Resumen general", "Tu tarjeta semanal");

    fun title(weekly: Boolean): String = if (weekly) weekTitle else yearTitle
}

/** Cards always show the top 5. */
private const val CARD_ROWS = 5
private const val HERO_SIDE = 1080
private const val ROW_SIDE = 256

/** Gathers a card's texts and pictures. Null when the period has no data for it. */
internal suspend fun buildWrappedCard(kind: WrappedCardKind, summary: WrappedSummary, art: WrappedArt): WrappedCard? {
    val weekly = summary.isWeekly
    val eyebrow = WrappedFormat.title(summary.period)
    val ofPeriod = if (weekly) "de la semana" else "del año"
    val total = summary.total
    val minutes = WrappedFormat.number(WrappedFormat.minutes(total.listenedMs))
    val footnote = if (weekly) WrappedFormat.periodRange(summary.period) else WrappedFormat.coverage(summary)
    return when (kind) {
        WrappedCardKind.MINUTES -> WrappedCard(
            eyebrow, "Mi tiempo de escucha",
            giant = minutes,
            giantCaption = "minutos de música",
            barsMs = if (weekly) summary.days.map { it.listenedMs } else summary.months.map { it.stats.listenedMs },
            barLabels = if (weekly) "LMXJVSD" else "EFMAMJJASOND",
            stats = listOf(
                WrappedFormat.hours(total.listenedMs) to "horas",
                WrappedFormat.number(total.plays.toLong()) to "reproducciones"
            ),
            footnote = footnote
        )
        WrappedCardKind.TOP_ARTIST -> total.artists.firstOrNull()?.let { top ->
            WrappedCard(
                eyebrow, "Mi artista $ofPeriod",
                hero = art.images.artist(top.artist.key),
                showHero = true,
                roundHero = true,
                title = top.artist.name,
                subtitle = top.topSongs.firstOrNull()?.let { "Con «${it.track.title}» a la cabeza" },
                stats = listOf(
                    WrappedFormat.number(top.plays.toLong()) to "reproducciones",
                    WrappedFormat.number(WrappedFormat.minutes(top.listenedMs)) to "minutos"
                ),
                footnote = footnote
            )
        }
        WrappedCardKind.TOP_SONG -> total.songs.firstOrNull()?.let { top ->
            WrappedCard(
                eyebrow, "Mi canción $ofPeriod",
                hero = art.images.song(top.track, art.library, HERO_SIDE),
                showHero = true,
                title = top.track.title,
                subtitle = top.track.artist,
                stats = listOf(
                    "n.º ${top.position}" to "en mi ranking",
                    WrappedFormat.number(top.plays.toLong()) to "reproducciones",
                    WrappedFormat.number(WrappedFormat.minutes(top.listenedMs)) to "minutos"
                ),
                footnote = footnote
            )
        }
        WrappedCardKind.ARTISTS -> total.artists.take(CARD_ROWS).takeIf { it.isNotEmpty() }?.let { top ->
            WrappedCard(
                eyebrow, "Mis artistas",
                rows = top.map {
                    CardRow(
                        it.position.toString(), it.artist.name,
                        "${WrappedFormat.plays(it.plays)} · ${WrappedFormat.duration(it.listenedMs)}",
                        art.images.artist(it.artist.key), round = true
                    )
                },
                footnote = footnote
            )
        }
        WrappedCardKind.SONGS -> total.songs.take(CARD_ROWS).takeIf { it.isNotEmpty() }?.let { top ->
            WrappedCard(
                eyebrow, "Mis canciones",
                rows = top.map {
                    CardRow(
                        it.position.toString(), it.track.title,
                        "${it.track.artist} · ${it.plays}×",
                        art.images.song(it.track, art.library, ROW_SIDE)
                    )
                },
                footnote = footnote
            )
        }
        WrappedCardKind.ALBUMS -> total.albums.take(CARD_ROWS).takeIf { it.isNotEmpty() }?.let { top ->
            WrappedCard(
                eyebrow, "Mis álbumes",
                rows = top.map {
                    CardRow(
                        it.position.toString(), it.name,
                        "${it.artistLabel} · ${WrappedFormat.duration(it.listenedMs)}",
                        art.images.album(it, art.library, ROW_SIDE)
                    )
                },
                footnote = footnote
            )
        }
        WrappedCardKind.SUMMARY -> WrappedCard(
            eyebrow, if (weekly) "Tu semana en vinilo" else "Tu año en vinilo",
            // The week's card is represented by its song's cover; the year's by its artist.
            hero = run {
                val artist = suspend { total.artists.firstOrNull()?.let { art.images.artist(it.artist.key) } }
                val song = suspend { total.songs.firstOrNull()?.let { art.images.song(it.track, art.library, HERO_SIDE) } }
                if (weekly) song() ?: artist() else artist() ?: song()
            },
            poster = SummaryPoster(
                badge = WrappedFormat.badge(summary.period),
                title = if (weekly) "Tu semana en vinilo" else "Tu año en vinilo",
                footnote = if (weekly) WrappedFormat.periodRange(summary.period) else null,
                artists = total.artists.take(CARD_ROWS).map { it.artist.name },
                songs = total.songs.take(CARD_ROWS).map { it.track.title },
                minutes = minutes,
                extraLabel = if (total.albums.isEmpty()) "Canciones distintas" else "Álbum $ofPeriod",
                extraValue = total.albums.firstOrNull()?.name ?: WrappedFormat.number(total.distinctSongs.toLong())
            )
        )
    }
}
