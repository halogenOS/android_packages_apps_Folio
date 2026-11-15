// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import androidx.core.graphics.scale
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.photoeditor.render.edited
import org.halogenos.apps.folio.photoeditor.save.PhotoEncoding
import org.halogenos.apps.folio.photoeditor.save.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val SOURCE_COLOR = 0xff806040.toInt()
private const val TRANSLUCENT_COLOR = 0x80806040.toInt()
private const val LEFT_COLOR = 0xff305070.toInt()
private const val RIGHT_COLOR = 0xffa08040.toInt()
private const val HALF = 5_000
private const val RESAMPLING_ROUNDING = 3
private const val UNPREMULTIPLY_ROUNDING = 1
private const val DISPLAY_WIDTH = 1_024
private val channelShifts = listOf(0, 8, 16)

class ImageTransformsTest {
    @get:Rule val fixtures = EditorFixtures()

    private val brighter = PhotoRecipe(color = ColorState().with(Adjustment.BRIGHTNESS, 1_500))
    private val turnedAndCropped = brighter.turned().let { turned ->
        turned.copy(geometry = turned.geometry.withCrop(CropRegion(bottom = HALF)))
    }

    @Test
    fun turnCropAndToneLeaveTheSourceUntouched() {
        val source = solid(80, 40, SOURCE_COLOR)
        val result = runBlocking { source.edited(turnedAndCropped) }
        assertEquals(40, result.width)
        assertEquals(40, result.height)
        assertClose(toned(SOURCE_COLOR, turnedAndCropped), result.getPixel(20, 20))
        assertEquals(SOURCE_COLOR, source.getPixel(20, 20))
    }

    @Test
    fun transparentPixelsStayTransparentAfterDarkening() {
        val source = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val darker = PhotoRecipe(color = ColorState().with(Adjustment.BRIGHTNESS, -2_000))
        val result = runBlocking { source.edited(darker) }
        assertEquals(0, Color.alpha(result.getPixel(4, 4)))
        assertEquals(0, Color.alpha(source.getPixel(4, 4)))
    }

    @Test
    fun partiallyTransparentColorsKeepTheirAlpha() {
        val source = solid(8, 8, TRANSLUCENT_COLOR)
        val input = source.getPixel(4, 4)
        val result = runBlocking { source.edited(brighter) }
        val actual = result.getPixel(4, 4)
        assertEquals(Color.alpha(input), Color.alpha(actual))
        assertClose(toned(input, brighter), actual, tolerance = UNPREMULTIPLY_ROUNDING)
        assertEquals(input, source.getPixel(4, 4))
    }

    @Test
    fun cancelledRenderingStopsAndKeepsTheSource() {
        val source = solid(100, 100, SOURCE_COLOR)
        assertThrows(CancellationException::class.java) {
            runBlocking {
                cancel()
                source.edited(brighter)
            }
        }
        assertFalse(source.isRecycled)
        assertEquals(SOURCE_COLOR, source.getPixel(50, 50))
    }

    @Test
    fun savedPngMatchesThePreviewAndKeepsTheOriginal() {
        val source = solid(64, 48, SOURCE_COLOR)
        val file = fixtures.photo(source)
        val before = fixtures.bytes(file)
        val preview = runBlocking { source.edited(turnedAndCropped) }
        val result = fixtures.saveLibraryCopy(file, turnedAndCropped)
        val photo = (result as SaveResult.Saved).photo
        assertEquals(PhotoEncoding.PNG.type, photo.type)
        val saved = fixtures.saved(photo)
        assertEquals(preview.width, saved.width)
        assertEquals(preview.height, saved.height)
        assertClose(preview.getPixel(12, 12), saved.getPixel(12, 12))
        assertTrue(before.contentEquals(fixtures.bytes(file)))
    }

    @Test
    fun previewAtDisplaySizeAndTheExportBothMatchTheTonedColors() {
        val source = twoColors(LEFT_COLOR, RIGHT_COLOR)
        val file = fixtures.photo(source)
        val preview = runBlocking { source.scale(DISPLAY_WIDTH, DISPLAY_WIDTH / 2).edited(brighter) }
        val result = fixtures.saveLibraryCopy(file, brighter)
        val photo = (result as SaveResult.Saved).photo
        fixtures.keep(photo)
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val saved = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, photo.uri)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setTargetSize(preview.width, preview.height)
        }
        listOf(preview, saved).forEach { shown ->
            assertClose(toned(LEFT_COLOR, brighter), shown.getPixel(shown.width / 4, shown.height / 2))
            assertClose(toned(RIGHT_COLOR, brighter), shown.getPixel(shown.width * 3 / 4, shown.height / 2))
        }
    }

    private fun twoColors(left: Int, right: Int): Bitmap =
        Bitmap.createBitmap(1_536, 768, Bitmap.Config.ARGB_8888).apply {
            eraseColor(left)
            Canvas(this).drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = right })
        }

    private fun channelDifference(expected: Int, actual: Int, shift: Int) =
        abs(((expected ushr shift) and 255) - ((actual ushr shift) and 255))

    private fun assertClose(expected: Int, actual: Int, tolerance: Int = RESAMPLING_ROUNDING) =
        channelShifts.forEach { shift ->
            val difference = channelDifference(expected, actual, shift)
            assertTrue("Channel at bit $shift differs by $difference", difference <= tolerance)
        }
}
