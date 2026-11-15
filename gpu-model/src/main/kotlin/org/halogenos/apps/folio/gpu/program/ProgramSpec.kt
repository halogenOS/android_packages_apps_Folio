// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

abstract class ProgramSpec(
    val name: String,
    val vertexShader: VertexShader,
    val includes: List<ShaderInclude> = emptyList(),
) {
    private val declarations = mutableListOf<Uniform>()

    val uniforms: List<Uniform> = declarations

    val fragmentFile: String get() = "$name.frag"

    val textures: List<TextureUniform> get() = uniforms.filterIsInstance<TextureUniform>()

    val parameters: List<Parameter<*>> get() = uniforms.filterIsInstance<Parameter<*>>()

    protected fun sampledTexture(name: String) = SampledTexture(name).declared()

    protected fun externalTexture(name: String) = ExternalTexture(name).declared()

    protected fun textureTransform(name: String) = TextureTransform(name).declared()

    protected fun targetSize(name: String) = TargetSize(name).declared()

    protected fun <V : Any> parameter(name: String, kind: ParameterKind<V>) = Parameter(name, kind).declared()

    fun values(block: ParameterValues.Builder.() -> Unit = {}): ParameterValues =
        ParameterValues.Builder(this).apply(block).build()

    override fun toString(): String = name

    private fun <U : Uniform> U.declared(): U {
        require(declarations.none { it.name == name }) { "${this@ProgramSpec.name} declares the uniform $name twice" }
        declarations += this
        return this
    }
}

class BoundValue<V : Any> internal constructor(val parameter: Parameter<V>, val value: V) {
    fun write(writer: UniformWriter) = parameter.kind.write(value, writer)
}

class ParameterValues private constructor(val program: ProgramSpec, val bound: List<BoundValue<*>>) {
    class Builder internal constructor(private val program: ProgramSpec) {
        private val bound = linkedMapOf<Parameter<*>, BoundValue<*>>()

        fun <V : Any> set(parameter: Parameter<V>, value: V) {
            require(parameter in program.parameters) { "$program declares no parameter ${parameter.name}" }
            require(bound.put(parameter, BoundValue(parameter, value)) == null) { "${parameter.name} is set twice" }
        }

        internal fun build(): ParameterValues {
            val missing = program.parameters.filterNot(bound::containsKey).map(Parameter<*>::name)
            require(missing.isEmpty()) { "$program needs values for $missing" }
            return ParameterValues(program, bound.values.toList())
        }
    }
}
