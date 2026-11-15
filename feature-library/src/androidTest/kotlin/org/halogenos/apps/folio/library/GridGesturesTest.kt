// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import java.time.ZoneId
import org.halogenos.apps.folio.core.library.GridDensity
import org.halogenos.apps.folio.core.library.timelineSections
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.library.grid.GridSelection
import org.halogenos.apps.folio.library.grid.MediaGrid
import org.halogenos.apps.folio.ui.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private const val SCROLLER_STEPS = 12
private const val EDGE_FRAMES = 30

class GridGesturesTest {
    @get:Rule val compose = createComposeRule()
    private val items = testItems(count = 360, perDay = 9)
    private val library = TestLibrary(items)
    private val grid = LazyGridState()
    private val timelinePosition =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.timeline_position)
    private var selected by mutableStateOf(emptySet<MediaKey>())
    private var selecting by mutableStateOf(false)

    @Before
    fun showGrid() {
        val thumbnails = library.thumbnails
        compose.setContent {
            AppTheme {
                MediaGrid(
                    days = timelineSections(items, ZoneId.systemDefault()),
                    density = GridDensity.MEDIUM,
                    thumbnails = thumbnails,
                    selection = GridSelection(selected, selecting, dragEnabled = true),
                    fastScroll = true,
                    onOpen = {},
                    onToggle = { item -> selected = selected.toggled(item.key) },
                    onSelectionStart = { selecting = true },
                    onSelectRange = { selected = it },
                    state = grid,
                )
            }
        }
    }

    @After
    fun closeLibrary() = library.close()

    private fun Set<MediaKey>.toggled(key: MediaKey) = if (key in this) this - key else this + key

    private fun centerOfTile(index: Int): Offset {
        val tile = compose.onNodeWithContentDescription(testName(index)).fetchSemanticsNode().boundsInRoot
        val origin = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot.topLeft
        return tile.center - origin
    }

    private fun TouchInjectionScope.longPress(position: Offset) {
        down(position)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
    }

    @Test
    fun longPressAndDragSelectsEveryTileBetween() {
        val first = centerOfTile(1)
        val last = centerOfTile(7)
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            longPress(first)
            moveTo(last)
            up()
        }
        compose.runOnIdle {
            assertTrue(selecting)
            assertEquals((1..7).map { items[it].key }.toSet(), selected)
        }
    }

    @Test
    fun draggingBackShrinksTheSelectionToTheAnchor() {
        val anchor = centerOfTile(4)
        val far = centerOfTile(8)
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            longPress(anchor)
            moveTo(far)
            moveTo(anchor)
            up()
        }
        compose.runOnIdle { assertEquals(setOf(items[4].key), selected) }
    }

    @Test
    fun holdingADragAtTheBottomEdgeScrollsAndKeepsSelecting() {
        val start = centerOfTile(0)
        val next = centerOfTile(1)
        val shownBefore = compose.runOnIdle { grid.layoutInfo.visibleItemsInfo.size }
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            longPress(start)
            moveTo(next)
        }
        compose.mainClock.autoAdvance = false
        compose.onNode(hasScrollToIndexAction()).performTouchInput { moveTo(Offset(start.x, height - 1f)) }
        repeat(EDGE_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        compose.onNode(hasScrollToIndexAction()).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            assertTrue(grid.firstVisibleItemIndex > 0)
            assertTrue(selected.size > shownBefore)
            assertEquals(items.take(selected.size).map { it.key }.toSet(), selected)
        }
    }

    @Test
    fun scrollerSetsTheGridToTheRequestedPosition() {
        compose.onNodeWithContentDescription(timelinePosition)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.runOnIdle { assertFalse(grid.canScrollForward) }
        compose.onNodeWithContentDescription(timelinePosition)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.runOnIdle { assertFalse(grid.canScrollBackward) }
    }

    @Test
    fun draggingTheScrollerEdgeMovesThroughTheTimeline() {
        compose.onNodeWithContentDescription(timelinePosition).performTouchInput {
            val edge = width - 1f
            down(Offset(edge, 0f))
            repeat(SCROLLER_STEPS) { step -> moveTo(Offset(edge, height * (step + 1f) / (SCROLLER_STEPS * 2))) }
        }
        compose.runOnIdle {
            assertTrue(grid.canScrollBackward)
            assertTrue(grid.canScrollForward)
        }
        compose.onNodeWithContentDescription(timelinePosition).performTouchInput {
            moveTo(Offset(width - 1f, height - 1f))
            up()
        }
        compose.runOnIdle { assertFalse(grid.canScrollForward) }
    }
}
