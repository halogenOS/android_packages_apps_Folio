// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.testing.LayerModule
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.testing.LevelPass
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.exportTo
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.resolvedSettings
import org.halogenos.apps.folio.edit.testing.resultSpan
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.testModules
import org.halogenos.apps.folio.edit.testing.trimmed
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.testing.withVideo
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderPlannerTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val video = VideoDocument(cutsOf(seconds(10)))
    private val hdr = facts.tenBit(ColorStandard.BT2020, ColorTransfer.HLG)
    private val noModules = ModuleRegistry(emptyList())

    private fun level(value: Int) = LevelPass(LevelModule.id, Level(value), PixelStage.COLOR)

    private fun layer(value: Int) = LevelPass(LayerModule.id, Level(value), PixelStage.OVERLAY)

    private fun segment(startSeconds: Long, endSeconds: Long, vararg passes: PixelPass) =
        GraphSegment(resultSpan(seconds(startSeconds), seconds(endSeconds)), passes.toList())

    private fun part(startSeconds: Long, endSeconds: Long) =
        EditScope.Part(sourceSpan(seconds(startSeconds), seconds(endSeconds)))

    private fun VideoDocument.split(atSeconds: Long) =
        split(cuts.splitAt(facts.frames, source(seconds(atSeconds))) as SplitResult.Splits)

    private fun VideoDocument.leveled(scope: EditScope, value: Int) = with(LevelModule, scope, Level(value))

    private fun VideoDocument.layered(scope: EditScope, value: Int) = with(LayerModule, scope, Level(value))

    private fun SourceFacts.tenBit(standard: ColorStandard, transfer: ColorTransfer) =
        withVideo {
            copy(layout = DecodedLayout.TEN_BIT_420, color = ColorDescription(standard = standard, transfer = transfer))
        }

    private fun RenderPlan<*>.passes(): List<PixelPass> = video.segments.flatMap(GraphSegment<*>::passes)

    @Test
    fun `a cut only document plans the source unchanged over its result`() {
        val trimmed = VideoDocument(video.cuts.trimmed(seconds(2), seconds(8)))
        val plan = facts.plan(trimmed, noModules)
        assertEquals(ResultTimeline.of(trimmed.cuts), plan.timeline)
        assertEquals(listOf(segment(0, 6)), plan.video.segments)
        assertTrue(plan.video.pixelIdentity)
        assertEquals(OutputGeometry(PixelSize(640, 360), Rotation.DEGREES_0), plan.video.geometry)
        assertEquals(PlanTarget.Preview, plan.target)
        assertEquals(plan, facts.plan(trimmed, noModules))
    }

    @Test
    fun `a frame rate cap above the source rate keeps every frame`() {
        assertEquals(10, facts.plan(video, noModules).timeline.expectedFrames(facts.frames, FrameRate(30)).size)
    }

    @Test
    fun `a sharper upscale renders through the sharper pass`() {
        val sharper = exportTo(resolvedSettings(ShortSide(720), UpscaleFilter.SHARPER))
        assertEquals(listOf(SharperUpscale(PixelSize(1280, 720))), facts.plan(video, noModules, sharper).passes())
    }

    @Test
    fun `a rotated source without pixel edits keeps its rotation hint`() {
        val rotated = facts.withVideo { copy(rotation = Rotation.DEGREES_90) }
        val plan = rotated.plan(video, noModules)
        assertEquals(OutputGeometry.of(rotated.video), plan.video.geometry)
        assertTrue(plan.video.pixelIdentity)
    }

    @Test
    fun `a quarter turn alone keeps hdr pixels and turns the rotation hint`() {
        val source = hdr.withVideo { copy(rotation = Rotation.DEGREES_90) }
        val turned = video.with(FrameModule, EditScope.Whole, GeometryState(rotation = Rotation.DEGREES_90))
        val planner = RenderPlanner(turned, source, ModuleRegistry(listOf(FrameModule)))
        val plan = planner.plan(PlanTarget.Preview, LoudnessLookup.PENDING)
        assertEquals(Rotation.DEGREES_180, plan.video.geometry.rotationHint)
        assertEquals(source.video.size, plan.video.geometry.frame)
        assertTrue(plan.video.pixelIdentity)
        assertEquals(SdrConversion.NONE, plan.video.sdrConversion)
        assertFalse(planner.framed(shortSide = null, FrameAlignment.EVEN).rendersPixels)
    }

    @Test
    fun `an unrotated anamorphic source without edits keeps its coded pixels`() {
        val anamorphic = facts.withVideo { copy(pixelAspect = PixelAspect(4, 3)) }
        val plan = anamorphic.plan(video, noModules)
        assertEquals(OutputGeometry.of(anamorphic.video), plan.video.geometry)
        assertTrue(plan.video.pixelIdentity)
    }

    @Test
    fun `a source without audio plans no audio`() {
        assertNull(facts.plan(video, noModules).audio)
    }

    @Test
    fun `a default that renders applies without a stored state`() {
        val plan = facts.plan(video, testModules)
        assertEquals(listOf(segment(0, 10, level(2_500))), plan.video.segments)
        assertFalse(plan.video.pixelIdentity)
    }

    @Test
    fun `part states replace or add to the whole state and passes run in stage order`() {
        val edited = video.split(4).leveled(EditScope.Whole, 1_000).leveled(part(4, 10), 3_000).layered(part(0, 4), 500)
        assertEquals(
            listOf(segment(0, 4, level(1_000), layer(500)), segment(4, 10, level(3_000))),
            facts.plan(edited, ModuleRegistry(listOf(LayerModule, LevelModule))).video.segments,
        )
    }

    @Test
    fun `parts that render the same share one segment`() {
        val edited = video.split(4).leveled(part(4, 10), 3_000)
        assertEquals(facts.plan(edited, testModules), facts.plan(edited.split(7), testModules))
        val segments = listOf(segment(0, 4, level(2_500)), segment(4, 10, level(3_000)))
        assertEquals(segments, facts.plan(edited, testModules).video.segments)
    }

    @Test
    fun `a part renders only what the result shows of it`() {
        val edited = video.split(4).leveled(part(4, 10), 3_000)
        val removed = edited.copy(cuts = edited.cuts.removing(part(4, 10).source))
        assertEquals(listOf(segment(0, 4, level(2_500))), facts.plan(removed, testModules).video.segments)
        val trimmed = edited.copy(cuts = edited.cuts.trimmed(seconds(1), seconds(6)))
        val trimmedSegments = listOf(segment(0, 3, level(2_500)), segment(3, 5, level(3_000)))
        assertEquals(trimmedSegments, facts.plan(trimmed, testModules).video.segments)
    }

    @Test
    fun `an effect on a removed part keeps the plan from pixel identity`() {
        val edited = video.split(4).layered(part(4, 10), 500)
        val removed = edited.copy(cuts = edited.cuts.removing(part(4, 10).source))
        val rendered = facts.plan(removed, ModuleRegistry(listOf(LayerModule))).video
        assertTrue(rendered.segments.all { it.passes.isEmpty() })
        assertTrue(rendered.sourceSegments.any { it.passes.isNotEmpty() })
        assertFalse(rendered.pixelIdentity)
    }

    @Test
    fun `hdr stays unchanged without pixel work`() {
        val plan = hdr.plan(video, noModules, exportTo())
        assertEquals(SdrConversion.NONE, plan.video.sdrConversion)
        assertTrue(plan.video.pixelIdentity)
    }

    @Test
    fun `hdr pixel work starts every segment with the tone map`() {
        val plan = hdr.plan(video.split(4).leveled(part(4, 10), 3_000), testModules)
        assertEquals(SdrConversion.HDR_TONE_MAP, plan.video.sdrConversion)
        assertEquals(2, plan.video.segments.size)
        for (segment in plan.video.segments + plan.video.sourceSegments) {
            assertEquals(ToneMapPass(ColorTransfer.HLG), segment.passes.first())
        }
    }

    @Test
    fun `a ten bit sdr resize declares sdr without an hdr transfer pass`() {
        val source = facts.tenBit(ColorStandard.BT709, ColorTransfer.SDR_VIDEO)
        val plan = source.plan(video, noModules, exportTo(resolvedSettings(ShortSide(720))))
        assertEquals(SdrConversion.TEN_BIT_SDR, plan.video.sdrConversion)
        assertTrue(plan.passes().none { it is ToneMapPass })
    }

    @Test
    fun `ten bit bt2020 sdr is not relabelled as bt709`() {
        val plan = facts.tenBit(ColorStandard.BT2020, ColorTransfer.SDR_VIDEO).plan(video, testModules)
        assertEquals(SdrConversion.NONE, plan.video.sdrConversion)
    }

    @Test
    fun `pq with bt709 primaries does not use the bt2020 tone map`() {
        val plan = facts.tenBit(ColorStandard.BT709, ColorTransfer.ST2084).plan(video, testModules)
        assertEquals(SdrConversion.NONE, plan.video.sdrConversion)
        assertTrue(plan.passes().none { it is ToneMapPass })
    }

    @Test
    fun `an unknown transfer is no hdr and declares no sdr conversion`() {
        val plan = facts.tenBit(ColorStandard.BT2020, ColorTransfer.UNSPECIFIED).plan(video, testModules)
        assertFalse(facts.tenBit(ColorStandard.BT2020, ColorTransfer.UNSPECIFIED).video.hdr)
        assertEquals(SdrConversion.NONE, plan.video.sdrConversion)
        assertTrue(plan.passes().none { it is ToneMapPass })
    }

    @Test
    fun `plans are equal exactly when they render the same`() {
        val plan = facts.plan(video, testModules)
        assertEquals(plan, facts.plan(VideoDocument(cutsOf(seconds(10))), testModules))
        assertEquals(plan.hashCode(), facts.plan(video, testModules).hashCode())
        assertNotEquals(plan, facts.plan(video.copy(cuts = video.cuts.trimmed(0, seconds(9))), testModules))
        assertNotEquals(plan, facts.plan(video.split(4).leveled(part(0, 4), 0), testModules))
        assertEquals("A cut alone renders the same", plan, facts.plan(video.split(4), testModules))
    }
}
