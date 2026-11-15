// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import kotlin.reflect.KClass
import kotlin.reflect.cast
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.gpu.program.ParameterValues
import org.halogenos.apps.folio.gpu.program.ProgramSpec
import org.halogenos.apps.folio.gpu.program.SampledTexture

class DrawnFrame internal constructor(internal val position: Int)

@DslMarker
annotation class PassListDsl

@PassListDsl
class PassListBuilder internal constructor(val entering: PixelSize) {
    private val passes = mutableListOf<GraphPass>()

    val enteringFrame = DrawnFrame(ENTERING_POSITION)

    val latest: DrawnFrame get() = DrawnFrame(passes.lastIndex)

    val latestSize: PixelSize get() = passes.lastOrNull()?.size ?: entering

    fun draw(
        program: ProgramSpec,
        size: PixelSize = latestSize,
        reads: List<DrawnFrame> = listOf(latest),
        generated: Map<SampledTexture, TextureContent> = emptyMap(),
        values: (FrameTime) -> ParameterValues = { program.values() },
    ): DrawnFrame {
        val position = passes.size
        passes += GraphPass(program, size, reads.map { PassInput(position - it.position) }, generated, values)
        return DrawnFrame(position)
    }

    internal fun build(): List<GraphPass> = passes.toList()

    private companion object {
        const val ENTERING_POSITION = -1
    }
}

fun graphPasses(entering: PixelSize, block: PassListBuilder.() -> Unit): List<GraphPass> =
    PassListBuilder(entering).apply(block).build()

class PassRendering<P : PixelPass>(
    val pass: KClass<P>,
    private val draws: PassListBuilder.(P) -> Unit,
) {
    internal fun render(planned: PixelPass, entering: PixelSize): List<GraphPass> =
        graphPasses(entering) { draws(pass.cast(planned)) }
}

inline fun <reified P : PixelPass> rendering(noinline draws: PassListBuilder.(P) -> Unit): PassRendering<P> =
    PassRendering(P::class, draws)

class PassRenderings private constructor(private val byPass: Map<KClass<out PixelPass>, PassRendering<*>>) {
    operator fun plus(rendering: PassRendering<*>): PassRenderings {
        require(rendering.pass !in byPass) { "${rendering.pass.simpleName} has a rendering already" }
        return PassRenderings(byPass + (rendering.pass to rendering))
    }

    operator fun contains(pass: PixelPass): Boolean = pass::class in byPass

    fun passesFor(passes: List<PixelPass>, input: PixelSize): List<GraphPass> = buildList {
        for (pass in passes) {
            val rendering = requireNotNull(byPass[pass::class]) { "No rendering draws ${pass::class.simpleName}" }
            addAll(rendering.render(pass, lastOrNull()?.size ?: input))
        }
    }

    companion object {
        fun of(vararg renderings: PassRendering<*>): PassRenderings =
            renderings.fold(PassRenderings(emptyMap())) { registry, rendering -> registry + rendering }
    }
}
