package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** How a story moves on to the next one. */
internal enum class StoryAdvanceMode {
    /** Goes on by itself once its animations are over and the observation time has passed. */
    AUTOMATIC,

    /** Like [AUTOMATIC], for stories driven by a sequence of reveals of their own. */
    AFTER_ANIMATION,

    /** Waits for the reader: the time only starts once the story reports [StoryDone]. */
    INTERACTIVE,

    /** Moves on only by a voluntary gesture or control. */
    MANUAL
}

/**
 * How long a story is looked at once everything in it has appeared. It is never the duration of
 * the animations, which are read from their real state through [HoldStory].
 */
internal data class WrappedStoryConfig(
    val storyId: String,
    val advanceMode: StoryAdvanceMode,
    val minObservationMs: Long,
    /** Extra time for each piece of information beyond the first screenful. */
    val perItemMs: Long = 0L,
    val maxObservationMs: Long = minObservationMs,
    val items: Int = 0
) {
    fun observationMs(): Long = (minObservationMs + perItemMs * items).coerceIn(minObservationMs, maxOf(minObservationMs, maxObservationMs))
}

/** Observation time of each story, adjusted to how much it shows. */
internal fun storyConfig(story: StoryKind, summary: WrappedSummary): WrappedStoryConfig {
    val id = story.name
    fun automatic(ms: Long) = WrappedStoryConfig(id, StoryAdvanceMode.AUTOMATIC, ms)
    fun sequenced(ms: Long) = WrappedStoryConfig(id, StoryAdvanceMode.AFTER_ANIMATION, ms)
    return when (story) {
        StoryKind.INTRO -> automatic(4_500)
        StoryKind.FIRST_SONG -> sequenced(7_000)
        StoryKind.MINUTES -> sequenced(7_500)
        StoryKind.EVOLUTION -> automatic(7_000)
        StoryKind.TOP_SONG -> automatic(8_000)
        StoryKind.TOP_ARTIST -> automatic(8_500)
        StoryKind.WEEK_ARTIST -> automatic(8_000)
        StoryKind.ACTIVITY -> automatic(8_000)
        StoryKind.PERSONALITY -> automatic(8_000)
        // Each of its pages, and the closing list, is looked at for this long.
        StoryKind.SONGS -> sequenced(8_000)
        StoryKind.FEW_ARTISTS -> WrappedStoryConfig(id, StoryAdvanceMode.AUTOMATIC, 6_000, 700, 9_500, summary.total.artists.size)
        StoryKind.COMPARISON -> {
            val previous = summary.previous
            if (previous == null) automatic(5_500)
            else {
                // Five rows of figures and up to two lines about the number ones.
                val lines = 5 + (if (summary.total.artists.isNotEmpty()) 1 else 0) + (if (summary.total.songs.isNotEmpty()) 1 else 0)
                WrappedStoryConfig(id, StoryAdvanceMode.AUTOMATIC, 7_500, 450, 10_500, lines)
            }
        }
        // The reader goes through them; the time counts after the closing page.
        StoryKind.ALBUMS -> WrappedStoryConfig(id, StoryAdvanceMode.INTERACTIVE, 7_000)
        StoryKind.ARTISTS -> WrappedStoryConfig(id, StoryAdvanceMode.INTERACTIVE, 7_500)
        // The last one never closes Wrapped by itself.
        StoryKind.SUMMARY -> WrappedStoryConfig(id, StoryAdvanceMode.MANUAL, 0)
    }
}

/** Pages inside one story (the songs of the top), which the timer steps through before moving on. */
internal class InnerPages(val index: Int, val count: Int, val advance: suspend () -> Boolean)

/** A story page's view of the controller. The default one, outside the stories, does nothing. */
internal class StoryGate(private val controller: WrappedStoryController, private val page: Int) {
    fun acquire(): Any = controller.acquire(page)
    fun release(hold: Any) = controller.release(hold)
    fun setDone(done: Boolean) = controller.setDone(page, done)
    fun setInner(inner: InnerPages?) = controller.setInner(page, inner)

    /** Like `delay`, but the time only passes while the story is not paused. */
    suspend fun wait(ms: Long) = controller.wait(ms)
}

/** A pause that [StoryGate.wait] honours; outside the stories it is a plain delay. */
internal suspend fun StoryGate?.pausableDelay(ms: Long) = if (this == null) kotlinx.coroutines.delay(ms) else wait(ms)

internal val LocalStoryGate = compositionLocalOf<StoryGate?> { null }

/**
 * Keeps the story from counting its observation time while [busy]. Fed with the real state of an
 * animation (its value has not reached its target, a transition is running, a sequence has not
 * finished), so the time a story needs follows its data instead of an estimate.
 */
@Composable
internal fun HoldStory(busy: Boolean) {
    val gate = LocalStoryGate.current ?: return
    if (busy) {
        DisposableEffect(gate) {
            val hold = gate.acquire()
            onDispose { gate.release(hold) }
        }
    }
}

/** For [StoryAdvanceMode.INTERACTIVE] stories: the reader has seen everything the story offered. */
@Composable
internal fun StoryDone(done: Boolean) {
    val gate = LocalStoryGate.current ?: return
    DisposableEffect(gate, done) {
        gate.setDone(done)
        onDispose { gate.setDone(false) }
    }
}

/** Tells the timer that the story has [count] pages of its own and that it is on [index]. */
@Composable
internal fun StoryInner(index: Int, count: Int, advance: suspend () -> Boolean) {
    val gate = LocalStoryGate.current ?: return
    val latest by rememberUpdatedState(advance)
    val step = remember { suspend { latest() } }
    DisposableEffect(gate, index, count) {
        gate.setInner(InnerPages(index, count, step))
        onDispose { gate.setInner(null) }
    }
}

/**
 * The single source of truth for moving through the stories: which one is current, whether the
 * time is running, and when to move on. One coroutine, [run], serves the story at rest.
 *
 * A story has two phases. While anything in it is animating (a hold taken by [HoldStory]) the
 * observation time stays still; once everything has appeared, the time runs and, at its end, the
 * story moves on. Pausing keeps the point reached.
 */
@Stable
internal class WrappedStoryController(
    val stories: List<StoryKind>,
    configFor: (StoryKind) -> WrappedStoryConfig
) {
    private class Hold(val page: Int)

    private val holds = mutableStateListOf<Hold>()
    private val done = mutableStateMapOf<Int, Boolean>()
    private val inner = mutableStateMapOf<Int, InnerPages>()
    private val configs = stories.map(configFor)

    /** Fraction of the observation time already spent in the story at rest. */
    private val observation = Animatable(0f)
    private var observedPage by mutableIntStateOf(-1)
    private var ignoreHolds by mutableStateOf(false)

    /** Changes when a story moved to a page of its own, so that the timer starts over for it. */
    var restart by mutableIntStateOf(0)
        private set

    /** Paused with the button. */
    var userPaused by mutableStateOf(false)

    /** A finger is down. */
    var touching by mutableStateOf(false)

    /** The index menu is open. */
    var menuOpen by mutableStateOf(false)

    /** The app is not in the foreground. */
    var inBackground by mutableStateOf(false)

    val paused: Boolean get() = userPaused || touching || menuOpen || inBackground

    fun config(page: Int): WrappedStoryConfig = configs[page.coerceIn(0, configs.lastIndex)]

    fun innerIndex(page: Int): Int = inner[page]?.index ?: 0

    /** True while something on the page is still appearing. */
    fun isAnimating(page: Int): Boolean = !ignoreHolds && holds.any { it.page == page }

    internal fun acquire(page: Int): Any = Hold(page).also { holds.add(it) }
    internal fun release(hold: Any) { (hold as? Hold)?.let { holds.remove(it) } }
    internal fun setDone(page: Int, value: Boolean) { if (value) done[page] = true else done.remove(page) }
    internal fun setInner(page: Int, pages: InnerPages?) { if (pages == null) inner.remove(page) else inner[page] = pages }

    suspend fun wait(ms: Long) {
        var left = ms
        while (left > 0) {
            snapshotFlow { paused }.first { !it }
            val step = minOf(left, WAIT_STEP_MS)
            kotlinx.coroutines.delay(step)
            if (!paused) left -= step
        }
    }

    /** 0–1 of [page]'s segment of the progress bar. */
    fun fraction(page: Int): Float {
        val config = config(page)
        if (config.advanceMode == StoryAdvanceMode.MANUAL) return 1f
        if (observedPage != page) return 0f
        val pages = inner[page]
        return if (pages == null) observation.value else ((pages.index + observation.value) / pages.count).coerceIn(0f, 1f)
    }

    private fun mayObserve(page: Int): Boolean {
        val config = config(page)
        return when {
            paused -> false
            isAnimating(page) -> false
            config.advanceMode == StoryAdvanceMode.MANUAL -> false
            config.advanceMode == StoryAdvanceMode.INTERACTIVE && done[page] != true -> false
            else -> true
        }
    }

    /**
     * Serves the story at rest: waits for its animations, spends its observation time and moves on.
     * Cancelled and started again whenever the story, its inner page or [restart] changes, so only
     * one timer ever exists and a recomposition cannot start another.
     */
    suspend fun run(page: Int, goToNext: () -> Unit) {
        observedPage = page
        ignoreHolds = false
        // The page's own effects have registered their holds by the first frame.
        withFrameNanos { }
        observation.snapTo(0f)
        val duration = config(page).observationMs()
        if (config(page).advanceMode == StoryAdvanceMode.MANUAL) return

        while (observation.value < 1f) {
            // Failsafe only: a hold that never lets go (a state error) must not freeze the story.
            if (isAnimating(page) && withTimeoutOrNull(HOLD_FAILSAFE_MS) { snapshotFlow { isAnimating(page) }.first { !it } } == null) {
                ignoreHolds = true
            }
            snapshotFlow { mayObserve(page) }.first { it }
            coroutineScope {
                val running = launch {
                    val left = ((1f - observation.value) * duration).roundToInt().coerceAtLeast(1)
                    observation.animateTo(1f, tween(left, easing = LinearEasing))
                }
                val watcher = launch {
                    snapshotFlow { mayObserve(page) }.first { !it }
                    running.cancel()
                }
                running.join()
                watcher.cancel()
            }
        }

        val pages = inner[page]
        if (pages != null) {
            val moved = try {
                pages.advance()
            } catch (interrupted: CancellationException) {
                // Someone else took the pager (the reader's finger): the story is not over.
                if (!currentCoroutineContext().isActive) throw interrupted
                restart++
                return
            }
            if (moved) {
                restart++
                return
            }
        }
        if (page < stories.lastIndex) goToNext()
    }

    private companion object {
        /** Not an animation length: how long a stuck hold is tolerated before it is ignored. */
        const val HOLD_FAILSAFE_MS = 30_000L
        const val WAIT_STEP_MS = 50L
    }
}
