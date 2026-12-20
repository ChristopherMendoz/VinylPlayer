package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chrismdz.vinylplayer.data.AliasMap
import com.chrismdz.vinylplayer.data.MusicFile
import com.chrismdz.vinylplayer.settings.AppSettings
import com.chrismdz.vinylplayer.settings.AccentColor
import com.chrismdz.vinylplayer.settings.ThemeMode
import com.chrismdz.vinylplayer.theme.ColorRole
import com.chrismdz.vinylplayer.ui.LocalCustomTheme
import com.chrismdz.vinylplayer.ui.VinylPlayerTheme
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.audio.MainPlayback
import com.chrismdz.vinylplayer.wrapped.audio.PreviewCues
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.share.WrappedCardKind
import com.chrismdz.vinylplayer.wrapped.share.WrappedShareDialog
import kotlinx.coroutines.launch

private sealed interface Destination {
    data object Stories : Destination
    data class Ranking(val kind: RankingKind) : Destination
    data class Months(val month: Int) : Destination
}

/** Vinyl Wrapped as a full-screen experience over the app. Always dark, with the user's accent. */
@Composable
fun WrappedDialog(
    viewModel: WrappedViewModel,
    library: List<MusicFile>,
    playback: MainPlayback,
    settings: AppSettings,
    onDismiss: () -> Unit,
    aliases: AliasMap = AliasMap.EMPTY
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val index = remember(library, aliases) { LibraryIndex(library, aliases) }
    val art = remember(index) { WrappedArt(viewModel.images, index) }
    // Always starts on the list of summaries; coming back to the app re-reads the calendar.
    LaunchedEffect(Unit) { viewModel.closeSummary() }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    var destination by remember(state.openId) { mutableStateOf<Destination>(Destination.Stories) }

    fun back() {
        when {
            state.openId == null -> onDismiss()
            destination != Destination.Stories -> destination = Destination.Stories
            else -> viewModel.closeSummary()
        }
    }

    // Wrapped is always dark, but in a custom theme it takes the accent the user chose in Theme Studio.
    val themeAccent = LocalCustomTheme.current?.applied(ColorRole.ACCENT)
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VinylPlayerTheme(
            themeMode = ThemeMode.DARK,
            accentColor = if (themeAccent != null) AccentColor.CUSTOM else settings.accentColor,
            customAccentArgb = themeAccent ?: settings.customAccentArgb
        ) {
            // A Surface also sets the content color; inside a bare dialog, icons would default to black.
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize().systemBarsPadding()) {
                    val summary = state.summary
                    when {
                        state.openId == null -> WrappedHome(state, viewModel::open, viewModel::refresh, onDismiss)
                        summary == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else -> key(summary.period.id) {
                            OpenSummary(viewModel, summary, art, playback, destination, { destination = it }, ::back)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One summary being read. Its sound lives and dies with it, so leaving it, for the list or for good,
 * frees the preview player and gives the user their music back.
 */
@Composable
private fun OpenSummary(
    viewModel: WrappedViewModel,
    summary: WrappedSummary,
    art: WrappedArt,
    playback: MainPlayback,
    destination: Destination,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val audio = remember(playback) { WrappedAudioController(context, playback, viewModel.previewRotation) }
    DisposableEffect(audio) { onDispose { audio.close() } }
    LifecycleResumeEffect(audio) {
        audio.resumeSound()
        onPauseOrDispose { audio.suspendSound() }
    }
    var shareCard by remember { mutableStateOf<WrappedCardKind?>(null) }
    // Kept while visiting rankings or months, so coming back lands on the same story.
    var storyIndex by remember { mutableStateOf(0) }
    // Set while composing, so it is there before any view asks for music.
    remember(audio, summary, art) { audio.ambience = PreviewCues.ambience(summary.period.id, summary.heard, art.library) }

    Box(Modifier.fillMaxSize()) {
        when (destination) {
            Destination.Stories -> Stories(
                summary = summary,
                art = art,
                audio = audio,
                initialStory = storyIndex,
                onStoryChanged = { storyIndex = it },
                onNavigate = onNavigate,
                onShare = { shareCard = it },
                onClose = onBack
            )
            is Destination.Ranking -> {
                LaunchedEffect(Unit) { audio.ambient("ranking") }
                RankingScreen(destination.kind, summary, art, onBack) { shareCard = it }
                SoundButton(audio, Modifier.align(Alignment.BottomEnd).padding(VinylSpacing.xs))
            }
            is Destination.Months -> {
                LaunchedEffect(Unit) { audio.ambient("months") }
                MonthsScreen(destination.month, summary, art, onBack)
                SoundButton(audio, Modifier.align(Alignment.BottomEnd).padding(VinylSpacing.xs))
            }
        }
    }
    shareCard?.let { WrappedShareDialog(it, summary, art, onDismiss = { shareCard = null }) }
}

@Composable
private fun Stories(
    summary: WrappedSummary,
    art: WrappedArt,
    audio: WrappedAudioController,
    initialStory: Int,
    onStoryChanged: (Int) -> Unit,
    onNavigate: (Destination) -> Unit,
    onShare: (WrappedCardKind) -> Unit,
    onClose: () -> Unit
) {
    val stories = remember(summary) { storiesFor(summary) }
    val pager = rememberPagerState(initialPage = initialStory.coerceIn(0, stories.lastIndex)) { stories.size }
    val scope = rememberCoroutineScope()
    var showIndex by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { onStoryChanged(pager.currentPage) }
    // The only timer: it follows the story at rest and moves on when its time is over.
    val controller = remember(stories) { WrappedStoryController(stories) { storyConfig(it, summary) } }
    LifecycleResumeEffect(controller) {
        controller.inBackground = false
        onPauseOrDispose { controller.inBackground = true }
    }
    // An open menu is a reader's decision: the time waits for it.
    LaunchedEffect(showIndex) { controller.menuOpen = showIndex }
    // The interactive stories and the closing cards choose what sounds; the artist of the year is
    // accompanied by that artist alone, the song of the year by that song, and every other story
    // gets its own background song.
    val resting = stories[pager.settledPage.coerceIn(0, stories.lastIndex)]
    LaunchedEffect(resting) {
        val winner = summary.total.artists.firstOrNull()
        val aboutWinner = resting == StoryKind.TOP_ARTIST || resting == StoryKind.WEEK_ARTIST
        val topSong = summary.total.songs.firstOrNull()
        when {
            resting == StoryKind.TOP_SONG && topSong != null -> audio.show(PreviewCues.topSong(summary.period.id, topSong, art.library))
            aboutWinner && winner != null -> audio.show(PreviewCues.artist(summary.period.id, winner, art.library))
            !resting.hasPreview && resting != StoryKind.SUMMARY -> audio.ambient("story:${resting.name}")
        }
    }

    fun goTo(page: Int) {
        if (page in stories.indices) scope.launch { pager.animateScrollToPage(page) }
    }
    LaunchedEffect(controller, pager.settledPage, controller.innerIndex(pager.settledPage), controller.restart) {
        controller.run(pager.settledPage) { goTo(pager.settledPage + 1) }
    }
    val actions = StoryActions(
        onOpenRanking = { onNavigate(Destination.Ranking(it)) },
        onOpenMonth = { onNavigate(Destination.Months(it)) },
        onNext = { goTo(pager.currentPage + 1) },
        onPrevious = { goTo(pager.currentPage - 1) },
        onShare = onShare
    )
    val story = stories[pager.currentPage.coerceIn(0, stories.lastIndex)]
    val ranking = when (story) {
        StoryKind.SONGS -> RankingKind.SONGS to summary.total.songs.size
        StoryKind.ALBUMS -> RankingKind.ALBUMS to summary.total.albums.size
        StoryKind.ARTISTS, StoryKind.FEW_ARTISTS, StoryKind.WEEK_ARTIST -> RankingKind.ARTISTS to summary.total.artists.size
        else -> null
    }

    // Stories fill the screen and go from top to bottom; the header and footer float over them.
    Box(
        Modifier.fillMaxSize().pointerInput(controller) {
            // Holding the screen pauses the time. It only watches: every gesture still reaches the stories.
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    controller.touching = event.changes.any { it.pressed }
                }
            }
        }
    ) {
        VerticalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            // A short drag is enough; by default half the screen had to be crossed.
            flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.12f)
        ) { page ->
            val gate = remember(controller, page) { StoryGate(controller, page) }
            CompositionLocalProvider(LocalStoryGate provides gate) {
                StoryPage(
                    stories[page], summary, art, audio,
                    active = pager.currentPage == page,
                    settled = pager.settledPage == page,
                    actions = actions
                )
            }
        }
        StoryProgressBar(
            controller, pager.currentPage.coerceIn(0, stories.lastIndex),
            Modifier.align(Alignment.TopCenter).padding(horizontal = VinylSpacing.sm, vertical = 4.dp)
        )
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(StoryTop).padding(horizontal = VinylSpacing.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver a mis resúmenes", tint = Color.White) }
            NowPlayingPill(audio, WrappedFormat.title(summary.period), Modifier.weight(1f))
            IconButton(onClick = { controller.userPaused = !controller.userPaused }) {
                Icon(
                    if (controller.userPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    if (controller.userPaused) "Reanudar el avance" else "Pausar el avance",
                    tint = Color.White
                )
            }
            SoundButton(audio)
            Box {
                IconButton(onClick = { showIndex = true }) {
                    Icon(Icons.Default.FormatListNumbered, "Índice de secciones", tint = Color.White)
                }
                DropdownMenu(expanded = showIndex, onDismissRequest = { showIndex = false }) {
                    stories.forEachIndexed { page, item ->
                        DropdownMenuItem(text = { Text(item.title) }, onClick = { showIndex = false; goTo(page) })
                    }
                    DropdownMenuItem(text = { Text("Rankings ampliados") }, onClick = {
                        showIndex = false
                        onNavigate(Destination.Ranking(RankingKind.SONGS))
                    })
                    if (summary.months.isNotEmpty()) {
                        DropdownMenuItem(text = { Text("Estadísticas por mes") }, onClick = {
                            showIndex = false
                            onNavigate(Destination.Months(summary.busiestMonth ?: 1))
                        })
                    }
                    DropdownMenuItem(text = { Text("Mis resúmenes") }, onClick = { showIndex = false; onClose() })
                }
            }
        }
        StoryFooter(
            onNext = if (pager.currentPage < stories.lastIndex) actions.onNext else null,
            onShare = story.card?.let { card -> { onShare(card) } },
            rankingSize = ranking?.second,
            onRanking = { ranking?.let { onNavigate(Destination.Ranking(it.first)) } },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
