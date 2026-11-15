// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.markup

import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.markup.OverlayPass
import org.halogenos.apps.folio.edit.markup.simplifyFreehand
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.decoded
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.passesAt
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.reread
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkupModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val frame = PixelSize(1_920, 1_080)
    private val thirds = VideoDocument(cutsOf(seconds(10)).splitting(seconds(4)).splitting(seconds(7)))

    private fun annotation(
        shape: MarkupShape = MarkupShape.PEN,
        points: List<MarkupPoint> = listOf(MarkupPoint(0, 10_000), MarkupPoint(5_000, 5_000)),
        argb: Int = 0xffff3b30.toInt(),
        widthPerMille: Int = 8,
        opacityPerMille: Int = 1_000,
        text: String? = null,
    ) = MarkupDrawing(shape, points, Argb(argb), widthPerMille, opacityPerMille, text)

    @Test
    fun `every attribute and the id counter round trip`() {
        val state = MarkupAnnotations()
            .add(annotation(argb = 0xff102030.toInt(), widthPerMille = 7, opacityPerMille = 630))
            .add(annotation(shape = MarkupShape.TEXT, points = listOf(MarkupPoint(1_234, 9_876)), text = "Frame 🎞"))
        val stored =
            """{"annotations":[{"id":1,"drawing":{"shape":"pen","points":[[0,10000],[5000,5000]],""" +
                """"color":-15720400,"widthPerMille":7,"opacityPerMille":630,"text":null}},""" +
                """{"id":2,"drawing":{"shape":"text","points":[[1234,9876]],""" +
                """"color":-50384,"widthPerMille":8,"opacityPerMille":1000,"text":"Frame 🎞"}}],"nextId":3}"""
        assertEquals(Json.parseToJsonElement(stored), Json.encodeToJsonElement(MarkupModule.state.serializer, state))
        assertEquals(state, MarkupModule.decoded(Json.parseToJsonElement(stored)))
        assertEquals(state, MarkupModule.roundTripped(state))
    }

    @Test
    fun `annotation ids are unique across scopes and draft restoration`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(7)))
        val second = MarkupAnnotation(AnnotationId(2), annotation())
        val document = thirds
            .with(MarkupModule, EditScope.Whole, MarkupAnnotations().add(annotation()))
            .with(MarkupModule, part, MarkupAnnotations().withAnnotations(listOf(second)))
        assertEquals(AnnotationId(3), document.nextAddedId())
        val restored = facts.reread(VideoDraft(document), MarkupModule)
        assertEquals(DraftRead.Restored(VideoDraft(document)), restored)
        val restoredDocument = (restored as DraftRead.Restored).draft.document
        assertEquals(AnnotationId(3), restoredDocument.nextAddedId())
        val ids = restoredDocument.modules.all(MarkupModule).flatMap { it.annotations }.map { it.id.value }
        assertEquals(listOf(1, 2), ids)
    }

    @Test
    fun `the default is an empty state that is not stored`() {
        assertEquals(MarkupAnnotations(), MarkupModule.default)
        assertEquals(MarkupAnnotations(), MarkupModule.roundTripped(MarkupModule.default))
        assertEquals(ModuleStates.EMPTY, ModuleStates.EMPTY.with(MarkupModule, EditScope.Whole, MarkupModule.default))
    }

    @Test
    fun `ids come from the state and are not reused after removal`() {
        val next = MarkupAnnotations().add(annotation()).add(annotation()).remove(AnnotationId.FIRST).add(annotation())
        assertEquals(listOf(2, 3), next.annotations.map { it.id.value })
        assertEquals(AnnotationId(4), next.nextId)
    }

    @Test
    fun `freehand simplification drops collinear points and is deterministic`() {
        val collinear = (0..200).map { MarkupPoint(it * 50, it * 25) }
        assertEquals(listOf(collinear.first(), collinear.last()), simplifyFreehand(collinear, frame))
        val stroke = (0..4_000).map { index -> MarkupPoint(index * 2, if (index % 2 == 0) 0 else 10_000) }
        val first = simplifyFreehand(stroke, frame)
        assertEquals(first, simplifyFreehand(stroke, frame))
        assertEquals(stroke.first(), first.first())
        assertEquals(stroke.last(), first.last())
    }

    @Test
    fun `a part overlay follows the whole overlay inside its part`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(7)))
        val wholeState = MarkupAnnotations().add(annotation(argb = 0xff010203.toInt()))
        val partState = MarkupAnnotations().add(annotation(argb = 0xff040506.toInt()))
        val document = thirds
            .with(MarkupModule, EditScope.Whole, wholeState)
            .with(MarkupModule, part, partState)
        val video = facts.plan(document, MarkupModule).video
        val whole = OverlayPass(wholeState.annotations)
        assertEquals(listOf(whole), video.segments.passesAt(result(seconds(1))))
        val inside = listOf(whole, OverlayPass(partState.annotations))
        assertEquals(inside, video.segments.passesAt(result(seconds(5))))
        assertEquals(inside, video.sourceSegments.passesAt(source(seconds(5))))
        val other = EditScope.Part(sourceSpan(0, seconds(4)))
        assertEquals(MarkupAnnotations(), document.modules.effective(MarkupModule, other))
    }

    @Test
    fun `splitting propagates the same part annotations to both halves`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(7)))
        val partState = MarkupAnnotations().add(annotation())
        val document = thirds.with(MarkupModule, part, partState)
        val split = document.split(document.cuts.splitAt(facts.frames, source(seconds(5))) as SplitResult.Splits)
        for (half in listOf(sourceSpan(seconds(4), seconds(5)), sourceSpan(seconds(5), seconds(7)))) {
            assertEquals(partState, split.modules[MarkupModule, EditScope.Part(half)])
        }
    }
    private fun full(scope: EditScope, document: VideoDocument): VideoDocument {
        val stroke = annotation(shape = MarkupShape.HIGHLIGHTER)
        return (1..MarkupModule.MAX_PER_SCOPE).fold(document) { filled, _ -> filled.added(scope, stroke) }
    }

    @Test
    fun `a scope and the document stop taking annotations at their limits`() {
        val fullWhole = full(EditScope.Whole, thirds)
        assertEquals(MarkupAdditionLimit.SCOPE, MarkupModule.additionLimit(fullWhole, EditScope.Whole))
        assertEquals(
            MarkupAddition.Refused(MarkupAdditionLimit.SCOPE),
            MarkupModule.add(fullWhole, EditScope.Whole, annotation()),
        )
        val cuts = (2L..8L step 2).fold(cutsOf(seconds(10))) { split, at -> split.splitting(seconds(at)) }
        val fifths = VideoDocument(cuts)
        val parts = fifths.cuts.sections.map { EditScope.Part(it.source) }
        val document = (listOf(EditScope.Whole) + parts.take(4)).fold(fifths) { filled, scope -> full(scope, filled) }
        val last = parts.last()
        assertEquals(MarkupAdditionLimit.DOCUMENT, MarkupModule.additionLimit(document, last))
        assertEquals(
            MarkupAddition.Refused(MarkupAdditionLimit.DOCUMENT),
            MarkupModule.add(document, last, annotation()),
        )
        assertNull(MarkupModule.additionLimit(thirds, EditScope.Whole))
    }

    @Test
    fun `an added annotation takes the next id of the whole document`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(7)))
        val document = thirds.added(EditScope.Whole, annotation()).added(part, annotation())
        assertEquals(listOf(AnnotationId(2)), document.modules[MarkupModule, part]?.annotations?.map { it.id })
        assertEquals(AnnotationId(3), document.nextAddedId())
    }

    @Test
    fun `a bounded stroke keeps both ends and at most the stroke limit of points`() {
        val stroke = (0..4_000).map { index -> MarkupPoint(index * 2, if (index % 2 == 0) 0 else 10_000) }
        val bounded = MarkupModule.boundedStroke(stroke, frame)
        assertEquals(MarkupModule.MAX_STROKE_POINTS, bounded.size)
        assertEquals(listOf(stroke.first(), stroke.last()), listOf(bounded.first(), bounded.last()))
        assertEquals(bounded, MarkupModule.boundedStroke(stroke, frame))
        val collinear = (0..200).map { MarkupPoint(it * 50, it * 25) }
        assertEquals(listOf(collinear.first(), collinear.last()), MarkupModule.boundedStroke(collinear, frame))
    }

    private fun VideoDocument.added(scope: EditScope, drawing: MarkupDrawing) =
        (MarkupModule.add(this, scope, drawing) as MarkupAddition.Added).document

    private fun VideoDocument.nextAddedId() =
        (MarkupModule.add(this, EditScope.Whole, annotation()) as MarkupAddition.Added).id
}
