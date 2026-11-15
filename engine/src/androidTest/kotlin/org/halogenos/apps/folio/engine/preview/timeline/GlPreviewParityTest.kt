// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import android.app.ActivityManager
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.GraphSegment
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.render.resamplePasses
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.FramePrecision
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.gl.ReadbackTarget
import org.halogenos.apps.folio.gpu.gl.ShaderSource
import org.halogenos.apps.folio.gpu.gl.withGlThread
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.gpu.yuvEncoding
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class GlPreviewParityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val source = PixelSize(640, 360)
    private val output = PixelSize(1280, 720)
    private val fitted = PixelSize(640, 360)
    private val kept = KeptFrames(
        FrameIndex.of(longArrayOf(0)),
        ResultTimeline.of(CutPlan(listOf(SourceInterval(SourceTime.START, SourceTime(FRAME_US))))),
    )

    @Test
    fun fullSizePreviewDrawsTheExportedPixelsForEveryUpscaleFilter() = UpscaleFilter.entries.forEach { filter ->
        val export = resamplePasses(source, output, filter)
        val preview = preview(export)
        val (exported, shown) = rendered(output, export, preview.passesInto(output))
        assertArrayEquals("$filter", exported, shown)
    }

    @Test
    fun fittedPreviewDrawsTheExportedPixelsFittedToTheView() = UpscaleFilter.entries.forEach { filter ->
        val export = resamplePasses(source, output, filter)
        val preview = preview(export)
        val fitting = resamplePasses(output, fitted, UpscaleFilter.STANDARD)
        val (exported, shown) = rendered(fitted, export + fitting, preview.passesInto(fitted))
        assertArrayEquals("$filter", exported, shown)
    }

    private fun preview(export: List<PixelPass>): PreviewPlan<SourceTime> {
        val graph = VideoGraphSpec(
            listOf(GraphSegment(kept.timeline.whole, export)),
            OutputGeometry(output, Rotation.DEGREES_0),
        )
        val plan = RenderPlan(kept.timeline, graph, audio = null, PlanTarget.Preview)
        return PreviewPlan.of(PlanPositions.Source(kept), plan, editPassRenderings)
    }

    private fun PreviewPlan<SourceTime>.passesInto(size: PixelSize) =
        graphPasses(source, size, SourceTime.START, ResultTime.START)

    private fun rendered(
        size: PixelSize,
        expected: List<PixelPass>,
        shown: List<GraphPass>,
    ): Pair<ByteArray, ByteArray> {
        val budget = deviceBudget()
        val frames = onGl(budget) {
            val encoding = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
                .yuvEncoding(source.height)
            PlaneInput(this, source, encoding).use { input ->
                input.upload(zonePlate(source))
                val deep = FramePrecision.ABOVE_EIGHT_BIT
                val format = WorkingFormat.chooseForFrames(source, output, budget, capabilities, deep)
                val exported = readBack(input, size, editPassRenderings.passesFor(expected, source), format)
                exported to readBack(input, size, shown, format)
            }
        }
        assertEquals(ByteSize.ZERO, budget.charged)
        return frames
    }

    private fun GlResources.readBack(
        input: PlaneInput,
        size: PixelSize,
        passes: List<GraphPass>,
        format: WorkingFormat,
    ): ByteArray = ReadbackTarget(this, size).use { target ->
        FrameGraph(this, source, passes, format).use { it.render(input, target, ResultTime.START, FrameTime.Source) }
        ByteArray(target.pixels.capacity()).also { target.pixels.duplicate().apply { rewind() }.get(it) }
    }

    private fun zonePlate(size: PixelSize) = YuvPlanes(size).apply {
        repeat(Math.toIntExact(size.pixels)) { index ->
            val column = index % size.width - size.width / 2.0
            val row = index / size.width - size.height / 2.0
            val value = LIMITED_BLACK + (0.5 + 0.45 * sin((column * column + row * row) * RING_SPACING)) * LIMITED_SPAN
            y.samples.put(value.toInt().toByte())
        }
        repeat(Math.toIntExact(chroma.pixels)) {
            u.samples.put(NEUTRAL_CHROMA.toByte())
            v.samples.put(NEUTRAL_CHROMA.toByte())
        }
        planes.forEach { it.samples.rewind() }
    }

    private fun deviceBudget(): GlBudget {
        val heapClass = checkNotNull(context.getSystemService(ActivityManager::class.java)).memoryClass
        return GlBudget(GlBudget.limitForHeapClass(heapClass.mebibytes))
    }

    private fun <T> onGl(budget: GlBudget, block: suspend GlResources.() -> T): T = runBlocking {
        val shaders = ShaderSource.of(context.assets)
        withGlThread("preview-parity") { withGl { GlResources(this, shaders, budget).use { it.block() } } }
    }

    private companion object {
        const val FRAME_US = 33_333L
        const val LIMITED_BLACK = 16
        const val LIMITED_SPAN = 219
        const val NEUTRAL_CHROMA = 128
        const val RING_SPACING = 0.015
    }
}
