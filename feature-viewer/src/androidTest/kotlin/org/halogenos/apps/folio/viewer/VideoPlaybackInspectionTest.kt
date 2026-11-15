// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VideoPlaybackInspectionTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val positions = TestPositions()

    private val video = playbackClip(frames = 40)

    @After
    fun removeClip() {
        video.delete()
    }

    @Test
    fun anOpenedVideoStaysPausedOnItsFirstFrame() = inspecting { playback ->
        val rest = playback.awaitState { it.atRest }
        assertEquals(0, rest.inspected.shown?.index)
        assertEquals(SourceTime.START, rest.pausedAt)
    }

    @Test
    fun aPauseBeforePlaybackStartsKeepsTheVideoPausedAndALaterPlayStarts() = inspecting { playback ->
        onMain { playback.seek(at(1_000)) }
        playback.awaitInspected { it.shown?.index == 10 }
        onMain {
            playback.play()
            playback.pause()
        }
        onMain { playback.inspection.step(FrameStep.NEXT) }
        playback.awaitInspected { it.shown?.index == 11 }
        assertEquals(at(1_100), playback.awaitState { it.atRest }.pausedAt)
        onMain { playback.play() }
        playback.awaitClock()
        onMain { playback.pause() }
        playback.awaitState { it.pausedAt != null }
    }

    @Test
    fun aPauseRightAfterASeekDuringPlaybackShowsTheSeekTarget() = inspecting { playback ->
        onMain { playback.play() }
        playback.awaitClock()
        onMain {
            playback.seek(at(2_000))
            playback.pause()
        }
        val rest = playback.awaitState { it.atRest }
        assertEquals(20, rest.inspected.shown?.index)
        assertEquals(at(2_000), rest.pausedAt)
        onMain { playback.inspection.step(FrameStep.NEXT) }
        playback.awaitInspected { it.shown?.index == 21 }
    }

    private fun inspecting(block: suspend PlaybackScreen.(VideoPlayback) -> Unit) = runBlocking {
        val screen = PlaybackScreen(compose)
        val playback = screen.open(video, positions.store)
        playback.awaitOpened()
        screen.block(playback)
        screen.close()
    }
}
