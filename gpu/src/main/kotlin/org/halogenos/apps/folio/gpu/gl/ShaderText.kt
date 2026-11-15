// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.gpu.program.ExternalTexture
import org.halogenos.apps.folio.gpu.program.Parameter
import org.halogenos.apps.folio.gpu.program.ParameterKind
import org.halogenos.apps.folio.gpu.program.ShadingLanguage
import org.halogenos.apps.folio.gpu.program.Uniform
import org.halogenos.apps.folio.gpu.program.UniformType

private const val EXTERNAL_IMAGES = "#extension GL_OES_EGL_image_external : require"

private val UniformType.glsl: String
    get() = when (this) {
        UniformType.BOOL -> "bool"
        UniformType.INT -> "int"
        UniformType.FLOAT -> "float"
        UniformType.VEC2 -> "vec2"
        UniformType.VEC3 -> "vec3"
        UniformType.VEC4 -> "vec4"
        UniformType.MAT3 -> "mat3"
        UniformType.MAT4 -> "mat4"
        UniformType.SAMPLER_2D -> "highp sampler2D"
        UniformType.SAMPLER_EXTERNAL_OES -> "highp samplerExternalOES"
    }

internal class ShaderText(private val language: ShadingLanguage, private val uniforms: List<Uniform>) {
    private val extensions: List<String>
        get() = listOfNotNull(EXTERNAL_IMAGES.takeIf { uniforms.any { it is ExternalTexture } })

    private val constants: List<String>
        get() = uniforms.mapNotNull { (it as? Parameter<*>)?.kind as? ParameterKind.ChoiceKind<*> }
            .flatMap { kind -> kind.constants.map { (name, code) -> "const int $name = $code;" } }
            .distinct()

    private val declarations: List<String> get() = uniforms.map { "uniform ${it.type.glsl} ${it.name};" }

    fun compose(parts: List<String>): String =
        (listOf(language.version) + extensions + language.precision + declarations + constants + parts)
            .joinToString(LINE_BREAK)

    private companion object {
        const val LINE_BREAK = "\n"
    }
}
