// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.GeometryOp
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.halogenos.apps.folio.edit.geometry.toRecipe
import org.halogenos.apps.folio.edit.render.GeometryPass
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.colors
import org.halogenos.apps.folio.gpu.testing.renderedThrough
import org.halogenos.apps.folio.gpu.testing.size
import org.junit.Assert.assertEquals
import org.junit.Test

private const val RED = 0xffff0000.toInt()
private const val GREEN = 0xff00ff00.toInt()
private const val BLUE = 0xff0000ff.toInt()
private const val WHITE = 0xffffffff.toInt()
private const val YELLOW = 0xffffff00.toInt()
private const val MAGENTA = 0xffff00ff.toInt()
private const val CYAN = 0xff00ffff.toInt()
private const val BLACK = 0xff000000.toInt()
private const val TRANSPARENT = 0
private const val HALF = 5_000
private const val FORTY_FIVE_DEGREES = 4_500

class GlGeometryTest {
    private val chart = argbImage(4, RED, GREEN, BLUE, WHITE, YELLOW, MAGENTA, CYAN, BLACK)

    @Test
    fun cropReadsTheSelectedSourcePixels() =
        assertEquals(listOf(BLUE, WHITE, CYAN, BLACK), reframed(chart, GeometryOp.Crop(CropRegion(left = HALF))))

    @Test
    fun aQuarterTurnTurnsTheFrameClockwise() = assertEquals(
        listOf(YELLOW, RED, MAGENTA, GREEN, CYAN, BLUE, BLACK, WHITE),
        reframed(chart, GeometryOp.Turn(Rotation.DEGREES_90)),
    )

    @Test
    fun aQuarterTurnAndAHorizontalFlipReadTheExpectedCorners() = assertEquals(
        listOf(RED, YELLOW, GREEN, MAGENTA, BLUE, CYAN, WHITE, BLACK),
        reframed(chart, GeometryOp.Turn(Rotation.DEGREES_90), GeometryOp.Flip(horizontal = true, vertical = false)),
    )

    @Test
    fun aVerticalFlipAndAHalfTurnAreDistinct() {
        assertEquals(
            listOf(YELLOW, MAGENTA, CYAN, BLACK, RED, GREEN, BLUE, WHITE),
            reframed(chart, GeometryOp.Flip(horizontal = false, vertical = true)),
        )
        assertEquals(
            listOf(BLACK, CYAN, MAGENTA, YELLOW, WHITE, BLUE, GREEN, RED),
            reframed(chart, GeometryOp.Turn(Rotation.DEGREES_180)),
        )
    }

    @Test
    fun straighteningKeepsTheWholeFrameInsideSourcePixels() = assertEquals(
        setOf(RED),
        reframed(argbImage(2, RED, RED, RED, RED), GeometryOp.Straighten(FORTY_FIVE_DEGREES)).toSet(),
    )

    @Test
    fun projectiveSamplingLeavesPixelsOutsideTheSourceTransparent() {
        val square = argbImage(2, RED, GREEN, BLUE, WHITE)
        val shifted = GeometryPass(ProjectiveMatrix.translation(1.0, 0.0), square.size, square.size)
        assertEquals(listOf(GREEN, TRANSPARENT, WHITE, TRANSPARENT), sampled(square, shifted))
    }

    private fun reframed(image: ArgbImage, vararg operations: GeometryOp): List<Int> {
        val transform = ProjectiveGeometry.create(image.width, image.height, operations.toList().toRecipe())
        val output = PixelSize(transform.width, transform.height)
        return sampled(image, GeometryPass(transform.outputToSource, image.size, output))
    }

    private fun sampled(image: ArgbImage, pass: GeometryPass): List<Int> =
        image.renderedThrough(WorkingFormat.RGBA8, pass).colors
}
