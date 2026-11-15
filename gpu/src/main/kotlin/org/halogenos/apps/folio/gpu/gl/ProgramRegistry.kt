// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES30
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.program.ParameterValues
import org.halogenos.apps.folio.gpu.program.ProgramSpec
import org.halogenos.apps.folio.gpu.program.ShaderStage
import org.halogenos.apps.folio.gpu.program.Uniform
import org.halogenos.apps.folio.gpu.program.VertexShader

class ProgramRegistry internal constructor(private val context: GlContext, private val shaders: ShaderSource) :
    AutoCloseable {
    private data class VertexStage(val shader: VertexShader, val uniforms: List<Uniform>)

    init {
        context.checkThread()
    }

    private val corners = createdName("glGenBuffers", IntArray(1).also { GLES30.glGenBuffers(1, it, 0) }[0])
    private val vertexArray =
        createdName("glGenVertexArrays", IntArray(1).also { GLES30.glGenVertexArrays(1, it, 0) }[0])
    private val vertexShaders = mutableMapOf<VertexStage, Int>()
    private val programs = mutableMapOf<ProgramSpec, GlProgram>()

    init {
        val strip = ByteBuffer.allocateDirect(STRIP.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        strip.asFloatBuffer().put(STRIP)
        GLES30.glBindVertexArray(vertexArray)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, corners)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, strip.capacity(), strip, GLES30.GL_STATIC_DRAW)
        GLES30.glVertexAttribPointer(CORNER_ATTRIBUTE, CORNER_COMPONENTS, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(CORNER_ATTRIBUTE)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        checkGl("Creating the corner buffer")
    }

    operator fun get(spec: ProgramSpec): GlProgram {
        context.checkThread()
        return programs.getOrPut(spec) { link(spec) }
    }

    fun bind(values: ParameterValues): BoundProgram = BoundProgram(get(values.program), values)

    override fun close() {
        context.checkThread()
        programs.values.forEach { GLES30.glDeleteProgram(it.id) }
        programs.clear()
        vertexShaders.values.forEach(GLES30::glDeleteShader)
        vertexShaders.clear()
        GLES30.glDeleteVertexArrays(1, intArrayOf(vertexArray), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(corners), 0)
    }

    private fun link(spec: ProgramSpec): GlProgram {
        val stage = VertexStage(spec.vertexShader, spec.uniformsOf(ShaderStage.VERTEX))
        val vertex = vertexShaders.getOrPut(stage) {
            compile(spec, GLES30.GL_VERTEX_SHADER, stage.shader.file, stage.uniforms, includes = emptyList())
        }
        val fragment = compile(
            spec,
            GLES30.GL_FRAGMENT_SHADER,
            spec.fragmentFile,
            spec.uniformsOf(ShaderStage.FRAGMENT),
            spec.includes.map { it.file },
        )
        val id = createdName("glCreateProgram for $spec", GLES30.glCreateProgram())
        try {
            GLES30.glAttachShader(id, vertex)
            GLES30.glAttachShader(id, fragment)
            GLES30.glBindAttribLocation(id, CORNER_ATTRIBUTE, CORNER_NAME)
            GLES30.glLinkProgram(id)
            if (programInteger(id, GLES30.GL_LINK_STATUS) != GLES30.GL_TRUE) {
                throw GlFailure.Link(spec.name, GLES30.glGetProgramInfoLog(id))
            }
            val locations = spec.uniforms.associateWith { GLES30.glGetUniformLocation(id, it.name) }
            GLES30.glUseProgram(id)
            spec.textures.forEachIndexed { unit, texture -> GLES30.glUniform1i(locations.getValue(texture), unit) }
            GLES30.glUseProgram(0)
            checkGl("Linking $spec")
            return GlProgram(spec, id, locations, vertexArray)
        } catch (failure: Throwable) {
            GLES30.glDeleteProgram(id)
            throw failure
        } finally {
            GLES30.glDeleteShader(fragment)
        }
    }

    private fun compile(
        spec: ProgramSpec,
        type: Int,
        file: String,
        uniforms: List<Uniform>,
        includes: List<String>,
    ): Int {
        val text = ShaderText(spec.vertexShader.language, uniforms)
        val source = try {
            text.compose((includes + file).map(shaders::read))
        } catch (failure: IOException) {
            throw GlFailure.ShaderUnreadable(spec.name, file, failure)
        }
        val shader = createdName("glCreateShader for $file", GLES30.glCreateShader(type))
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1).also { GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, it, 0) }[0]
        if (status != GLES30.GL_TRUE) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw GlFailure.Compile(spec.name, file, log)
        }
        return shader
    }

    private fun ProgramSpec.uniformsOf(stage: ShaderStage): List<Uniform> = uniforms.filter { it.stage == stage }

    private fun programInteger(id: Int, name: Int): Int =
        IntArray(1).also { GLES30.glGetProgramiv(id, name, it, 0) }[0]

    private companion object {
        const val CORNER_ATTRIBUTE = 0
        const val CORNER_COMPONENTS = 2
        const val CORNER_NAME = "corner"
        val STRIP = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    }
}
