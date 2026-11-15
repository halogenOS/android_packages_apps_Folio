// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.reads.MediaRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val VIEWPORT = "photo-viewport"

class PhotoZoomTest {
    @get:Rule val compose = createComposeRule()
    private val color = 0xff4080c0.toInt()
    private val viewport get() = compose.onNodeWithTag(VIEWPORT)

    @Test
    fun pinchAndPanReleaseKeepThePhotoVisibleAndTheTransformFinite() = withPhoto { transform ->
        assertEquals(color, viewport.centerPixel())
        viewport.performTouchInput {
            down(0, center + Offset(-40f, 0f))
            down(1, center + Offset(40f, 0f))
            moveTo(0, center + Offset(-160f, 0f))
            moveTo(1, center + Offset(160f, 0f))
            up(0)
            up(1)
        }
        compose.runOnIdle {
            assertTrue(transform.scale > 1f)
            assertTrue(transform.offset.x.isFinite() && transform.offset.y.isFinite())
        }
        assertEquals("The photo stays visible after the pinch", color, viewport.centerPixel())
        viewport.performTouchInput {
            down(center)
            moveBy(Offset(100f, 80f))
            up()
        }
        compose.runOnIdle { assertTrue(transform.offset.x.isFinite() && transform.offset.y.isFinite()) }
        assertEquals(color, viewport.centerPixel())
        viewport.performTouchInput { doubleClick(center) }
        compose.runOnIdle {
            assertEquals(1f, transform.scale)
            assertEquals(Offset.Zero, transform.offset)
        }
        assertEquals(color, viewport.centerPixel())
    }

    @Test
    fun doubleTapAnimatesScaleAndPositionTogetherInBothDirections() = withPhoto { transform ->
        compose.mainClock.autoAdvance = false
        viewport.performTouchInput { doubleClick(center + Offset(width * 0.12f, 0f)) }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { assertTrue("The zoom starts before its end", transform.scale < 3f) }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle {
            assertTrue("The zoom has frames in between", transform.scale in 1.01f..2.99f)
            assertEquals(-transform.viewport.width * 0.12f * (transform.scale - 1f), transform.offset.x, 0.1f)
            assertEquals(0f, transform.offset.y)
        }
        assertEquals(color, viewport.centerPixel())
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle { assertEquals(3f, transform.scale) }
        viewport.performTouchInput { doubleClick(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle { assertTrue("The return to fit animates too", transform.scale in 1.01f..2.99f) }
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle {
            assertEquals(1f, transform.scale)
            assertEquals(Offset.Zero, transform.offset)
        }
        assertEquals(color, viewport.centerPixel())
    }

    @Test
    fun panAndResetInterruptAZoomWithoutALaterJump() = withPhoto { transform ->
        compose.mainClock.autoAdvance = false
        viewport.performTouchInput { doubleClick(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(96)
        val scale = compose.runOnIdle { transform.scale }
        assertTrue(scale in 1.01f..2.99f)
        viewport.performTouchInput {
            down(center)
            moveBy(Offset(32f, 0f))
            up()
        }
        val panned = compose.runOnIdle {
            assertEquals(scale, transform.scale)
            assertTrue(transform.offset.x > 0f)
            transform.offset
        }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(scale, transform.scale)
            assertEquals(panned, transform.offset)
        }
        viewport.performTouchInput { doubleClick(center) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle { transform.reset() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(1f, transform.scale)
            assertEquals(Offset.Zero, transform.offset)
        }
        assertEquals(color, viewport.centerPixel())
    }

    private fun withPhoto(block: (PhotoTransform) -> Unit) {
        val source = solid(1_280, 640, color).apply {
            Canvas(this).drawRect(288f, 160f, 416f, 480f, Paint().apply { color = 0xffffcf80.toInt() })
        }
        val item = testPhoto(1, "zoom.png")
        val stills = StillSource { _, _ -> MediaRead.Read(source) }
        val bounds = StillBounds(viewport = PixelSize(360, 640), largestBitmap = PixelSize(source.width, source.height))
        val transform = PhotoTransform()
        try {
            compose.setContent {
                Box(Modifier.size(360.dp, 640.dp).background(Color.Black).testTag(VIEWPORT)) {
                    PhotoPage(
                        item,
                        stills,
                        bounds,
                        transform,
                        active = true,
                        taps = zoomOnlyTaps,
                        steps = noSteps,
                    )
                }
            }
            compose.waitForIdle()
            compose.onNodeWithContentDescription(item.fileName).assertExists()
            block(transform)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
