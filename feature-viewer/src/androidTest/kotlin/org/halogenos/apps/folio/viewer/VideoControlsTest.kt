// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.OpenedContent
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.ui.R as UiR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

private const val NAME = "controls.mp4"

class VideoControlsTest {
    @get:Rule val compose = createComposeRule()

    @get:Rule val positions = TestPositions()

    private val video = playbackClip(frames = 40)
    private val settings = MutableStateFlow(ViewerSettings())
    private var toggles = 0

    @After
    fun removeClip() {
        video.delete()
    }

    @Test
    fun theControlsHideAfterTenIdleSecondsAndAPressOnThemRestartsTheWait() {
        showViewer()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(9_000)
        more.assertExists()
        more.performTouchInput {
            down(center)
            cancel()
        }
        compose.mainClock.advanceTimeBy(9_000)
        more.assertExists()
        compose.mainClock.advanceTimeBy(1_100)
        more.assertDoesNotExist()
        page.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        more.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(11_000)
        more.assertExists()
        more.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(9_000)
        more.assertExists()
        compose.mainClock.advanceTimeBy(1_100)
        more.assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun theFrameButtonsStepAndHoldAndPauseEndsAnAccessibilityHold() = showPage { playback, _ ->
        next.performClick()
        playback.awaitInspected { it.shown?.index == 1 }
        next.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(longPressMillis)
        playback.awaitInspected { it.holding == FrameStep.NEXT }
        button(R.string.pause).assertExists()
        next.performTouchInput { up() }
        val released = playback.awaitState { it.atRest }
        button(R.string.play).assertExists()
        assertEquals(released.inspected.target, released.pausedAt)
        button(UiR.string.previous_frame).performSemanticsAction(SemanticsActions.OnLongClick)
        playback.awaitInspected { it.holding == FrameStep.PREVIOUS }
        button(R.string.pause).performClick()
        playback.awaitInspected { it.holding == null }
        button(R.string.play).assertExists()
    }

    @Test
    fun aDoubleTapZoomsTheVideoAndKeepsTheControls() = showPage { _, transform ->
        page.performTouchInput { doubleClick(center) }
        compose.runOnIdle { assertFalse(transform.fitted) }
        button(R.string.play).assertExists()
        assertEquals(0, toggles)
    }

    private val more: SemanticsNodeInteraction get() = button(R.string.more)

    private val next: SemanticsNodeInteraction get() = button(UiR.string.next_frame)

    private val page: SemanticsNodeInteraction get() = compose.onNodeWithContentDescription(NAME)

    private fun button(label: Int) = compose.onNodeWithContentDescription(targetContext.getString(label))

    private fun showViewer() {
        val file = OpenedContent(video.toUri().toString(), NAME, MimeType("video/mp4"), video.length())
        val requests = ViewerRequests(
            onClose = {},
            onShown = {},
            onEdit = {},
            onCommand = {},
            onInformation = {},
            access = AccessRequest.ASK,
            onRequestAccess = {},
        )
        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                MediaViewer(
                    pages = ViewerContent.Pages(listOf(file), current = 0),
                    services = viewerServices(photos = emptyMap(), positions = positions.store),
                    requests = requests,
                    snackbar = remember { SnackbarHostState() },
                    snackbarHost = {},
                )
            }
        }
    }

    private fun showPage(block: suspend (VideoPlayback, PhotoTransform) -> Unit) = runBlocking {
        val transform = PhotoTransform()
        val taps = PageTaps(edgeStep = { null }, onStep = {}, onToggle = { toggles++ })
        val chrome = VideoChrome(
            visible = true,
            state = ChromeState(interactive = true, onInteraction = {}),
            inset = 0.dp,
            onToggle = {},
        )
        val remembered = CompletableDeferred<VideoPlayback>()
        compose.setContent {
            val playback = rememberVideoPlayback(video.toUri(), positions.store, settings)
            SideEffect { remembered.complete(playback) }
            Box(Modifier.size(360.dp, 640.dp)) {
                VideoPlaybackPage(
                    playback = playback,
                    name = NAME,
                    settings = settings,
                    transform = transform,
                    active = true,
                    taps = taps,
                    chrome = chrome,
                    steps = noSteps,
                    onInteraction = {},
                )
            }
        }
        val playback = remembered.await()
        playback.awaitOpened()
        playback.awaitInspected { it.shown != null }
        block(playback, transform)
    }
}
