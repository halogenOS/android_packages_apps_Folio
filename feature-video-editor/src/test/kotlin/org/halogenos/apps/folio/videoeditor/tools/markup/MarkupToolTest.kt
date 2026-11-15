// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.tools.markup.MarkupAddition
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.VideoTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkupToolTest {
    private val facts = twoSecondFacts()
    private val frame = PixelSize(1_920, 1_080)
    private val whole = facts.wholeDocument()
    private val pen = MarkupPen()
    private val corner = MarkupPoint(1_000, 2_000)
    private val noAnnotation: TopmostAnnotation = { _, _ -> null }

    private fun MarkupPen.gesture(
        document: VideoDocument,
        first: MarkupPoint,
        topmost: TopmostAnnotation = noAnnotation,
    ) = (touch(document, EditScope.Whole, first, frame, topmost) as MarkupTouch.Gesture).gesture

    private fun VideoDocument.wholeMarkup(): List<MarkupAnnotation> =
        modules.effective(MarkupModule, EditScope.Whole).annotations

    private fun MarkupGesture.drag(document: VideoDocument, points: List<MarkupPoint>): VideoDocument =
        finished(points.fold(started(document)) { moved, point -> movedTo(moved, point) })

    @Test
    fun theToolRegistryContainsTheMarkupModule() {
        assertSame(MarkupModule, VideoTools(listOf(MarkupTool())).registry[MarkupModule.id])
    }

    @Test
    fun aPartBadgeShowsWhereThePartHasAnnotations() {
        val split = SourceTime.START + MediaDuration.ofSeconds(1)
        val cuts = whole.cuts.split(whole.cuts.splitAt(facts.frames, split) as SplitResult.Splits)
        val (first, second) = cuts.sections.map { it.source }
        val dot = MarkupAnnotations().add(pen.drawing(MarkupShape.PEN, listOf(corner)))
        val marked = VideoDocument(cuts).with(MarkupModule, cuts.partScope(second.start), dot)
        val contributions = MarkupTool().contributions(facts.contextOf(marked))
        assertFalse(contributions.partBadge(first))
        assertTrue(contributions.partBadge(second))
    }

    @Test
    fun aFreehandStrokeStaysWithinThePointLimitAndKeepsItsEnds() {
        val stroke = (0..4_000).map { index -> MarkupPoint(index * 2, if (index % 2 == 0) 0 else 10_000) }
        val drawn = pen.gesture(whole, stroke.first()).drag(whole, stroke.drop(1)).wholeMarkup().single()
        assertTrue(drawn.drawing.points.size <= MarkupModule.MAX_STROKE_POINTS)
        val ends = listOf(drawn.drawing.points.first(), drawn.drawing.points.last())
        assertEquals(listOf(stroke.first(), stroke.last()), ends)
    }

    @Test
    fun aShapeTapBecomesAZeroLengthShape() {
        val rectangle = pen.copy(action = MarkupAction.Draw(MarkupShape.RECTANGLE))
        val tapped = rectangle.gesture(whole, corner).started(whole).wholeMarkup().single()
        assertEquals(listOf(corner, corner), tapped.drawing.points)
        val end = MarkupPoint(8_000, 9_000)
        val dragged = rectangle.gesture(whole, corner).drag(whole, listOf(MarkupPoint(5_000, 5_000), end))
        assertEquals(listOf(corner, end), dragged.wholeMarkup().single().drawing.points)
    }

    @Test
    fun drawingStopsAtTheLimitOfTheScope() {
        val dot = pen.drawing(MarkupShape.PEN, listOf(corner))
        val full = (1..MarkupModule.MAX_PER_SCOPE).fold(whole) { document, _ ->
            (MarkupModule.add(document, EditScope.Whole, dot) as MarkupAddition.Added).document
        }
        val gesture = pen.gesture(full, corner)
        assertSame(full, gesture.drag(full, listOf(MarkupPoint(2_000, 2_000))))
    }

    @Test
    fun selectingMovesTheTouchedAnnotationAndTheEraserRemovesIt() {
        val line = pen.drawing(MarkupShape.LINE, listOf(corner, MarkupPoint(3_000, 2_000)))
        val drawn = (MarkupModule.add(whole, EditScope.Whole, line) as MarkupAddition.Added).document
        val touched: TopmostAnnotation = { markup, _ -> markup.annotations.single() }
        val select = pen.copy(action = MarkupAction.Select).gesture(drawn, corner, touched)
        assertEquals(MarkupSelection(EditScope.Whole, AnnotationId.FIRST), select.selected)
        val moved = select.drag(drawn, listOf(MarkupPoint(1_500, 2_500))).wholeMarkup().single()
        assertEquals(listOf(MarkupPoint(1_500, 2_500), MarkupPoint(3_500, 2_500)), moved.drawing.points)
        val erased = pen.copy(action = MarkupAction.Erase).gesture(drawn, corner, touched).started(drawn)
        assertEquals(emptyList<MarkupAnnotation>(), erased.wholeMarkup())
        assertNull(pen.copy(action = MarkupAction.Erase).gesture(drawn, corner).selected)
    }

    @Test
    fun aTextTouchAsksForTheTextAtItsAnchor() {
        val text = pen.copy(action = MarkupAction.Draw(MarkupShape.TEXT))
        val touch = text.touch(whole, EditScope.Whole, corner, frame, noAnnotation)
        assertEquals(MarkupTouch.PlaceText(MarkupDialog.Text(EditScope.Whole, corner)), touch)
    }
}
