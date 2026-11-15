// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.program.ParameterValues
import org.halogenos.apps.folio.gpu.program.ProgramSpec
import org.halogenos.apps.folio.gpu.program.SampledTexture

@JvmInline
value class PassInput(val passesBack: Int) {
    init {
        require(passesBack > 0) { "A pass reads a frame drawn before it, not $passesBack passes back" }
    }

    companion object {
        val PREVIOUS = PassInput(1)
    }
}

class GraphPass(
    val program: ProgramSpec,
    val size: PixelSize,
    val inputs: List<PassInput> = listOf(PassInput.PREVIOUS),
    val generated: Map<SampledTexture, TextureContent> = emptyMap(),
    private val valuesAt: (FrameTime) -> ParameterValues,
) {
    constructor(
        program: ProgramSpec,
        size: PixelSize,
        values: ParameterValues = program.values(),
        inputs: List<PassInput> = listOf(PassInput.PREVIOUS),
        generated: Map<SampledTexture, TextureContent> = emptyMap(),
    ) : this(program, size, inputs, generated, { values })

    init {
        val textures = program.textures
        require(textures.all { it is SampledTexture }) { "$program samples a texture that a graph cannot fill" }
        require(generated.keys.all { it in textures }) { "$program does not sample every generated texture" }
        require(inputs.size == textures.size - generated.size) {
            "$program reads ${textures.size - generated.size} frames, not ${inputs.size}"
        }
    }

    fun values(frame: FrameTime): ParameterValues = valuesAt(frame).also { bound ->
        require(bound.program === program) { "Values of ${bound.program} cannot draw $program" }
    }
}
