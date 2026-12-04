// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import org.halogenos.apps.folio.edit.video.Rotation
import org.junit.Assert.assertEquals
import org.junit.Test

class FlipAndTurnTest {
    private val sourceWidth = 160
    private val sourceHeight = 90
    private val sources = listOf(ProjectivePoint(20.0, 15.0), ProjectivePoint(130.0, 40.0), ProjectivePoint(80.0, 75.0))
    private val adjusted = GeometryState(
        rotation = Rotation.DEGREES_90,
        straighten = 500,
        perspectiveHorizontal = -3_000,
        perspectiveVertical = 2_000,
        crop = CropRegion(1_000, 2_000, 8_000, 9_000),
    )

    @Test
    fun `a horizontal flip mirrors the shown frame across its width, crop and adjustments included`() {
        listOf(adjusted, adjusted.copy(flipVertical = true), adjusted.copy(flipHorizontal = true)).forEach { shown ->
            assertShownFrameMoves(shown, shown.flippedHorizontally(), turnsAxes = false) { point ->
                ProjectivePoint(width - point.x, point.y)
            }
        }
    }

    @Test
    fun `a vertical flip mirrors the shown frame across its height, crop and adjustments included`() {
        listOf(adjusted, adjusted.copy(flipHorizontal = true), adjusted.copy(flipVertical = true)).forEach { shown ->
            assertShownFrameMoves(shown, shown.flippedVertically(), turnsAxes = false) { point ->
                ProjectivePoint(point.x, height - point.y)
            }
        }
    }

    @Test
    fun `a turn turns the shown frame a quarter clockwise from every rotation, whichever axes are flipped`() {
        val turnedFrom = Rotation.entries.flatMap { rotation ->
            val uncropped = adjusted.copy(rotation = rotation).withoutCrop()
            listOf(
                uncropped,
                uncropped.copy(flipHorizontal = true),
                uncropped.copy(flipVertical = true),
                uncropped.copy(flipHorizontal = true, flipVertical = true),
            )
        }
        turnedFrom.forEach { shown ->
            assertShownFrameMoves(shown, shown.turned(), turnsAxes = true) { point ->
                ProjectivePoint(height - point.y, point.x)
            }
        }
    }

    private fun GeometryState.transform() = ProjectiveGeometry.create(sourceWidth, sourceHeight, operations.toRecipe())

    private fun assertShownFrameMoves(
        shown: GeometryState,
        changed: GeometryState,
        turnsAxes: Boolean,
        move: GeometryTransform.(ProjectivePoint) -> ProjectivePoint,
    ) {
        val before = shown.transform()
        val after = changed.transform()
        val expectedSize = if (turnsAxes) before.height to before.width else before.width to before.height
        assertEquals("size after changing $shown", expectedSize, after.width to after.height)
        sources.forEach { source ->
            val expected = before.move(before.sourceToOutput.map(source))
            val actual = after.sourceToOutput.map(source)
            assertEquals("x of $source after changing $shown", expected.x, actual.x, MATRIX_ARITHMETIC_ROUNDING)
            assertEquals("y of $source after changing $shown", expected.y, actual.y, MATRIX_ARITHMETIC_ROUNDING)
        }
    }

    private companion object {
        const val MATRIX_ARITHMETIC_ROUNDING = 1e-6
    }
}
