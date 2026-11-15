// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.photo

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.video.Rotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoHistoryTest {
    private fun PhotoRecipe.with(adjustment: Adjustment, value: Int) = copy(color = color.with(adjustment, value))

    @Test
    fun `a continuous adjustment is one undo step and a new edit invalidates redo`() {
        val history = EditHistory(PhotoRecipe())
        val gesture = history.beginGesture()
        for (value in 1..50) history.change(history.current.with(Adjustment.BRIGHTNESS, value * 100))
        gesture.commit()
        assertEquals(1, history.state.value.undo.size)
        history.undo()
        assertEquals(PhotoRecipe(), history.current)
        history.redo()
        assertEquals(5_000, history.current.color[Adjustment.BRIGHTNESS])
        history.undo()
        history.change(history.current.turned())
        assertFalse(history.state.value.canRedo)
        assertTrue(history.state.value.canUndo)
    }

    @Test
    fun `empty gestures and neutral filter strength do not create edits`() {
        val history = EditHistory(PhotoRecipe())
        val gesture = history.beginGesture()
        history.change(history.current)
        gesture.commit()
        assertFalse(history.state.value.canUndo)
        assertFalse(PhotoRecipe(filter = FilterState(strength = 5_000)).changed)
        assertFalse(PhotoRecipe(filter = FilterState(FilterStyle.VIVID, strength = 0)).changed)
        assertTrue(PhotoRecipe(filter = FilterState(FilterStyle.VIVID)).changed)
        assertTrue(PhotoRecipe().with(Adjustment.TINT, 1_000).changed)
    }

    @Test
    fun `unchanged recipes are recognized after reset`() {
        assertFalse(PhotoRecipe().changed)
        assertTrue(PhotoRecipe(geometry = GeometryState(rotation = Rotation.DEGREES_90)).changed)
        assertTrue(PhotoRecipe().with(Adjustment.BRIGHTNESS, 1_000).changed)
        assertTrue(PhotoRecipe(geometry = GeometryState().withCrop(CropRegion(left = 2_500))).changed)
        assertEquals(PhotoRecipe(), PhotoRecipe().with(Adjustment.BRIGHTNESS, 1_000).with(Adjustment.BRIGHTNESS, 0))
    }

    @Test
    fun `pasting adjustments retains geometry and annotations`() {
        val annotation = MarkupDrawing(shape = MarkupShape.PEN, points = listOf(MarkupPoint(2_000, 4_000)))
        val target = PhotoRecipe(
            geometry = GeometryState(rotation = Rotation.DEGREES_90).withCrop(CropRegion(1_000, 2_000, 8_000, 9_000)),
            markup = MarkupAnnotations().add(annotation),
        )
        val color = ColorState().with(Adjustment.EXPOSURE, 2_000)
        val copied = PhotoRecipe(color = color, filter = FilterState(FilterStyle.COOL))
        val result = target.withAdjustmentsOf(copied)
        assertEquals(PhotoRecipe(target.geometry, copied.color, copied.filter, target.markup), result)
    }

    @Test
    fun `a recipe round trips through its stored form and rejects unknown keys`() {
        val anchor = listOf(MarkupPoint(5_000, 5_000))
        val annotation = MarkupDrawing(shape = MarkupShape.TEXT, points = anchor, text = "Hi")
        val recipe = PhotoRecipe(
            geometry = GeometryState(flipVertical = true).withAspect(CropAspect.SQUARE, AspectRatio(3, 2)),
            markup = MarkupAnnotations().add(annotation),
        ).with(Adjustment.SHADOWS, -3_000)
        assertEquals(recipe, PhotoRecipe.decode(recipe.encode()))
        val extra = recipe.encode().replaceFirst("{", "{\"extra\":1,")
        assertThrows(IllegalArgumentException::class.java) { PhotoRecipe.decode(extra) }
    }
}
