// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.net.toUri
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VideoPlaybackCompletionTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val positions = TestPositions()

    private val video = playbackClip(frames = 10)

    @After
    fun removeClip() {
        video.delete()
    }

    @Test
    fun aVideoPlayedToItsEndKeepsNoPosition() = runBlocking {
        val screen = PlaybackScreen(compose)
        playToTheEnd(screen)
        screen.close()
        assertNull(positions.store.get(video.toUri()))
    }

    @Test
    fun playingAfterTheEndAndAPauseStartsAgainFromTheFirstFrame() = runBlocking {
        val screen = PlaybackScreen(compose)
        val playback = playToTheEnd(screen)
        screen.onMain {
            playback.pause()
            playback.play()
        }
        val replay = playback.awaitClock()
        assertEquals(SourceTime.START, replay.progress.origin)
        val start = requireNotNull(replay.native).media
        assertTrue("The replay starts at $start", start < SourceTime.START + clipFrame)
        screen.close()
    }

    private suspend fun playToTheEnd(screen: PlaybackScreen): VideoPlayback {
        val playback = screen.open(video, positions.store)
        val opened = playback.awaitOpened()
        screen.onMain {
            playback.seek(opened.end - clipFrame * 3)
            playback.play()
        }
        playback.awaitState { it.pausedAt == opened.end && it.atRest }
        return playback
    }
}
