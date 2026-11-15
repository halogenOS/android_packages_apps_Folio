// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES30
import android.view.Surface
import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.PackedLayout
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.program.CopyProgram
import org.halogenos.apps.folio.gpu.program.RgbToYuvPackedProgram

private const val RGBA_BYTES = 4

class ReadbackTarget(private val resources: GlResources, override val size: PixelSize) : FrameTarget, AutoCloseable {
    private val copy = resources.programs.bind(CopyProgram.copy(flipped = false))
    private val framebuffer = resources.framebuffers.lease(size, WorkingFormat.RGBA8)

    val pixels: ByteBuffer = ByteBuffer.allocateDirect(Math.toIntExact(size.pixels * RGBA_BYTES))

    var time: ResultTime? = null
        private set

    override fun finish(frame: Framebuffer, time: ResultTime) {
        copy.draw(framebuffer.target, listOf(frame.texture))
        pixels.clear()
        GLES30.glReadPixels(0, 0, size.width, size.height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        this.time = time
    }

    override fun close() = resources.framebuffers.recycle(framebuffer)
}

class WindowTarget(private val resources: GlResources, surface: Surface) : FrameTarget, AutoCloseable {
    private val copy = resources.programs.bind(CopyProgram.copy(flipped = true))
    private val window = resources.context.window(surface)

    override val size: PixelSize get() = window.size

    override fun finish(frame: Framebuffer, time: ResultTime) = present(frame, time.presentationTimestamp)

    fun stamped(timestamp: PresentationTimestamp): FrameTarget = object : FrameTarget {
        override val size: PixelSize get() = this@WindowTarget.size

        override fun finish(frame: Framebuffer, time: ResultTime) = present(frame, timestamp)
    }

    override fun close() = resources.context.destroy(window)

    private fun present(frame: Framebuffer, timestamp: PresentationTimestamp) {
        resources.context.makeCurrent(window)
        copy.draw(DrawTarget.window(size), listOf(frame.texture))
        resources.context.present(window, timestamp)
    }
}

class PlaneOutput(private val resources: GlResources, override val size: PixelSize, encoding: YuvEncoding) :
    FrameTarget, AutoCloseable {
    val layout = PackedLayout(size)
    private val pack = resources.programs.bind(RgbToYuvPackedProgram.encoding(encoding))
    private val packedBytes = Math.toIntExact(layout.packed.pixels * RGBA_BYTES)
    private val target = resources.framebuffers.lease(layout.packed, WorkingFormat.RGBA8)
    private val charges = mutableListOf<GlBudget.Charge>()
    private val buffers = IntArray(PACK_BUFFERS)
    private val pending = ArrayDeque<Pending>()

    init {
        try {
            GLES30.glGenBuffers(PACK_BUFFERS, buffers, 0)
            for (buffer in buffers) {
                charges += resources.budget.charge(ByteSize(packedBytes.toLong()))
                createdName("glGenBuffers", buffer)
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
                GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, packedBytes, null, GLES30.GL_STREAM_READ)
                checkGl("Allocating a pixel-pack buffer of $packedBytes bytes")
            }
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    val waiting: Int get() = pending.size

    val accepts: Boolean get() = pending.size < PACK_BUFFERS

    override fun finish(frame: Framebuffer, time: ResultTime) {
        check(accepts) { "Take the oldest frame before finishing another" }
        pack.draw(target.target, listOf(frame.texture))
        val buffer = buffers.first { free -> pending.none { it.buffer == free } }
        val packed = layout.packed
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        GLES30.glReadPixels(0, 0, packed.width, packed.height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, 0)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        pending.addLast(Pending(buffer, time))
    }

    fun <T> takeOldest(read: (PackedFrame) -> T): T {
        resources.context.checkThread()
        val oldest = pending.removeFirst()
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, oldest.buffer)
        try {
            val mapped = GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, packedBytes, GLES30.GL_MAP_READ_BIT)
                as ByteBuffer? ?: throw failedCall("glMapBufferRange")
            val result = try {
                read(PackedFrame(layout, oldest.time, mapped))
            } catch (failure: Throwable) {
                if (!GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)) failure.addSuppressed(GlFailure.BufferLost())
                throw failure
            }
            if (!GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)) throw GlFailure.BufferLost()
            return result
        } finally {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        }
    }

    override fun close() {
        pending.clear()
        GLES30.glDeleteBuffers(PACK_BUFFERS, buffers, 0)
        charges.forEach(GlBudget.Charge::close)
        charges.clear()
        resources.framebuffers.recycle(target)
    }

    private class Pending(val buffer: Int, val time: ResultTime)

    private companion object {
        const val PACK_BUFFERS = 2
    }
}

class PackedFrame internal constructor(val layout: PackedLayout, val time: ResultTime, private val bytes: ByteBuffer) {
    fun copyInto(planes: YuvPlanes) = layout.unpack(bytes, planes)
}
