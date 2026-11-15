// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.media.MediaFormat
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.inspection.Display
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VideoInspectionLifecycleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cancelledReverseOperationsKeepThePresentedOriginForTheNextStep() = inspecting {
        for (origin in listOf(45, 59, 61, 90)) {
            seek(origin)
            frame(origin)
            hold(FrameStep.PREVIOUS)
            awaitState { (it.shown?.index ?: origin) <= origin - 2 }
            endHold()
            settled()
            val actual = shown()
            assertEquals(state.shown?.index, actual)
            step(FrameStep.NEXT)
            frame(actual + 1)
        }
    }

    @Test
    fun surfaceReplacementDuringInspectionRestoresAPresentedOrigin() = inspecting {
        seek(30)
        frame(30)
        repeat(SURFACE_REPLACEMENTS) {
            compose.runOnIdle {
                inspection.seek(frames.frame(90).time, Presentation.EXACT)
                visible = false
            }
            compose.waitForIdle()
            compose.runOnIdle { visible = true }
            settled()
            val actual = shown()
            assertEquals(state.shown?.index, actual)
            step(FrameStep.NEXT)
            frame(actual + 1)
        }
    }

    @Test
    fun aSurfaceReattachedWhileDecodingIsBlockedPresentsTheLatestRequest() {
        val open = MutableStateFlow(true)
        val blocking = object : FrameCodecs by DeviceFrameCodecs {
            override suspend fun decoderFor(format: MediaFormat): DeviceDecoder? {
                open.first { it }
                return DeviceFrameCodecs.decoderFor(format)
            }
        }
        inspecting(codecs = blocking) {
            seek(30)
            frame(30)
            open.value = false
            val target = frames.frame(90)
            compose.runOnIdle {
                inspection.seek(target.time, Presentation.EXACT)
                visible = false
            }
            awaitState { it.shown == null }
            compose.runOnIdle { visible = true }
            awaitState { (it.display as? Display.Inspected)?.settling == true }
            compose.runOnIdle { assertNull(state.shown) }
            open.value = true
            awaitState { it.shown == target }
            frame(target.index)
            compose.runOnIdle { assertNull(state.frameFailure) }
        }
    }

    @Test
    fun aReplacedPlayerDuringInspectionPresentsTheRequestAndCanStepAgain() = inspecting {
        seek(30)
        frame(30)
        compose.runOnIdle { inspection.seek(frames.frame(90).time, Presentation.EXACT) }
        replacePlayer()
        player.awaitPrepared()
        settled()
        val actual = shown()
        assertEquals(state.shown?.index, actual)
        step(FrameStep.NEXT)
        frame(actual + 1)
        settled()
    }

    @Test
    fun aReverseHoldStartedAfterPlaybackNearTheEndKeepsItsOrigin() = inspecting {
        seek(114)
        frame(114)
        play()
        pause()
        settled()
        val paused = shown()
        hold(FrameStep.PREVIOUS)
        awaitState { (it.shown?.index ?: paused) <= paused - 2 }
        endHold()
        settled()
        val actual = shown()
        assertTrue(actual < frames.count - 1)
        assertEquals(state.shown?.index, actual)
        step(FrameStep.NEXT)
        frame(actual + 1)
    }

    @Test
    fun largeDependentFramesReconstructAcrossTheKeyframeAndReverseWithoutSkipping() =
        inspecting(InspectionClips.LARGE) {
            ShownFrames(inspection).use { seen ->
                seek(58)
                frame(58)
                step(FrameStep.NEXT, times = 4)
                frame(62)
                val began = seen.mark()
                hold(FrameStep.PREVIOUS)
                val target = frames.frame(59)
                awaitState { it.shown == target }
                endHold()
                settled()
                assertEquals(listOf(61, 60, 59), seen.since(began).take(3))
                val actual = shown()
                assertEquals(state.shown?.index, actual)
                step(FrameStep.NEXT)
                frame(actual + 1)
            }
        }

    private fun inspecting(
        clip: String = InspectionClips.INSPECTION,
        codecs: FrameCodecs = DeviceFrameCodecs,
        block: Inspecting.() -> Unit,
    ) = Inspecting(compose, clip, codecs).use(block)

    private companion object {
        const val SURFACE_REPLACEMENTS = 3
    }
}
