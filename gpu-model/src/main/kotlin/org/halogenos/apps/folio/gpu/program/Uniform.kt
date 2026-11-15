// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

enum class UniformType {
    BOOL,
    INT,
    FLOAT,
    VEC2,
    VEC3,
    VEC4,
    MAT3,
    MAT4,
    SAMPLER_2D,
    SAMPLER_EXTERNAL_OES,
}

enum class ShaderStage {
    VERTEX,
    FRAGMENT,
}

sealed interface Uniform {
    val name: String
    val type: UniformType
    val stage: ShaderStage get() = ShaderStage.FRAGMENT
}

class Parameter<V : Any> internal constructor(override val name: String, val kind: ParameterKind<V>) : Uniform {
    override val type: UniformType get() = kind.type
}

sealed interface TextureUniform : Uniform

class SampledTexture internal constructor(override val name: String) : TextureUniform {
    override val type: UniformType get() = UniformType.SAMPLER_2D
}

class ExternalTexture internal constructor(override val name: String) : TextureUniform {
    override val type: UniformType get() = UniformType.SAMPLER_EXTERNAL_OES
}

class TextureTransform internal constructor(override val name: String) : Uniform {
    override val type: UniformType get() = UniformType.MAT4
    override val stage: ShaderStage get() = ShaderStage.VERTEX
}

class TargetSize internal constructor(override val name: String) : Uniform {
    override val type: UniformType get() = UniformType.VEC2
}
