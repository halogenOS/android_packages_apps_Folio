// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES30
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.FramebufferLeases
import org.halogenos.apps.folio.gpu.FramebufferStorage
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.PooledFramebuffer
import org.halogenos.apps.folio.gpu.WorkingFormat

class Framebuffer private constructor(
    override val size: PixelSize,
    override val format: WorkingFormat,
    val texture: GlTexture,
    private val id: Int,
    private val charge: GlBudget.Charge,
) : PooledFramebuffer {
    val target = DrawTarget(id, size)

    internal fun delete() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(id), 0)
        texture.close()
        charge.close()
    }

    internal companion object {
        fun allocate(size: PixelSize, format: WorkingFormat, charge: GlBudget.Charge): Framebuffer {
            val created = mutableListOf<() -> Unit>(charge::close)
            try {
                val texture = GlTexture.allocate(size, format.storage, TextureFilter.LINEAR)
                created += texture::close
                checkGl("Allocating a $format framebuffer of ${size.width} x ${size.height}")
                val id = createdName("glGenFramebuffers", IntArray(1).also { GLES30.glGenFramebuffers(1, it, 0) }[0])
                created += { GLES30.glDeleteFramebuffers(1, intArrayOf(id), 0) }
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id)
                GLES30.glFramebufferTexture2D(
                    GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_TEXTURE_2D,
                    texture.id,
                    0,
                )
                val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
                if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) throw GlFailure.IncompleteFramebuffer(status)
                checkGl("Attaching a framebuffer")
                return Framebuffer(size, format, texture, id, charge)
            } catch (failure: Throwable) {
                created.asReversed().forEach { it() }
                throw failure
            }
        }
    }
}

class FramebufferPool internal constructor(private val context: GlContext, budget: GlBudget) : AutoCloseable {
    private val leases = FramebufferLeases(budget, GlFramebufferStorage)

    fun lease(size: PixelSize, format: WorkingFormat): Framebuffer {
        context.checkThread()
        val maxSide = context.capabilities.maxSide
        if (size.longSide > maxSide) throw GlFailure.TooLarge(size, maxSide)
        return leases.lease(size, format)
    }

    fun recycle(framebuffer: Framebuffer) {
        context.checkThread()
        leases.recycle(framebuffer)
    }

    fun trimIdle() {
        context.checkThread()
        leases.trimIdle()
    }

    override fun close() {
        context.checkThread()
        leases.close()
    }
}

private object GlFramebufferStorage : FramebufferStorage<Framebuffer> {
    override fun allocate(size: PixelSize, format: WorkingFormat, charge: GlBudget.Charge): Framebuffer =
        Framebuffer.allocate(size, format, charge)

    override fun delete(framebuffer: Framebuffer) = framebuffer.delete()
}

private val WorkingFormat.storage: TextureStorage
    get() = when (this) {
        WorkingFormat.RGBA16F -> TextureStorage.RGBA16F
        WorkingFormat.RGBA8 -> TextureStorage.RGBA8
    }
