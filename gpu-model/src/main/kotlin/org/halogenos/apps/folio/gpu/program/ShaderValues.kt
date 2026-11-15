// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

data class Vec2(val x: Float, val y: Float)

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Vec4(val x: Float, val y: Float, val z: Float, val w: Float)

data class Mat3(val columnMajor: List<Float>) {
    init {
        require(columnMajor.size == ENTRIES) { "A 3 x 3 matrix has $ENTRIES entries, not ${columnMajor.size}" }
    }

    companion object {
        private const val ENTRIES = 9
    }
}

interface UniformWriter {
    fun bool(value: Boolean)

    fun int(value: Int)

    fun choice(value: Enum<*>)

    fun float(value: Float)

    fun vec2(value: Vec2)

    fun vec3(value: Vec3)

    fun vec4(value: Vec4)

    fun mat3(value: Mat3)
}

sealed class ParameterKind<V : Any>(val type: UniformType) {
    abstract fun write(value: V, writer: UniformWriter)

    data object BoolKind : ParameterKind<Boolean>(UniformType.BOOL) {
        override fun write(value: Boolean, writer: UniformWriter) = writer.bool(value)
    }

    class ChoiceKind<E : Enum<E>> @PublishedApi internal constructor(
        val choices: List<E>,
        setName: String,
    ) : ParameterKind<E>(UniformType.INT) {
        private val prefix = setName.replace(wordStart, "_").uppercase()

        val constants: Map<String, Int> = choices.associate { "${prefix}_${it.name}" to it.codeInProgram }

        override fun write(value: E, writer: UniformWriter) = writer.choice(value)
    }

    data object IntKind : ParameterKind<Int>(UniformType.INT) {
        override fun write(value: Int, writer: UniformWriter) = writer.int(value)
    }

    data object FloatKind : ParameterKind<Float>(UniformType.FLOAT) {
        override fun write(value: Float, writer: UniformWriter) = writer.float(value)
    }

    data object Vec2Kind : ParameterKind<Vec2>(UniformType.VEC2) {
        override fun write(value: Vec2, writer: UniformWriter) = writer.vec2(value)
    }

    data object Vec3Kind : ParameterKind<Vec3>(UniformType.VEC3) {
        override fun write(value: Vec3, writer: UniformWriter) = writer.vec3(value)
    }

    data object Vec4Kind : ParameterKind<Vec4>(UniformType.VEC4) {
        override fun write(value: Vec4, writer: UniformWriter) = writer.vec4(value)
    }

    data object Mat3Kind : ParameterKind<Mat3>(UniformType.MAT3) {
        override fun write(value: Mat3, writer: UniformWriter) = writer.mat3(value)
    }
}

private val wordStart = Regex("(?<=[a-z0-9])(?=[A-Z])")

internal val Enum<*>.codeInProgram: Int get() = ordinal

inline fun <reified E : Enum<E>> choiceKind(): ParameterKind.ChoiceKind<E> =
    ParameterKind.ChoiceKind(enumValues<E>().toList(), E::class.java.simpleName)

private const val SIDE = 3

internal fun List<Double>.toMat3(): Mat3 = Mat3(map(Double::toFloat))

internal fun List<Double>.toVec3(): Vec3 {
    require(size == SIDE) { "A vector of three has three entries, not $size" }
    return Vec3(this[0].toFloat(), this[1].toFloat(), this[2].toFloat())
}

internal fun rowMajorToMat3(rows: List<Double>): Mat3 =
    Mat3(List(rows.size) { index -> rows[index % SIDE * SIDE + index / SIDE].toFloat() })
