// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

private const val VIEWPORT = "edge-viewport"

class ViewerEdgeNavigationTest {
    @get:Rule val compose = createComposeRule()

    @get:Rule val positions = TestPositions()

    private val colors = listOf(0xffc04040.toInt(), 0xff40c040.toInt(), 0xff4080c0.toInt())
    private val items = colors.indices.map { testPhoto(it, "edge-$it.png") }
    private val viewport get() = compose.onNodeWithTag(VIEWPORT)
    private var closed = false

    @Test
    fun edgeTapsShowTheNeighbourBeforeTheDoubleTapTimeoutAndDoNotReplay() {
        show()
        button(R.string.next)
        awaitPhoto(1)
        button(R.string.next)
        awaitPhoto(2)
        button(R.string.previous)
        awaitPhoto(1)
        button(R.string.previous)
        awaitPhoto(0)
        compose.mainClock.autoAdvance = false
        edge(0.95f)
        compose.mainClock.advanceTimeBy(64)
        assertShown(1)
        compose.mainClock.advanceTimeBy(1_200)
        assertShown(1)
        edge(0.95f)
        compose.mainClock.advanceTimeBy(64)
        assertShown(2)
        edge(0.05f)
        compose.mainClock.advanceTimeBy(64)
        assertShown(1)
        compose.mainClock.advanceTimeBy(1_200)
        assertShown(1)
    }

    @Test
    fun rapidEdgeTapsReadTheLivePageAndStopAtBothEnds() {
        show()
        compose.mainClock.autoAdvance = false
        viewport.performTouchInput {
            down(Offset(width * 0.95f, centerY))
            up()
            advanceEventTime(10)
            down(Offset(width * 0.95f, centerY))
            up()
        }
        compose.mainClock.advanceTimeBy(64)
        assertShown(2)
        edge(0.95f)
        compose.mainClock.advanceTimeBy(64)
        assertShown(2)
        viewport.performTouchInput {
            down(Offset(width * 0.05f, centerY))
            up()
            advanceEventTime(10)
            down(Offset(width * 0.05f, centerY))
            up()
        }
        compose.mainClock.advanceTimeBy(64)
        assertShown(0)
        edge(0.05f)
        compose.mainClock.advanceTimeBy(1_200)
        assertShown(0)
    }

    @Test
    fun aSwipeStartingAtTheEdgeMovesOnlyOnePage() {
        show()
        viewport.performTouchInput { swipeLeft(startX = width * 0.95f, endX = width * 0.15f) }
        awaitPhoto(1)
        compose.mainClock.advanceTimeBy(1_200)
        assertShown(1)
    }

    @Test
    fun aPinchStartingAtTheEdgeAndAShortVerticalDragDoNotStep() {
        show()
        viewport.performTouchInput {
            down(Offset(width * 0.95f, centerY))
            moveBy(Offset(0f, 70f))
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithText(items[0].fileName).assertExists()
        viewport.performTouchInput {
            down(0, Offset(width * 0.9f, centerY))
            down(1, Offset(width * 0.6f, centerY))
            moveTo(0, Offset(width * 0.98f, centerY))
            moveTo(1, Offset(width * 0.4f, centerY))
            up(0)
            up(1)
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText(items[0].fileName).assertExists()
        assertFalse(closed)
    }

    @Test
    fun turnedOffEdgeNavigationLeavesEdgeTapsToTheControls() {
        show(ViewerSettings(edgeNavigation = false))
        compose.mainClock.autoAdvance = false
        edge(0.95f)
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithContentDescription(targetContext.getString(R.string.next)).assertDoesNotExist()
        assertEquals(colors[0], viewport.centerPixel())
    }

    private fun show(settings: ViewerSettings = ViewerSettings(edgeNavigation = true)) {
        val photos = items.zip(colors) { item, color -> item.contentUri to solid(640, 320, color) }.toMap()
        val services = viewerServices(photos, positions.store, settings)
        val requests = ViewerRequests(
            onClose = { closed = true },
            onShown = {},
            onEdit = {},
            onCommand = {},
            onInformation = {},
            access = AccessRequest.ASK,
            onRequestAccess = {},
        )
        compose.setContent {
            val configuration = object : ViewConfiguration by LocalViewConfiguration.current {
                override val doubleTapTimeoutMillis = 1_000L
            }
            CompositionLocalProvider(LocalViewConfiguration provides configuration) {
                Box(Modifier.size(360.dp, 640.dp).background(Color.Black).testTag(VIEWPORT)) {
                    MediaViewer(
                        pages = ViewerContent.Pages(items, current = 0),
                        services = services,
                        requests = requests,
                        snackbar = remember { SnackbarHostState() },
                        snackbarHost = {},
                    )
                }
            }
        }
        awaitPhoto(0)
    }

    private fun awaitPhoto(index: Int) {
        val item: MediaItem = items[index]
        compose.waitForIdle()
        compose.onNodeWithContentDescription(item.fileName).assertExists()
        assertShown(index)
    }

    private fun assertShown(index: Int) {
        compose.onNodeWithText(items[index].fileName).assertExists()
        assertEquals(colors[index], viewport.centerPixel())
    }

    private fun button(label: Int) =
        compose.onNodeWithContentDescription(targetContext.getString(label)).performClick()

    private fun edge(location: Float) = viewport.performTouchInput {
        down(Offset(width * location, centerY))
        up()
    }
}
