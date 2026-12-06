package com.chrismdz.vinylplayer.wrapped.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.chrismdz.vinylplayer.wrapped.audio.WrappedAudioController
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary

private const val ARTIST_CARDS = 5

/** The top artists, sealed in an envelope first and then discovered as a deck of cards. */
@Composable
internal fun ArtistsExperience(summary: WrappedSummary, art: WrappedArt, audio: WrappedAudioController, active: Boolean, actions: StoryActions) {
    val artists = summary.total.artists.take(ARTIST_CARDS)
    if (artists.isEmpty()) return
    // Opened once per year; coming back to the story shows the cards straight away.
    var opened by rememberSaveable(summary.period.id) { mutableStateOf(false) }
    LaunchedEffect(active, opened) { if (active && !opened) audio.ambient("envelope") }

    Box(Modifier.fillMaxSize()) {
        GrooveBackground(Backdrop.ARTISTS)
        AnimatedContent(
            opened,
            modifier = Modifier.fillMaxSize().padding(top = StoryTop, bottom = StoryBottom),
            transitionSpec = { (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.85f)) togetherWith fadeOut(tween(250)) },
            label = "envelope"
        ) { isOpen ->
            HoldStory(transition.isRunning)
            if (!isOpen) {
                ArtistEnvelopeAnimation(artists.size, summary.year, onOpened = { opened = true })
            } else {
                ArtistDeck(summary, artists, art, audio, active, actions)
            }
        }
    }
}
