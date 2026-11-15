// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.net.toUri
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val HELD_FRAMES = 2

class VideoPlaybackResumeTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val positions = TestPositions()

    private val video = playbackClip(frames = 30)

    @After
    fun removeClip() {
        video.delete()
    }

    @Test
    fun playbackResumesAtNormalSpeedFromTheFrameAHoldStoppedAt() = runBlocking {
        val screen = PlaybackScreen(compose)
        val playback = screen.open(video, positions.store)
        val opened = playback.awaitOpened()
        playback.awaitInspected { it.shown != null }
        screen.onMain { playback.inspection.hold(FrameStep.NEXT) }
        playback.awaitInspected { (it.shown?.index ?: 0) >= HELD_FRAMES }
        screen.onMain { playback.inspection.endHold() }
        val inspected = playback.awaitInspected { it.settled }.target
        screen.onMain { playback.play() }
        val resumed = playback.awaitClock()
        val anchor = requireNotNull(resumed.native)
        assertEquals(inspected, resumed.progress.origin)
        assertTrue("Playback resumed at ${anchor.media}", anchor.media >= inspected)
        assertTrue("Playback resumed at ${anchor.media}", anchor.media < inspected + clipFrame)
        assertEquals(1f, anchor.rate, 0f)
        playback.awaitState { it.pausedAt == opened.end }
        screen.close()
    }

    @Test
    fun aPausedPositionIsRestoredWhenTheVideoOpensAgain() = runBlocking {
        val screen = PlaybackScreen(compose)
        val first = screen.open(video, positions.store)
        first.awaitOpened()
        screen.onMain { first.seek(at(1_500)) }
        screen.close()
        val reopenedStore = positions.reopen()
        assertEquals(at(1_500), reopenedStore.get(video.toUri()))
        val reopened = screen.open(video, reopenedStore)
        reopened.awaitState { it.pausedAt == at(1_500) }
        screen.close()
    }

    @Test
    fun aPositionInTheLastSecondOpensTheVideoAtItsStart() = runBlocking {
        positions.store.save(video.toUri(), at(2_500))
        assertEquals(at(2_500), positions.store.get(video.toUri()))
        val screen = PlaybackScreen(compose)
        val playback = screen.open(video, positions.store)
        assertEquals(SourceTime.START, playback.awaitState { it.atRest }.pausedAt)
        screen.close()
    }
}
