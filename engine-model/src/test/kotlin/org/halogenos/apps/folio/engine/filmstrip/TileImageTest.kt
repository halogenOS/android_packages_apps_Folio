// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WHITE = 0xFFFFFFFF.toInt()
private const val BLACK = 0xFF000000.toInt()
private const val RED = 0xFFFF0000.toInt()
private const val LIMITED_BLACK = 16
private const val LIMITED_WHITE = 235
private const val CHROMA_ZERO = 128
private const val CODE_ROUNDING_STEPS = 3
private val CHANNEL_SHIFTS = listOf(16, 8, 0)

class TileImageTest {
    private val limited601 = YuvToArgb(YuvEncoding(kr = 0.299, kb = 0.114, ColorRange.LIMITED))
    private val limited709 = YuvToArgb(YuvEncoding(kr = 0.2126, kb = 0.0722, ColorRange.LIMITED))

    @Test
    fun limitedRangeBlackAndWhiteReachTheEndsOfTheRgbRange() {
        assertEquals(BLACK, limited601.argb(LIMITED_BLACK, CHROMA_ZERO, CHROMA_ZERO))
        assertEquals(WHITE, limited601.argb(LIMITED_WHITE, CHROMA_ZERO, CHROMA_ZERO))
    }

    @Test
    fun fullRangeUsesEveryLumaCode() {
        val full = YuvToArgb(YuvEncoding(kr = 0.2126, kb = 0.0722, ColorRange.FULL))
        assertEquals(BLACK, full.argb(0, CHROMA_ZERO, CHROMA_ZERO))
        assertEquals(WHITE, full.argb(255, CHROMA_ZERO, CHROMA_ZERO))
    }

    @Test
    fun theLumaWeightsChooseTheMatrix() {
        assertCloseToRed(limited601.argb(81, 90, 240))
        assertCloseToRed(limited709.argb(63, 102, 240))
    }

    @Test
    fun aTurnedFrameIsScaledUpright() {
        val leftWhite = frame(PixelSize(4, 2)) { x, _ -> if (x < 2) LIMITED_WHITE else LIMITED_BLACK }
        val across = PixelSize(2, 1)
        val down = PixelSize(1, 2)
        assertEquals(listOf(WHITE, BLACK), leftWhite.scaledTile(Rotation.DEGREES_0, across, limited601).toList())
        assertEquals(listOf(WHITE, BLACK), leftWhite.scaledTile(Rotation.DEGREES_90, down, limited601).toList())
        assertEquals(listOf(BLACK, WHITE), leftWhite.scaledTile(Rotation.DEGREES_180, across, limited601).toList())
        assertEquals(listOf(BLACK, WHITE), leftWhite.scaledTile(Rotation.DEGREES_270, down, limited601).toList())
    }

    @Test
    fun theCropPlacesTheVisibleAreaInsideTheDecodedPlanes() {
        val padded = frame(PixelSize(6, 4), FrameCrop(left = 2, top = 2, PixelSize(2, 2))) { x, y ->
            if (x >= 2 && y >= 2) LIMITED_WHITE else LIMITED_BLACK
        }
        assertEquals(listOf(WHITE), padded.scaledTile(Rotation.DEGREES_0, PixelSize(1, 1), limited601).toList())
    }

    private fun frame(
        planes: PixelSize,
        crop: FrameCrop = FrameCrop(left = 0, top = 0, planes),
        luma: (Int, Int) -> Int,
    ): YuvFrame {
        val chroma = PixelSize(planes.width / 2, planes.height / 2)
        val lumaSamples = ByteBuffer.allocate(planes.width * planes.height)
        repeat(planes.height) { y -> repeat(planes.width) { x -> lumaSamples.put(luma(x, y).toByte()) } }
        lumaSamples.flip()
        val chromaSamples = { ByteBuffer.wrap(ByteArray(chroma.width * chroma.height) { CHROMA_ZERO.toByte() }) }
        return YuvFrame(
            luma = PlaneSamples(lumaSamples, rowStride = planes.width, pixelStride = 1),
            blue = PlaneSamples(chromaSamples(), rowStride = chroma.width, pixelStride = 1),
            red = PlaneSamples(chromaSamples(), rowStride = chroma.width, pixelStride = 1),
            crop = crop,
        )
    }

    private fun assertCloseToRed(actual: Int) {
        CHANNEL_SHIFTS.forEach { shift ->
            val difference = (RED shr shift and 0xFF) - (actual shr shift and 0xFF)
            val withinRounding = difference in -CODE_ROUNDING_STEPS..CODE_ROUNDING_STEPS
            assertTrue("Channel at bit $shift of ${Integer.toHexString(actual)}", withinRounding)
        }
    }
}
