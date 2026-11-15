// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES30
import org.halogenos.apps.folio.gpu.program.ExternalTexture
import org.halogenos.apps.folio.gpu.program.Mat3
import org.halogenos.apps.folio.gpu.program.Parameter
import org.halogenos.apps.folio.gpu.program.ParameterValues
import org.halogenos.apps.folio.gpu.program.ProgramSpec
import org.halogenos.apps.folio.gpu.program.SampledTexture
import org.halogenos.apps.folio.gpu.program.TargetSize
import org.halogenos.apps.folio.gpu.program.TextureTransform
import org.halogenos.apps.folio.gpu.program.TextureUniform
import org.halogenos.apps.folio.gpu.program.Uniform
import org.halogenos.apps.folio.gpu.program.UniformWriter
import org.halogenos.apps.folio.gpu.program.Vec2
import org.halogenos.apps.folio.gpu.program.Vec3
import org.halogenos.apps.folio.gpu.program.Vec4
import org.halogenos.apps.folio.gpu.program.codeInProgram

private const val STRIP_CORNERS = 4

class GlProgram internal constructor(
    val spec: ProgramSpec,
    internal val id: Int,
    private val locations: Map<Uniform, Int>,
    private val vertexArray: Int,
) {
    fun draw(target: DrawTarget, values: ParameterValues, textures: List<GlTexture>, transform: FloatArray? = null) {
        require(values.program === spec) { "Values of ${values.program} cannot draw $spec" }
        require(textures.map(GlTexture::target) == spec.textures.map { it.textureTarget }) {
            "$spec samples ${spec.textures.size} textures of other kinds"
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebuffer)
        GLES30.glViewport(0, 0, target.size.width, target.size.height)
        GLES30.glUseProgram(id)
        for (uniform in spec.uniforms) {
            val location = locations.getValue(uniform)
            when (uniform) {
                is Parameter<*>, is TextureUniform -> Unit
                is TextureTransform -> GLES30.glUniformMatrix4fv(location, 1, false, requireNotNull(transform), 0)
                is TargetSize -> GLES30.glUniform2f(location, target.size.width.toFloat(), target.size.height.toFloat())
            }
        }
        values.bound.forEach { it.write(LocationWriter(locations.getValue(it.parameter))) }
        textures.forEachIndexed { unit, texture ->
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(texture.target.gl, texture.id)
        }
        GLES30.glBindVertexArray(vertexArray)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, STRIP_CORNERS)
        GLES30.glBindVertexArray(0)
    }
}

class BoundProgram internal constructor(private val program: GlProgram, private val values: ParameterValues) {
    fun draw(target: DrawTarget, textures: List<GlTexture>, transform: FloatArray? = null) =
        program.draw(target, values, textures, transform)
}

private val TextureUniform.textureTarget: TextureTarget
    get() = when (this) {
        is SampledTexture -> TextureTarget.TEXTURE_2D
        is ExternalTexture -> TextureTarget.EXTERNAL
    }

private class LocationWriter(private val location: Int) : UniformWriter {
    override fun bool(value: Boolean) = GLES30.glUniform1i(location, if (value) 1 else 0)

    override fun int(value: Int) = GLES30.glUniform1i(location, value)

    override fun choice(value: Enum<*>) = GLES30.glUniform1i(location, value.codeInProgram)

    override fun float(value: Float) = GLES30.glUniform1f(location, value)

    override fun vec2(value: Vec2) = GLES30.glUniform2f(location, value.x, value.y)

    override fun vec3(value: Vec3) = GLES30.glUniform3f(location, value.x, value.y, value.z)

    override fun vec4(value: Vec4) = GLES30.glUniform4f(location, value.x, value.y, value.z, value.w)

    override fun mat3(value: Mat3) = GLES30.glUniformMatrix3fv(location, 1, false, value.columnMajor.toFloatArray(), 0)
}
