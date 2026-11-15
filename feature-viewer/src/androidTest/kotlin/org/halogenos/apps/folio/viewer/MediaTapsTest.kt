// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.viewer.PageStep
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val SURFACE = "tap-surface"

class MediaTapsTest {
    @get:Rule val compose = createComposeRule()
    private val taps = mutableListOf<Int>()
    private var doubles = 0
    private val surface get() = compose.onNodeWithTag(SURFACE)

    @Test
    fun edgesDispatchOnReleaseAndRapidTapsDoNotMergeOrReplay() {
        show()
        surface.performTouchInput { down(Offset(width * 0.9f, centerY)) }
        assertTaps()
        surface.performTouchInput { up() }
        assertTaps(1)
        surface.performTouchInput {
            advanceEventTime(10)
            down(Offset(width * 0.9f, centerY))
            up()
            advanceEventTime(10)
            down(Offset(width * 0.1f, centerY))
            up()
        }
        assertTaps(1, 1, -1)
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(1, 1, -1)
        assertDoubles(0)
    }

    @Test
    fun centerSingleTapWaitsAndCenterDoubleTapOnlyZooms() {
        show()
        surface.performTouchInput {
            down(center)
            up()
        }
        assertTaps()
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(0)
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(250)
            down(center)
            up()
        }
        assertDoubles(1)
        assertTaps(0)
    }

    @Test
    fun disabledEdgeStepsKeepDoubleTapZoomAtTheEdge() {
        show(immediate = false)
        surface.performTouchInput {
            down(Offset(width * 0.9f, centerY))
            up()
            advanceEventTime(250)
            down(Offset(width * 0.9f, centerY))
            up()
        }
        assertDoubles(1)
        assertTaps()
    }

    @Test
    fun exactEdgeThresholdsStayInTheMiddleAndInnerTapsWait() {
        show()
        surface.performTouchInput {
            down(Offset(width * 0.81f, centerY))
            up()
        }
        assertTaps()
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(0)
    }

    @Test
    fun centerThenEdgeBeforeTheMinimumIntervalStepsWithoutTogglingOrZooming() {
        show()
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(10)
            down(Offset(width * 0.9f, centerY))
            up()
        }
        assertTaps(1)
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(1)
        assertDoubles(0)
    }

    @Test
    fun anEarlySecondEdgePressHeldPastTheTimeoutStillStepsOnRelease() {
        show()
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(10)
            down(Offset(width * 0.9f, centerY))
        }
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps()
        surface.performTouchInput { up() }
        assertTaps(1)
        assertDoubles(0)
    }

    @Test
    fun anEarlyCenterPressReleasedPastTheEdgeThresholdStepsAtOnce() {
        show()
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(10)
            down(Offset(width * 0.82f - 1f, centerY))
            moveTo(Offset(width * 0.82f + 1f, centerY))
            up()
        }
        assertTaps(1)
        assertDoubles(0)
    }

    @Test
    fun anEarlyEdgePressReleasedInTheMiddleKeepsTheDoubleTapMinimum() {
        show()
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(10)
            down(Offset(width * 0.82f + 1f, centerY))
            moveTo(Offset(width * 0.82f - 1f, centerY))
            up()
        }
        assertTaps()
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(0)
        assertDoubles(0)
    }

    @Test
    fun aCancelledFirstTapDoesNothingAndACancelledSecondTapKeepsTheFirst() {
        show()
        surface.performTouchInput {
            down(Offset(width * 0.9f, centerY))
            cancel()
        }
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps()
        surface.performTouchInput {
            down(center)
            up()
            advanceEventTime(250)
            down(Offset(width * 0.9f, centerY))
            cancel()
        }
        assertTaps(0)
        assertDoubles(0)
    }

    @Test
    fun edgeThenCenterStartsAnIndependentCenterTap() {
        show()
        surface.performTouchInput {
            down(Offset(width * 0.1f, centerY))
            up()
            advanceEventTime(10)
            down(center)
            up()
        }
        assertTaps(-1)
        compose.mainClock.advanceTimeBy(1_200)
        assertTaps(-1, 0)
    }

    private fun show(immediate: Boolean = true) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val configuration = object : ViewConfiguration by LocalViewConfiguration.current {
                override val doubleTapTimeoutMillis = 1_000L
                override val doubleTapMinTimeMillis = 200L
            }
            CompositionLocalProvider(LocalViewConfiguration provides configuration) {
                Box(
                    Modifier.size(300.dp, 200.dp).testTag(SURFACE).pointerInput(Unit) {
                        fun step(position: Offset) = PageStep.atEdge(position.x / size.width)
                        detectMediaTaps(
                            isImmediate = { immediate && step(it) != null },
                            onTap = { taps += step(it)?.delta ?: 0 },
                            onDoubleTap = { doubles++ },
                        )
                    },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun assertTaps(vararg expected: Int) = compose.runOnIdle { assertEquals(expected.toList(), taps) }

    private fun assertDoubles(expected: Int) = compose.runOnIdle { assertEquals(expected, doubles) }
}
