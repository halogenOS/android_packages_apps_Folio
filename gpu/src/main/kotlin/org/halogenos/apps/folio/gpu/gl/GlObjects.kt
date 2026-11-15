// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES11Ext
import android.opengl.GLES30
import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.microseconds
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.gpu.GlFailure

internal fun glErrors(): Set<Int> = buildSet {
    while (true) {
        val error = GLES30.glGetError()
        if (error == GLES30.GL_NO_ERROR || !add(error)) break
    }
}

internal fun checkGl(call: String) {
    val errors = glErrors()
    if (GLES30.GL_OUT_OF_MEMORY in errors) throw GlFailure.OutOfMemory.Driver(call)
    if (errors.isNotEmpty()) throw GlFailure.Error(call, errors)
}

internal fun failedCall(call: String): GlFailure {
    checkGl(call)
    return GlFailure.Error(call, errors = emptySet())
}

internal fun createdName(call: String, name: Int): Int = if (name != 0) name else throw failedCall(call)

internal fun glInteger(name: Int): Int = IntArray(1).also { GLES30.glGetIntegerv(name, it, 0) }[0]

enum class TextureTarget(internal val gl: Int) {
    TEXTURE_2D(GLES30.GL_TEXTURE_2D),
    EXTERNAL(GLES11Ext.GL_TEXTURE_EXTERNAL_OES),
}

enum class TextureFilter(internal val gl: Int) {
    NEAREST(GLES30.GL_NEAREST),
    LINEAR(GLES30.GL_LINEAR),
}

internal enum class TextureStorage(val internalFormat: Int, val format: Int, val type: Int) {
    RGBA16F(GLES30.GL_RGBA16F, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT),
    RGBA8(GLES30.GL_RGBA8, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE),
    R8(GLES30.GL_R8, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE),
}

class GlTexture private constructor(val id: Int, val target: TextureTarget) : AutoCloseable {
    override fun close() = GLES30.glDeleteTextures(1, intArrayOf(id), 0)

    companion object {
        fun create(target: TextureTarget, filter: TextureFilter): GlTexture {
            val id = createdName("glGenTextures", IntArray(1).also { GLES30.glGenTextures(1, it, 0) }[0])
            GLES30.glBindTexture(target.gl, id)
            GLES30.glTexParameteri(target.gl, GLES30.GL_TEXTURE_MIN_FILTER, filter.gl)
            GLES30.glTexParameteri(target.gl, GLES30.GL_TEXTURE_MAG_FILTER, filter.gl)
            GLES30.glTexParameteri(target.gl, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(target.gl, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            return GlTexture(id, target)
        }

        internal fun allocate(size: PixelSize, storage: TextureStorage, filter: TextureFilter): GlTexture =
            filled(size, storage, filter, pixels = null)

        fun uploadRgba8(pixels: ByteBuffer, size: PixelSize, filter: TextureFilter): GlTexture =
            filled(size, TextureStorage.RGBA8, filter, pixels).also { checkGl("glTexImage2D") }

        private fun filled(size: PixelSize, storage: TextureStorage, filter: TextureFilter, pixels: ByteBuffer?) =
            create(TextureTarget.TEXTURE_2D, filter).also {
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D,
                    0,
                    storage.internalFormat,
                    size.width,
                    size.height,
                    0,
                    storage.format,
                    storage.type,
                    pixels,
                )
            }
    }
}

class DrawTarget internal constructor(internal val framebuffer: Int, val size: PixelSize) {
    companion object {
        private const val WINDOW_FRAMEBUFFER = 0

        internal fun window(size: PixelSize) = DrawTarget(WINDOW_FRAMEBUFFER, size)
    }
}

@JvmInline
value class PresentationTimestamp(val nanos: Long)

val TimePoint<*>.presentationTimestamp: PresentationTimestamp
    get() = PresentationTimestamp(us.microseconds.inWholeNanoseconds)
