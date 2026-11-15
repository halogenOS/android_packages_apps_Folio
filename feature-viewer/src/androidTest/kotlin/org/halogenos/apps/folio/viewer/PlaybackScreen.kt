// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.core.net.toUri
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.fixtures.PlaybackClips
import org.halogenos.apps.folio.inspection.InspectionState
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.viewer.PlaybackPhase.Opened
import org.junit.Assert.assertTrue

internal val clipFrame = MediaDuration.ofSeconds(1) / PlaybackClips.FRAMES_PER_SECOND.toLong()

internal fun at(milliseconds: Long) = SourceTime.START + MediaDuration.ofMilliseconds(milliseconds)

internal fun playbackClip(frames: Int): File = fixtureClip(PlaybackClips.name(frames))

internal val PlaybackState.atRest: Boolean
    get() = when (val phase = phase) {
        PlaybackPhase.Opening -> false
        is PlaybackPhase.Failed -> true
        is Opened -> phase.motion == PlaybackMotion.Paused && inspected.atRest
    }

internal val PlaybackState.pausedAt: SourceTime?
    get() = inspected.target.takeIf { (phase as? Opened)?.motion == PlaybackMotion.Paused }

internal suspend fun VideoPlayback.awaitState(condition: (PlaybackState) -> Boolean): PlaybackState {
    val reached = state.first { condition(it) || it.atRest }
    assertTrue("The playback came to rest at $reached", condition(reached))
    return reached
}

internal suspend fun VideoPlayback.awaitOpened(condition: (PlaybackState) -> Boolean = { true }): Opened =
    awaitState { it.phase is Opened && condition(it) }.phase as Opened

internal suspend fun VideoPlayback.awaitClock(): PlaybackMotion.Playing =
    awaitOpened { it.playing?.native != null }.motion as PlaybackMotion.Playing

internal suspend fun VideoPlayback.awaitInspected(condition: (InspectionState) -> Boolean): InspectionState =
    awaitState { condition(it.inspected) }.inspected

private val PlaybackState.playing: PlaybackMotion.Playing?
    get() = (phase as? Opened)?.motion as? PlaybackMotion.Playing

private class ShownClip(val clip: File, val positions: PlaybackPositions)

internal class PlaybackScreen(private val compose: ComposeContentTestRule) {
    private val settings = MutableStateFlow(ViewerSettings())
    private var shown by mutableStateOf<ShownClip?>(null)
    private var playback: VideoPlayback? = null

    init {
        compose.setContent {
            shown?.let { clip ->
                val playback = rememberVideoPlayback(clip.clip.toUri(), clip.positions, settings)
                SideEffect { this.playback = playback }
                InspectionSurface(playback.inspection, Modifier.fillMaxSize())
            }
        }
    }

    fun open(clip: File, positions: PlaybackPositions): VideoPlayback {
        compose.runOnIdle { shown = ShownClip(clip, positions) }
        return compose.runOnIdle { checkNotNull(playback) }
    }

    fun close() {
        compose.runOnIdle {
            shown = null
            playback = null
        }
        compose.waitForIdle()
    }

    fun <T> onMain(action: () -> T): T = compose.runOnUiThread(action)
}
