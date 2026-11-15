// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import android.graphics.Bitmap
import android.view.Surface
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.gpu.FramePrecision
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.gl.BoundProgram
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.FrameInput
import org.halogenos.apps.folio.gpu.gl.FrameTarget
import org.halogenos.apps.folio.gpu.gl.Framebuffer
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.OesInput
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.gl.PresentationTimestamp
import org.halogenos.apps.folio.gpu.gl.ReadbackTarget
import org.halogenos.apps.folio.gpu.gl.WindowTarget
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.program.CopyProgram

internal typealias PreviewPasses = (input: PixelSize, output: PixelSize) -> List<GraphPass>

internal class ShownFrame(val time: ResultTime, val frameTime: FrameTime)

internal class LaneGl private constructor(
    private val resources: GlResources,
    private val upright: PixelSize,
    frameSize: PixelSize,
    var inputChoice: PreviewInputChoice,
    private var precision: FramePrecision,
) : AutoCloseable {
    private class DrawnGraph(val passes: List<GraphPass>, val graph: FrameGraph)

    private val copy = resources.programs.bind(CopyProgram.copy(flipped = false))
    private var window: WindowTarget? = null
    private var windowSurface: Surface? = null
    private var windowOutput: PixelSize? = null
    private var forced: WorkingFormat? = null
    private var format = chosenFormat()
    private var drawn: DrawnGraph? = null

    var frameSize: PixelSize = frameSize
        private set

    val ring = FrameRing<Framebuffer>(resources.framebuffers::recycle)

    val capacity: Int
        get() {
            val graph = format.workingSet(windowOutput ?: frameSize)
            return FrameRing.capacity(resources.budget.remainingBeside(graph), format.bytes(frameSize))
        }

    fun input(): LaneInput = when (val choice = inputChoice) {
        PreviewInputChoice.External -> LaneInput.External(OesInput(resources, upright))
        is PreviewInputChoice.Planes ->
            LaneInput.Planes(PlaneInput(resources, choice.coded, choice.encoding, choice.turn))
    }

    fun openWindow(surface: Surface, output: PixelSize) {
        destroyWindow()
        windowOutput = output
        chooseFormat()
        window = WindowTarget(resources, surface)
        windowSurface = surface
    }

    fun convertInto(size: PixelSize) {
        if (size == frameSize) return
        ring.clear()
        frameSize = size
    }

    fun closeWindow(surface: Surface) {
        if (surface === windowSurface) destroyWindow()
    }

    suspend fun take(input: OesInput, expected: PresentationTimestamp): Framebuffer {
        input.latch(expected)
        return take(input)
    }

    fun take(input: PlaneInput, planes: YuvPlanes): Framebuffer {
        input.upload(planes)
        return take(input)
    }

    fun trim() {
        ring.clear()
        closeGraph()
        resources.framebuffers.trimIdle()
    }

    fun usePrecision(needed: FramePrecision) {
        precision = needed
        chooseFormat()
    }

    fun useRgba8(): Boolean {
        if (format == WorkingFormat.RGBA8) return false
        trim()
        forced = WorkingFormat.RGBA8
        chooseFormat()
        return true
    }

    fun discard(frame: Framebuffer) = resources.framebuffers.recycle(frame)

    fun present(frame: Framebuffer, shown: ShownFrame, marker: MonotonicTime, passes: PreviewPasses): Boolean {
        val target = window ?: return false
        val stamped = target.stamped(PresentationTimestamp(marker.nanos))
        render(frame, stamped, shown, passes(frame.size, target.size))
        return true
    }

    fun read(frame: Framebuffer, size: PixelSize, shown: ShownFrame, passes: PreviewPasses): Bitmap =
        ReadbackTarget(resources, size).use { target ->
            render(frame, target, shown, passes(frame.size, size))
            Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).apply {
                copyPixelsFromBuffer(target.pixels.rewind())
            }
        }

    override fun close() {
        ring.clear()
        closeGraph()
        destroyWindow()
        resources.close()
    }

    private fun take(input: FrameInput): Framebuffer {
        val frame = resources.framebuffers.lease(frameSize, format)
        try {
            input.draw(frame)
        } catch (failure: Throwable) {
            resources.framebuffers.recycle(frame)
            throw failure
        }
        return frame
    }

    private fun render(frame: Framebuffer, target: FrameTarget, shown: ShownFrame, passes: List<GraphPass>) =
        graphFor(passes, frame.size).render(StoredFrame(copy, frame), target, shown.time, shown.frameTime)

    private fun graphFor(passes: List<GraphPass>, input: PixelSize): FrameGraph {
        drawn?.takeIf { it.passes === passes && it.graph.input == input && it.graph.format == format }
            ?.let { return it.graph }
        closeGraph()
        return FrameGraph(resources, input, passes, format).also { drawn = DrawnGraph(passes, it) }
    }

    private fun closeGraph() {
        drawn?.graph?.close()
        drawn = null
    }

    private fun chosenFormat(): WorkingFormat = WorkingFormat.chooseForFrames(
        upright,
        windowOutput ?: upright,
        resources.budget,
        resources.capabilities,
        precision,
        forced,
    )

    private fun chooseFormat() {
        val next = chosenFormat()
        if (next != format) ring.clear()
        format = next
    }

    private fun destroyWindow() {
        window?.close()
        window = null
        windowSurface = null
    }

    private class StoredFrame(private val copy: BoundProgram, private val stored: Framebuffer) : FrameInput {
        override val size: PixelSize get() = stored.size

        override fun draw(frame: Framebuffer) = copy.draw(frame.target, listOf(stored.texture))
    }

    companion object {
        fun create(
            resources: GlResources,
            upright: PixelSize,
            frameSize: PixelSize,
            input: PreviewInputChoice,
            precision: FramePrecision,
        ): LaneGl {
            try {
                resources.budget.admit(upright, resources.capabilities)
                return LaneGl(resources, upright, frameSize, input, precision)
            } catch (failure: Throwable) {
                resources.close()
                throw failure
            }
        }
    }
}
