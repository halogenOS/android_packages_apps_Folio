// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.program.SampledTexture

interface FrameInput {
    val size: PixelSize

    fun draw(frame: Framebuffer)
}

interface FrameTarget {
    val size: PixelSize

    fun finish(frame: Framebuffer, time: ResultTime)
}

class FrameGraph(
    private val resources: GlResources,
    val input: PixelSize,
    private val passes: List<GraphPass>,
    val format: WorkingFormat,
) : AutoCloseable {
    val output: PixelSize = passes.lastOrNull()?.size ?: input

    private val reads: List<List<Int>> = passes.mapIndexed { step, pass ->
        pass.inputs.map { passInput ->
            (step - passInput.passesBack).also { read ->
                require(read >= INPUT) { "${pass.program} reads a frame before the graph input" }
            }
        }
    }

    private val lastReader = IntArray(passes.size + 1) { slot -> slot + INPUT }.also { last ->
        reads.forEachIndexed { step, frames -> frames.forEach { last[it - INPUT] = maxOf(last[it - INPUT], step) } }
        last[passes.size] = passes.size
    }

    private val generated: List<List<GeneratedTexture?>>

    init {
        resources.context.checkThread()
        val maxSide = resources.capabilities.maxSide
        (listOf(input) + passes.map(GraphPass::size)).firstOrNull { it.longSide > maxSide }?.let {
            throw GlFailure.TooLarge(it, maxSide)
        }
        val created = mutableListOf<GeneratedTexture>()
        generated = try {
            passes.map { pass ->
                pass.program.textures.map { uniform ->
                    (uniform as? SampledTexture)?.let(pass.generated::get)?.let { content ->
                        resources.generated.create(content, pass.size, resources.budget).also(created::add)
                    }
                }
            }
        } catch (failure: Throwable) {
            created.forEach(GeneratedTexture::close)
            throw failure
        }
    }

    fun render(source: FrameInput, target: FrameTarget, time: ResultTime, frame: FrameTime) {
        resources.context.checkThread()
        require(source.size == input) { "The source is ${source.size}, and the graph reads $input" }
        require(target.size == output) { "The target is ${target.size}, and the graph draws $output" }
        val pool = resources.framebuffers
        val frames = mutableMapOf(INPUT to pool.lease(input, format))
        try {
            source.draw(frames.getValue(INPUT))
            passes.forEachIndexed { step, pass ->
                val drawn = pool.lease(pass.size, format)
                frames[step] = drawn
                val read = reads[step].map { frames.getValue(it).texture }.iterator()
                val textures = generated[step].map { it?.texture ?: read.next() }
                resources.programs[pass.program].draw(drawn.target, pass.values(frame), textures)
                for (released in frames.keys.filter { lastReader[it - INPUT] == step }) {
                    pool.recycle(checkNotNull(frames.remove(released)))
                }
            }
            target.finish(frames.getValue(passes.lastIndex), time)
        } finally {
            frames.values.forEach(pool::recycle)
        }
        checkGl("Rendering the frame for ${time.us} us")
    }

    override fun close() {
        resources.context.checkThread()
        generated.flatten().forEach { it?.close() }
    }

    private companion object {
        const val INPUT = -1
    }
}
