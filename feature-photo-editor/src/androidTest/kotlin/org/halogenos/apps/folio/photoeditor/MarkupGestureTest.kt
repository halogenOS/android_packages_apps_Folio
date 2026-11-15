// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.markup.ShapePoints
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.render.edited
import org.halogenos.apps.folio.photoeditor.save.SaveResult
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val SIDE = 128
private const val TOUCH_PIXEL_ROUNDING = 50
private const val VISIBLE_CHANGE = 10

class MarkupGestureTest {
    @get:Rule(order = 0) val fixtures = EditorFixtures()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val label = fixtures.text(R.string.editor_markup)
    private lateinit var file: MediaFile
    private lateinit var edit: PhotoEdit

    private fun show(markup: MarkupAnnotations = MarkupAnnotations()) {
        file = fixtures.photo(solid(SIDE, SIDE, Color.WHITE))
        edit = fixtures.edit(file)
        edit.update { it.copy(markup = markup) }
        compose.setContent {
            val history = edit.history.collectAsState()
            Box(Modifier.size(300.dp)) {
                MarkupOverlay(
                    edit,
                    PixelSize(SIDE, SIDE),
                    PhotoRecipe().geometryRecipe,
                    history.value.current.markup,
                )
            }
        }
    }

    @Test
    fun everyDrawingToolAddsOneUndoableAnnotationThatTheSavedCopyContains() {
        show()
        val before = fixtures.bytes(file)
        val drawn = MarkupAction.GROUPS.flatten().filterIsInstance<MarkupAction.Draw>()
            .filter { it.shape.points != ShapePoints.ANCHOR }
        drawn.forEachIndexed { index, tool ->
            compose.runOnIdle { edit.chooseAction(tool) }
            compose.onNodeWithContentDescription(label).performTouchInput {
                down(at(0.25f, 0.3f))
                moveTo(at(0.4f, 0.4f))
                moveTo(at(0.7f, 0.65f))
                up()
            }
            compose.runOnIdle {
                val annotations = edit.history.value.current.markup.annotations
                assertEquals("${tool.shape} adds an annotation", index + 1, annotations.size)
                val added = annotations.last()
                assertEquals(tool.shape, added.drawing.shape)
                assertNear(MarkupPoint(7_000, 6_500), added.drawing.points.last())
                assertTrue(edit.undo())
                assertEquals(index, edit.history.value.current.markup.annotations.size)
                assertTrue(edit.redo())
                assertEquals(added, edit.history.value.current.markup.annotations.last())
            }
            val alone = PhotoRecipe(markup = MarkupAnnotations().withAnnotations(listOf(drawnLast())))
            val rendered = runBlocking { solid(SIDE, SIDE, Color.WHITE).edited(alone) }
            val changed = rendered.pixelsCount { it != Color.WHITE }
            assertTrue("${tool.shape} changes $changed pixels", changed > VISIBLE_CHANGE)
        }
        val recipe = compose.runOnIdle { edit.history.value.current }
        val result = fixtures.saveLibraryCopy(file, recipe)
        val saved = fixtures.saved((result as SaveResult.Saved).photo)
        assertTrue(saved.pixelsCount { it != Color.WHITE } > VISIBLE_CHANGE)
        assertTrue(before.contentEquals(fixtures.bytes(file)))
    }

    @Test
    fun movingAndErasingAnnotationsAreEachOneUndoStep() {
        val pen = MarkupPen()
        val markup = MarkupAnnotations()
            .add(pen.drawing(MarkupShape.PEN, listOf(MarkupPoint(2_000, 3_000))))
            .add(pen.drawing(MarkupShape.PEN, listOf(MarkupPoint(7_000, 3_000))))
        show(markup)
        compose.runOnIdle { edit.chooseAction(MarkupAction.Select) }
        compose.onNodeWithContentDescription(label).performTouchInput {
            down(at(0.2f, 0.3f))
            moveTo(at(0.3f, 0.4f))
            moveTo(at(0.4f, 0.5f))
            up()
        }
        compose.runOnIdle {
            val moved = edit.history.value.current.markup.annotations.first().drawing
            assertNear(MarkupPoint(4_000, 5_000), moved.points.single())
            assertTrue(edit.undo())
            assertEquals(markup, edit.history.value.current.markup)
            assertTrue(edit.redo())
            edit.chooseAction(MarkupAction.Erase)
        }
        compose.onNodeWithContentDescription(label).performTouchInput {
            down(at(0.4f, 0.5f))
            moveTo(at(0.7f, 0.3f))
            up()
        }
        compose.runOnIdle {
            assertTrue(edit.history.value.current.markup.annotations.isEmpty())
            assertTrue(edit.undo())
            assertEquals(2, edit.history.value.current.markup.annotations.size)
            assertTrue(edit.redo())
            assertTrue(edit.history.value.current.markup.annotations.isEmpty())
        }
    }

    private fun drawnLast() = compose.runOnIdle { edit.history.value.current.markup.annotations.last() }

    private fun TouchInjectionScope.at(x: Float, y: Float) = Offset(width * x, height * y)

    private fun assertNear(expected: MarkupPoint, actual: MarkupPoint) {
        assertTrue("$actual lies near $expected", abs(expected.x - actual.x) <= TOUCH_PIXEL_ROUNDING)
        assertTrue("$actual lies near $expected", abs(expected.y - actual.y) <= TOUCH_PIXEL_ROUNDING)
    }
}
