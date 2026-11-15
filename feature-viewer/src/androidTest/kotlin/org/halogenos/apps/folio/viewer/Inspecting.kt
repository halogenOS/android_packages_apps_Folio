// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.inspection.FrameIndexState
import org.halogenos.apps.folio.inspection.FrameInspection
import org.halogenos.apps.folio.inspection.Handover
import org.halogenos.apps.folio.inspection.InspectionState
import org.halogenos.apps.folio.inspection.SteppedFrames
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

private const val VIEWPORT = "inspection-viewport"

val InspectionState.atRest: Boolean get() = settled && (shown != null || frameFailure != null)

internal class Inspecting(
    private val compose: ComposeContentTestRule,
    clipName: String = InspectionClips.INSPECTION,
    codecs: FrameCodecs = DeviceFrameCodecs,
) : AutoCloseable {
    private val clip = fixtureClip(clipName)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val created = compose.runOnUiThread {
        val inspection = FrameInspection(targetContext, clip.toUri(), SteppedFrames.OfSource, codecs)
        val player = TestPlayer(clip.toUri())
        inspection.connect(player)
        inspection to player
    }

    val inspection: FrameInspection = created.first

    var player: TestPlayer = created.second
        private set

    val frames: FrameIndex

    var visible by mutableStateOf(true)

    var viewport: Modifier by mutableStateOf(Modifier.fillMaxSize())

    val state: InspectionState get() = inspection.state.value

    init {
        compose.setContent {
            Box(viewport.testTag(VIEWPORT)) {
                if (visible) InspectionSurface(inspection, Modifier.fillMaxSize())
            }
        }
        val index = runBlocking { inspection.state.first { it.index != FrameIndexState.Reading } }.index
        frames = checkNotNull((index as? FrameIndexState.Read)?.video?.frames) { "No frame index of $clipName: $index" }
        player.awaitPrepared()
    }

    fun awaitState(condition: (InspectionState) -> Boolean): InspectionState = runBlocking {
        val reached = inspection.state.first { condition(it) || it.atRest }
        assertTrue("The inspection came to rest at $reached", condition(reached))
        reached
    }

    fun shown(turn: Turn = Turn.NONE): Int = compose.onNodeWithTag(VIEWPORT).shownFrame(turn)

    fun frame(expected: Int, turn: Turn = Turn.NONE) {
        awaitState { it.shown?.index == expected }
        assertEquals(expected, shown(turn))
    }

    fun settled() {
        awaitState { it.atRest }
        compose.runOnIdle { assertNull(state.frameFailure) }
    }

    fun seek(index: Int) = compose.runOnIdle { inspection.seek(frames.frame(index).time, Presentation.EXACT) }

    fun step(step: FrameStep, times: Int = 1) = compose.runOnIdle { repeat(times) { inspection.step(step) } }

    fun hold(step: FrameStep) = compose.runOnIdle { inspection.hold(step) }

    fun endHold() = compose.runOnIdle { inspection.endHold() }

    fun play() {
        val handover = compose.runOnUiThread {
            scope.async(start = CoroutineStart.UNDISPATCHED) { inspection.handBack() }
        }
        assertEquals(Handover.PLAYER_SHOWN, runBlocking { handover.await() })
        compose.runOnUiThread { player.start() }
    }

    fun pause() = compose.runOnIdle { inspection.pause() }

    fun replacePlayer() = compose.runOnIdle {
        inspection.connect(null)
        player.close()
        player = TestPlayer(clip.toUri())
        inspection.connect(player)
    }

    override fun close() {
        compose.runOnIdle {
            inspection.close()
            player.close()
        }
        scope.cancel()
        clip.delete()
    }
}

fun FrameIndex.frame(index: Int): Frame =
    generateSequence(at(SourceTime.START)) { adjacent(it, FrameStep.NEXT) }.elementAt(index)
