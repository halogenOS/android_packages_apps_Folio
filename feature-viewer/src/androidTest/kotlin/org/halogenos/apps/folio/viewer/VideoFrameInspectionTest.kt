// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VideoFrameInspectionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun decodedBFramesVariableTimingAndKeyframeBoundariesStepInPresentationOrder() = inspecting {
        frame(0)
        step(FrameStep.NEXT)
        frame(1)
        step(FrameStep.NEXT)
        frame(2)
        step(FrameStep.PREVIOUS)
        frame(1)
        compose.runOnIdle {
            inspection.seek(SourceTime(50_000), Presentation.EXACT)
            inspection.step(FrameStep.NEXT)
        }
        frame(3)
        step(FrameStep.PREVIOUS)
        frame(2)
        seek(58)
        frame(58)
        step(FrameStep.NEXT, times = 4)
        frame(62)
        step(FrameStep.PREVIOUS, times = 4)
        frame(58)
        compose.runOnIdle {
            inspection.seek(frames.frame(90).time, Presentation.EXACT)
            inspection.step(FrameStep.NEXT)
        }
        frame(91)
        settled()
    }

    @Test
    fun holdsMoveFrameByFrameInBothDirectionsAndReleaseStopsAtTheIssuedFrame() =
        inspecting(InspectionClips.WITH_AUDIO) { verifyHolds() }

    private fun Inspecting.verifyHolds() {
        ShownFrames(inspection).use { seen ->
            seek(30)
            frame(30)
            val forward = seen.mark()
            hold(FrameStep.NEXT)
            awaitState { (it.shown?.index ?: 0) >= 30 + HOLD_SAMPLES }
            val released = compose.runOnIdle {
                inspection.endHold()
                frames.at(state.requested.time).index
            }
            settled()
            assertTrue("Forward hold showed ${seen.since(forward)}", seen.since(forward).rises())
            val paused = shown()
            assertTrue("Released at $released, paused at $paused", paused - released in 0..1)
            val backward = seen.mark()
            hold(FrameStep.PREVIOUS)
            awaitState { (it.shown?.index ?: paused) <= paused - HOLD_SAMPLES }
            endHold()
            settled()
            assertTrue("Backward hold showed ${seen.since(backward)}", seen.since(backward).falls())
            val reversed = shown()
            assertTrue(reversed < paused)
            step(FrameStep.NEXT)
            frame(reversed + 1)
        }
    }

    @Test
    fun naturallyPausedVideoStepsFromVisibleFramesAcrossBothFrameRates() =
        verifyNaturalPauses(InspectionClips.INSPECTION)

    @Test
    fun naturallyPausedAudioVideoStepsFromVisibleFramesAcrossBothFrameRates() =
        verifyNaturalPauses(InspectionClips.WITH_AUDIO)

    @Test
    fun endpointsAndQueuedSeekReverseHoldUseTheDisplayedOrigin() = inspecting {
        frame(0)
        step(FrameStep.PREVIOUS)
        settled()
        frame(0)
        compose.runOnIdle {
            inspection.seek(frames.frame(30).time, Presentation.EXACT)
            inspection.hold(FrameStep.PREVIOUS)
        }
        frame(29)
        endHold()
        settled()
        seek(119)
        frame(119)
        step(FrameStep.NEXT, times = 3)
        settled()
        frame(119)
        step(FrameStep.PREVIOUS)
        frame(118)
        seek(119)
        frame(119)
        hold(FrameStep.NEXT)
        awaitState { it.holding == null && it.requested.end != null }
        compose.runOnIdle {
            inspection.hold(FrameStep.NEXT)
            assertNull(state.holding)
        }
        frame(119)
        seek(0)
        frame(0)
        hold(FrameStep.PREVIOUS)
        awaitState { it.holding == null }
        frame(0)
    }

    @Test
    fun seekingDuringEitherHoldStopsItAndAHoldWithoutOutputsDoesNotBegin() = inspecting {
        for (direction in FrameStep.entries) {
            seek(60)
            frame(60)
            hold(direction)
            awaitState { it.holding == direction }
            seek(30)
            frame(30)
            compose.runOnIdle {
                inspection.endHold()
                assertNull(state.holding)
            }
            settled()
            frame(30)
        }
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        compose.runOnIdle {
            inspection.hold(FrameStep.PREVIOUS)
            assertNull(state.holding)
        }
    }

    @Test
    fun surfaceRecreationRestoresTheExactPausedFrame() = inspecting {
        seek(75)
        frame(75)
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        frame(75)
        step(FrameStep.PREVIOUS)
        frame(74)
    }

    @Test
    fun rotatedVideoAndViewportResizeRetainAspectAndFrameIdentity() = inspecting(InspectionClips.ROTATED) {
        seek(30)
        frame(30, Turn.QUARTER)
        compose.runOnIdle {
            val size = checkNotNull(state.size)
            assertTrue("Portrait rotation must turn the display size: $size", size.height > size.width)
        }
        compose.runOnIdle { viewport = Modifier.size(280.dp, 280.dp) }
        frame(30, Turn.QUARTER)
        step(FrameStep.NEXT)
        frame(31, Turn.QUARTER)
    }

    private fun verifyNaturalPauses(clip: String) = inspecting(clip) {
        for (start in listOf(10, 48, 66, 90, 110)) {
            seek(start)
            frame(start)
            play()
            pause()
            settled()
            val displayed = shown()
            assertEquals(state.shown?.index, displayed)
            assertTrue("A pause needs frames on both sides: $displayed", displayed in 1 until frames.count - 1)
            step(FrameStep.PREVIOUS)
            frame(displayed - 1)
            step(FrameStep.NEXT)
            frame(displayed)
            step(FrameStep.NEXT)
            frame(displayed + 1)
        }
    }

    private fun inspecting(clip: String = InspectionClips.INSPECTION, block: Inspecting.() -> Unit) =
        Inspecting(compose, clip).use(block)

    private companion object {
        const val HOLD_SAMPLES = 4
    }
}
