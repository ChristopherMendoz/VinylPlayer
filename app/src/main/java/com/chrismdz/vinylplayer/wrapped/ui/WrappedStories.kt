package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.WrappedMethodology
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.share.WrappedCardKind
import java.time.LocalDate

/** [hasPreview] marks the interactive stories, which lay themselves out and play music. */
internal enum class StoryKind(
    val title: String,
    val card: WrappedCardKind? = null,
    val tint: Color? = null,
    val hasPreview: Boolean = false
) {
    // Opens the year; left out when there is no recorded listen.
    FIRST_SONG("Tu primera canción", hasPreview = true),
    INTRO("Introducción"),
    MINUTES("Minutos escuchados", WrappedCardKind.MINUTES),
    EVOLUTION("Evolución mensual", tint = Color(0xFF3E7C74)),
    SONGS("Top canciones", WrappedCardKind.SONGS, Color(0xFF4A5F8C), hasPreview = true),
    TOP_SONG("Canción del año", WrappedCardKind.TOP_SONG),
    ALBUMS("Top álbumes", WrappedCardKind.ALBUMS, Color(0xFF6B4F8C), hasPreview = true),
    ARTISTS("Top artistas", WrappedCardKind.ARTISTS, Color(0xFF8C4A5A), hasPreview = true),
    // Takes the envelope's place in a year with too few artists for it.
    FEW_ARTISTS("Tus artistas", tint = Color(0xFF8C4A5A)),
    // After the envelope, so it doesn't give the winner away.
    TOP_ARTIST("Artista del año", WrappedCardKind.TOP_ARTIST, Color(0xFF8C4A5A)),
    // Only of a week.
    WEEK_ARTIST("Artista de la semana", WrappedCardKind.TOP_ARTIST, Color(0xFF8A4527)),
    ACTIVITY("Así escuchaste música", tint = Color(0xFF3E7C74)),
    PERSONALITY("Tu personalidad musical", tint = Color(0xFF6B4F8C)),
    // Of both: in a year it follows the evolution, in a week the activity.
    COMPARISON("Antes y ahora", tint = Color(0xFF8A4527)),
    // Shares from its own cards.
    SUMMARY("Resumen final")
}

/** A week is a shorter run through the same experiences. */
private val weekStories = listOf(
    StoryKind.MINUTES, StoryKind.WEEK_ARTIST, StoryKind.SONGS, StoryKind.ALBUMS,
    StoryKind.ACTIVITY, StoryKind.COMPARISON, StoryKind.PERSONALITY, StoryKind.SUMMARY
)
private val yearStories = listOf(
    StoryKind.FIRST_SONG, StoryKind.INTRO, StoryKind.MINUTES, StoryKind.EVOLUTION, StoryKind.COMPARISON,
    StoryKind.SONGS, StoryKind.TOP_SONG, StoryKind.ALBUMS, StoryKind.ARTISTS, StoryKind.FEW_ARTISTS, StoryKind.TOP_ARTIST,
    StoryKind.SUMMARY
)

/** Stories without data are left out rather than shown empty. */
internal fun storiesFor(summary: WrappedSummary): List<StoryKind> = (if (summary.isWeekly) weekStories else yearStories).filter { story ->
    when (story) {
        StoryKind.TOP_ARTIST, StoryKind.WEEK_ARTIST -> summary.total.artists.isNotEmpty()
        StoryKind.ARTISTS -> summary.total.artists.isNotEmpty() && summary.hasFullArtistTop
        StoryKind.FEW_ARTISTS -> summary.total.artists.isNotEmpty() && !summary.hasFullArtistTop
        StoryKind.TOP_SONG, StoryKind.SONGS -> summary.total.songs.isNotEmpty()
        StoryKind.ALBUMS -> summary.total.albums.isNotEmpty()
        StoryKind.FIRST_SONG -> summary.firstListen != null
        else -> true
    }
}

internal class StoryActions(
    val onOpenRanking: (RankingKind) -> Unit,
    val onOpenMonth: (Int) -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onShare: (WrappedCardKind) -> Unit
)

/** One full-screen story. Tapping its left third goes back; anywhere else goes on. */
@Composable
internal fun StoryPage(
    story: StoryKind,
    summary: WrappedSummary,
    art: WrappedArt,
    audio: WrappedAudioController,
    active: Boolean,
    /** [active] and at rest: only then may a story make sound. */
    settled: Boolean,
    actions: StoryActions
) {
    val tint = story.tint ?: MaterialTheme.colorScheme.primary
    val currentActions by rememberUpdatedState(actions)
    if (story.hasPreview) {
        Box(Modifier.fillMaxSize()) {
            when (story) {
                StoryKind.FIRST_SONG -> summary.firstListen?.let {
                    WrappedIntroTrackScreen(summary, it, art, audio, settled, actions)
                }
                StoryKind.SONGS -> SongsExperience(summary, art, audio, settled, actions)
                StoryKind.ALBUMS -> AlbumsExperience(summary, art, audio, settled, actions)
                else -> ArtistsExperience(summary, art, audio, settled, actions)
            }
        }
        return
    }
    if (story == StoryKind.MINUTES) {
        // Lays itself out; its sound is the ambient music, like any story without its own song.
        WrappedMinutesScreen(summary, settled, actions)
        return
    }
    if (story == StoryKind.SUMMARY) {
        WrappedYearCards(summary, art, audio, settled, actions)
        return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.26f), Color.Transparent, tint.copy(alpha = 0.08f))))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (offset.x < size.width / 3f) currentActions.onPrevious() else currentActions.onNext()
                }
            }
    ) {
        val viewport = maxHeight - StoryTop - StoryBottom
        // Scrolls only when a small screen or large text doesn't fit; otherwise the content is centered.
        Column(
            Modifier.fillMaxWidth().padding(top = StoryTop, bottom = StoryBottom).scrollWhenTaller()
                .heightIn(min = viewport)
                .padding(horizontal = VinylSpacing.screenHorizontal, vertical = VinylSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            when (story) {
                StoryKind.INTRO -> IntroStory(summary, active)
                StoryKind.WEEK_ARTIST -> WeekArtistStory(summary, art, active)
                StoryKind.FEW_ARTISTS -> FewArtistsStory(summary, art, active)
                StoryKind.ACTIVITY -> ActivityStory(summary, active)
                StoryKind.PERSONALITY -> PersonalityStory(summary, active)
                StoryKind.EVOLUTION -> EvolutionStory(summary, active, actions)
                StoryKind.COMPARISON -> ComparisonStory(summary, active)
                StoryKind.TOP_ARTIST -> TopArtistStory(summary, art, active)
                StoryKind.TOP_SONG -> TopSongStory(summary, art, active)
                // These returned above.
                StoryKind.FIRST_SONG, StoryKind.MINUTES, StoryKind.SONGS, StoryKind.ALBUMS, StoryKind.ARTISTS, StoryKind.SUMMARY -> Unit
            }
        }
    }
}

/** When the texts of a [Reveal] start being written. */
private class Typing(val active: Boolean, val delayMs: Int)

private val LocalTyping = compositionLocalOf { Typing(active = true, delayMs = 0) }

/** Fades and lifts its content in when the story is on screen, one [step] after another. */
@Composable
internal fun Reveal(active: Boolean, step: Int, content: @Composable ColumnScope.() -> Unit) {
    val progress by animateFloatAsState(
        if (active) 1f else 0f,
        tween(durationMillis = 460, delayMillis = if (active) step * 110 else 0, easing = FastOutSlowInEasing),
        label = "story-reveal"
    )
    HoldStory(active && progress < 1f)
    Column(
        Modifier.fillMaxWidth().graphicsLayer { alpha = progress; translationY = (1f - progress) * 36.dp.toPx() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CompositionLocalProvider(LocalTyping provides Typing(active, step * 260)) { content() }
    }
}

/** A line of an informative story, written letter by letter after [after] milliseconds of its turn. */
@Composable
private fun StoryText(text: String, style: TextStyle, color: Color, after: Int = 0, maxLines: Int = Int.MAX_VALUE) {
    val typing = LocalTyping.current
    TypedText(
        text, style, color = color, textAlign = TextAlign.Center, maxLines = maxLines,
        active = typing.active, delayMs = typing.delayMs + after
    )
}

@Composable
internal fun Eyebrow(text: String) {
    StoryText(text.uppercase(), MaterialTheme.typography.labelSmall, MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(VinylSpacing.xs))
}

@Composable
internal fun Headline(text: String, maxLines: Int = 3) {
    StoryText(text, MaterialTheme.typography.headlineMedium, MaterialTheme.colorScheme.onBackground, after = 180, maxLines = maxLines)
}

@Composable
internal fun Caption(text: String) {
    StoryText(text, MaterialTheme.typography.bodyLarge, MaterialTheme.colorScheme.onSurfaceVariant, after = 450)
}

@Composable
private fun Giant(text: String) {
    Text(
        text,
        fontSize = if (text.length > 6) 56.sp else 76.sp,
        lineHeight = 84.sp,
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        maxLines = 1
    )
}

private val heroModifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(0.72f).aspectRatio(1f)

@Composable
private fun StatRow(vararg stats: Pair<String, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VinylSpacing.sm)) {
        stats.forEach { (label, value) -> StatBlock(label, value, Modifier.weight(1f)) }
    }
}

@Composable
private fun IntroStory(summary: WrappedSummary, active: Boolean) {
    Reveal(active, 0) {
        Eyebrow("VinylPlayer")
        StoryText("Vinyl Wrapped", MaterialTheme.typography.displaySmall, MaterialTheme.colorScheme.onBackground, after = 180)
    }
    Reveal(active, 1) { Giant(summary.year.toString()) }
    Reveal(active, 2) {
        Caption("Tu año en música, de ${WrappedFormat.months(summary.period).replace(" – ", " a ")}, calculado en este dispositivo.")
        if (summary.period.isLive(LocalDate.now())) Caption("Sigue sumando lo que escuches hasta el 31 de diciembre.")
        WrappedFormat.coverage(summary)?.let {
            Spacer(Modifier.height(VinylSpacing.xs))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun EvolutionStory(summary: WrappedSummary, active: Boolean, actions: StoryActions) {
    val busiest = summary.busiestMonth
    Reveal(active, 0) {
        Eyebrow("Mes a mes")
        Headline(if (busiest != null) "${WrappedFormat.month(busiest)} fue tu mes más activo" else "Tu evolución")
        if (busiest != null) Caption(WrappedFormat.duration(summary.months[busiest - 1].stats.listenedMs))
    }
    Spacer(Modifier.height(VinylSpacing.xl))
    MonthBars(
        summary.months.map { it.stats.listenedMs }, height = 180.dp, highlighted = busiest, active = active,
        onSelect = actions.onOpenMonth
    )
    Spacer(Modifier.height(VinylSpacing.lg))
    LibraryPill("Explorar meses", selected = true) { actions.onOpenMonth(busiest ?: 1) }
}

@Composable
private fun TopArtistStory(summary: WrappedSummary, art: WrappedArt, active: Boolean) {
    val top = summary.total.artists.firstOrNull() ?: return
    Reveal(active, 0) { Eyebrow("Artista del año") }
    Reveal(active, 1) { ArtistPicture(art, top.artist.key, top.artist.name, Modifier.widthIn(max = 220.dp).fillMaxWidth(0.56f).aspectRatio(1f)) }
    Spacer(Modifier.height(VinylSpacing.md))
    Reveal(active, 2) {
        Headline(top.artist.name, maxLines = 2)
        Caption("${WrappedFormat.plays(top.plays)} · ${WrappedFormat.duration(top.listenedMs)}")
        Caption("Presente en el ${WrappedFormat.share(top.share)} de tu escucha")
    }
    Spacer(Modifier.height(VinylSpacing.md))
    Reveal(active, 3) {
        top.topSongs.take(3).forEach { song ->
            RankingRow(song.position, song.track.title, song.track.album, "${song.plays}×") { SongPicture(art, song.track, it) }
        }
    }
}

/** A year with few artists shows the ones it has, as they are. */
@Composable
private fun FewArtistsStory(summary: WrappedSummary, art: WrappedArt, active: Boolean) {
    val count = summary.total.artistCount
    Reveal(active, 0) {
        Eyebrow("Tus artistas")
        Headline(if (count == 1) "Un solo artista este año" else "$count artistas este año")
        Caption("El top completo se abre a partir de ${WrappedMethodology.DEFAULT.minArtistsForYear} artistas distintos.")
    }
    Spacer(Modifier.height(VinylSpacing.md))
    Reveal(active, 1) {
        summary.total.artists.forEach { artist ->
            RankingRow(artist.position, artist.artist.name, WrappedFormat.duration(artist.listenedMs), "${artist.plays}×") {
                ArtistPicture(art, artist.artist.key, artist.artist.name, it)
            }
        }
    }
}

@Composable
private fun TopSongStory(summary: WrappedSummary, art: WrappedArt, active: Boolean) {
    val top = summary.total.songs.firstOrNull() ?: return
    Reveal(active, 0) { Eyebrow("Canción del año · n.º 1") }
    Reveal(active, 1) { SongPicture(art, top.track, heroModifier, minSide = 720) }
    Spacer(Modifier.height(VinylSpacing.lg))
    Reveal(active, 2) {
        Headline(top.track.title)
        Caption(top.track.artist)
        top.firstHeardMs?.let { Caption("La escuchaste por primera vez el ${WrappedFormat.dayAndMonth(it)}") }
    }
    Spacer(Modifier.height(VinylSpacing.lg))
    Reveal(active, 3) {
        StatRow(
            "reproducciones" to WrappedFormat.number(top.plays.toLong()),
            "minutos" to WrappedFormat.number(WrappedFormat.minutes(top.listenedMs))
        )
    }
}
