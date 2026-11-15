// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.ui.anchors.LocalTileAnchors
import org.halogenos.apps.folio.ui.anchors.TileAnchors
import org.halogenos.apps.folio.ui.anchors.tileAnchor
import org.halogenos.apps.folio.ui.anchors.tileImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val STAGE = "opening"
private const val PARITY_TOLERANCE = 4
private const val PARITY_OUTLIERS = 40
private const val FRAMES_OF_A_ZERO_LENGTH_ANIMATION = 1

class PhotoOpeningTest {
    @get:Rule val compose = createComposeRule()
    private val anchors = TileAnchors()
    private val full = mutableStateOf<Bitmap?>(null)
    private val pressed = mutableStateOf(false)
    private val opening = mutableStateOf<PhotoOpening?>(null)
    private val relocation = mutableStateOf(0.dp)
    private val transform = PhotoTransform()
    private val item = testPhoto(1, "opening.png")
    private lateinit var preview: Bitmap

    @Test
    fun landscapeThumbnailAndFirstViewerFrameHaveMatchingPixels() {
        verifyOpening(pattern(769, 431), DpSize(104.dp, 151.dp), 90)
    }

    @Test
    fun portraitThumbnailAndFirstViewerFrameHaveMatchingPixels() {
        verifyOpening(pattern(431, 769), DpSize(104.dp, 151.dp), 90)
    }

    @Test
    fun wideThumbnailAndFirstViewerFrameHaveMatchingPixels() {
        verifyOpening(pattern(769, 431), DpSize(280.dp, 210.dp), 80)
    }

    @Test
    fun aPartlyClippedTileKeepsItsCropAndExpandsSmoothly() {
        verifyOpening(pattern(769, 431), DpSize(151.dp, 151.dp), -40)
    }

    @Test
    fun aTransparentThumbnailKeepsItsTileBackingOnTheFirstFrame() {
        verifyOpening(solid(769, 431, 0x804080c0.toInt()), DpSize(104.dp, 151.dp), 90, background = Color(0xff905030))
    }

    @Test
    fun aDecodeArrivingMidOpeningDoesNotReplaceItsGeometry() {
        show(pattern(769, 431), DpSize(104.dp, 151.dp), 90)
        start()
        compose.mainClock.advanceTimeBy(96)
        val before = capture()
        compose.runOnIdle { full.value = solid(1_538, 862, 0xffa06040.toInt()) }
        compose.waitForIdle()
        assertTrue("The decode keeps every shown preview pixel", before.sameAs(capture()))
        compose.mainClock.advanceTimeBy(400)
        val settled = capture()
        assertEquals(0xffa06040.toInt(), settled.getPixel(settled.width / 2, settled.height / 2))
    }

    @Test
    fun aLateMismatchedDecodeBlendsOverOpaquePixelsAndKeepsAnInterruptingZoom() {
        show(solid(769, 431, 0xff2040c0.toInt()), DpSize(104.dp, 151.dp), 90)
        start()
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { full.value = solid(431, 769, 0xffc08020.toInt()) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(48)
        val midpoint = capture()
        val pixel = midpoint.getPixel(midpoint.width / 2, midpoint.height / 2)
        assertTrue("Both photos contribute", android.graphics.Color.red(pixel) in 33..191)
        assertEquals("The blend stays opaque", 255, android.graphics.Color.alpha(pixel))
        compose.runOnIdle {
            pressed.value = true
            transform.update(Zoom(2f), Offset(10_000f, -10_000f))
        }
        compose.mainClock.advanceTimeByFrame()
        val offset = compose.runOnIdle { transform.offset }
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle {
            assertEquals(2f, transform.scale)
            assertEquals(offset, transform.offset)
            pressed.value = false
        }
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle { assertEquals(2f, transform.scale) }
        val settled = capture()
        assertEquals(0xffc08020.toInt(), settled.getPixel(settled.width / 2, settled.height / 2))
    }

    @Test
    fun anOpeningIsClaimedByItsFileAndLeavingThePageShowsTheTileAgain() {
        show(pattern(769, 431), DpSize(104.dp, 151.dp), 90)
        val waiting = PhotoOpening(launch())
        assertNull(waiting.claim(item.copy(bytes = 2)))
        assertTrue(waiting.claim(item) != null)
        start()
        compose.runOnIdle {
            val transition = requireNotNull(opening.value)
            assertEquals(item.key, transition.hiddenTile)
            transition.onPageLeft()
            assertTrue(transition.finished)
        }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(1f, requireNotNull(opening.value).progress)
            assertNull(anchors.hidden)
        }
    }

    @Test
    fun transparentPhotosBlendTheirAlphaOnceAndSettleOnTheDecodedPhoto() {
        show(solid(769, 431, 0x804080c0.toInt()), DpSize(104.dp, 151.dp), 90)
        start()
        compose.mainClock.advanceTimeBy(400)
        val before = capture()
        compose.runOnIdle { full.value = solid(1_538, 862, 0x804080c0.toInt()) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(48)
        val during = capture()
        compose.mainClock.advanceTimeBy(200)
        val after = capture()
        val x = before.width / 2
        val y = before.height / 2
        assertEquals(before.getPixel(x, y), after.getPixel(x, y))
        assertEquals(
            android.graphics.Color.blue(before.getPixel(x, y)).toFloat(),
            android.graphics.Color.blue(during.getPixel(x, y)).toFloat(),
            1f,
        )
        compose.runOnIdle { full.value = solid(1_538, 862, 0x00000000) }
        compose.mainClock.advanceTimeBy(250)
        assertEquals("A clear photo shows the black viewer", 0xff000000.toInt(), capture().getPixel(x, y))
    }

    @Test
    fun movingTheViewportInvalidatesItsOldWindowPosition() {
        show(pattern(769, 431), DpSize(104.dp, 151.dp), 90)
        start()
        compose.mainClock.advanceTimeBy(96)
        assertFalse(requireNotNull(opening.value).finished)
        compose.runOnIdle { relocation.value = 8.dp }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertTrue(requireNotNull(opening.value).finished)
            assertNull(requireNotNull(opening.value).hiddenTile)
        }
    }

    @Test
    fun aZeroAnimationDurationSettlesTheOpeningOnTheFirstFrame() {
        show(pattern(769, 431), DpSize(104.dp, 151.dp), 90)
        val transition = PhotoOpening(launch())
        val frames = object : MonotonicFrameClock {
            private var count = 0

            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                count++
                check(count <= FRAMES_OF_A_ZERO_LENGTH_ANIMATION) { "The opening still runs on frame $count" }
                return onFrame(0L)
            }
        }
        val duration = object : MotionDurationScale {
            override val scaleFactor = 0f
        }
        runBlocking {
            withContext(frames + duration) { transition.onLayoutChanged(OpeningLayout(IntSize(1, 1), Offset.Zero)) }
        }
        assertTrue(transition.finished)
        assertNull(transition.hiddenTile)
    }

    private fun show(image: Bitmap, tile: DpSize, y: Int, background: Color = Color.Transparent) {
        preview = image
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val transition = opening.value
            val viewportOrigin = remember { mutableStateOf<Offset?>(null) }
            HideOpeningTile(anchors, transition)
            CompositionLocalProvider(LocalTileAnchors provides anchors) {
                Box(
                    Modifier.offset { IntOffset(relocation.value.roundToPx(), 0) }.size(360.dp, 640.dp)
                        .clipToBounds().background(Color(0xff303040)).testTag(STAGE)
                        .onGloballyPositioned { viewportOrigin.value = it.positionInWindow() },
                ) {
                    Box(
                        Modifier.offset(32.dp, y.dp).size(tile).tileAnchor(item.key, 3.dp, background)
                            .clip(RoundedCornerShape(3.dp)).background(background),
                    ) {
                        val shown = remember(image) { image.asImageBitmap() }
                        Image(shown, null, Modifier.fillMaxSize().tileImage(shown), contentScale = ContentScale.Crop)
                    }
                    if (transition != null) {
                        PhotoImage(
                            photo = full.value,
                            claimed = remember(transition) { transition.claim(item) },
                            transform = transform,
                            pressed = pressed.value,
                            viewportOrigin = viewportOrigin.value,
                            modifier = Modifier.fillMaxSize().onSizeChanged(transform::resize)
                                .drawBehind { drawRect(Color.Black, alpha = transition.progress) }
                                .graphicsLayer {
                                    scaleX = transform.scale
                                    scaleY = transform.scale
                                    translationX = transform.offset.x
                                    translationY = transform.offset.y
                                },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun launch(): PhotoLaunch {
        val frame = requireNotNull(compose.runOnIdle { anchors.frameOf(item.key) })
        return PhotoLaunch(item.key, item.revision, frame)
    }

    private fun start() {
        val launch = launch()
        compose.runOnIdle { opening.value = PhotoOpening(launch) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun verifyOpening(image: Bitmap, tile: DpSize, y: Int, background: Color = Color.Transparent) {
        show(image, tile, y, background)
        val before = capture()
        start()
        val first = capture()
        var different = 0
        var largest = 0
        for (row in 0 until before.height) {
            for (column in 0 until before.width) {
                val delta = channelDistance(before.getPixel(column, row), first.getPixel(column, row))
                if (delta > PARITY_TOLERANCE) different++
                largest = maxOf(largest, delta)
            }
        }
        assertTrue("First frame: $different pixels differ, by up to $largest", different <= PARITY_OUTLIERS)
        val progress = listOf(64L, 64L, 64L, 160L).map { time ->
            compose.mainClock.advanceTimeBy(time)
            requireNotNull(opening.value).progress
        }
        assertTrue(progress[0] > 0f && progress[0] < progress[1] && progress[1] < progress[2])
        compose.runOnIdle {
            assertTrue(requireNotNull(opening.value).finished)
            assertNull(requireNotNull(opening.value).hiddenTile)
        }
    }

    private fun capture(): Bitmap = compose.onNodeWithTag(STAGE).captureToImage().asAndroidBitmap()

    private fun channelDistance(first: Int, second: Int): Int = listOf<(Int) -> Int>(
        android.graphics.Color::red,
        android.graphics.Color::green,
        android.graphics.Color::blue,
    ).maxOf { channel -> abs(channel(first) - channel(second)) }

    private fun pattern(width: Int, height: Int): Bitmap = solid(width, height, 0xff4080c0.toInt()).apply {
        val canvas = Canvas(this)
        val paint = Paint().apply { color = 0xffffcf80.toInt() }
        canvas.drawRect(width * 0.17f, height * 0.15f, width * 0.46f, height * 0.83f, paint)
        paint.color = 0xff6040a0.toInt()
        canvas.drawCircle(width * 0.73f, height * 0.58f, height * 0.19f, paint)
    }
}
