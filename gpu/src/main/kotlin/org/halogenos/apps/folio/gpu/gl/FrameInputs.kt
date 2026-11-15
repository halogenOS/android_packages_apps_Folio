// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES30
import android.opengl.Matrix
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.program.OesToRgbProgram
import org.halogenos.apps.folio.gpu.program.YuvToRgbProgram
import org.halogenos.apps.folio.gpu.yuv420Chroma
import org.halogenos.apps.folio.gpu.yuv420Samples

class PlaneInput(
    resources: GlResources,
    val planeSize: PixelSize,
    encoding: YuvEncoding,
    turn: Rotation = Rotation.DEGREES_0,
) : FrameInput, AutoCloseable {
    private val context = resources.context
    private val program = resources.programs.bind(YuvToRgbProgram.decoding(encoding, turn))
    private val charge = resources.budget.charge(ByteSize(planeSize.yuv420Samples))
    private val textures = mutableListOf<GlTexture>()

    override val size: PixelSize = turn.turn(planeSize)

    init {
        try {
            val chroma = planeSize.yuv420Chroma
            for (plane in listOf(planeSize, chroma, chroma)) {
                textures += GlTexture.allocate(plane, TextureStorage.R8, TextureFilter.NEAREST)
                checkGl("Allocating a plane of ${plane.width} x ${plane.height}")
            }
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    fun upload(planes: YuvPlanes) {
        context.checkThread()
        require(planes.size == planeSize) { "The planes are of ${planes.size}, and the input is of $planeSize" }
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        planes.planes.zip(textures).forEach { (plane, texture) ->
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture.id)
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                0,
                0,
                plane.size.width,
                plane.size.height,
                GLES30.GL_RED,
                GLES30.GL_UNSIGNED_BYTE,
                plane.samples,
            )
        }
        checkGl("Uploading planes")
    }

    override fun draw(frame: Framebuffer) = program.draw(frame.target, textures)

    override fun close() {
        textures.forEach(GlTexture::close)
        textures.clear()
        charge.close()
    }
}

class OesInput(resources: GlResources, override val size: PixelSize) : FrameInput, AutoCloseable {
    private val context = resources.context
    private val program = resources.programs.bind(OesToRgbProgram.values())
    private val texture = GlTexture.create(TextureTarget.EXTERNAL, TextureFilter.LINEAR)
    private val arrived = MutableStateFlow(0L)
    private var latchedFrames = 0L
    private val surfaceTexture = SurfaceTexture(texture.id).apply {
        setDefaultBufferSize(size.width, size.height)
        setOnFrameAvailableListener({ arrived.update { it + 1 } }, null)
    }
    private val latched = FloatArray(MATRIX_SIZE)
    private val transform = FloatArray(MATRIX_SIZE)
    private var hasFrame = false

    val surface = Surface(surfaceTexture)

    suspend fun latch(expected: PresentationTimestamp) {
        context.checkThread()
        arrived.first { it > latchedFrames }
        surfaceTexture.updateTexImage()
        latchedFrames++
        val latchedNs = surfaceTexture.timestamp
        if (latchedNs != expected.nanos) throw GlFailure.UnexpectedFrame(expectedNs = expected.nanos, latchedNs)
        surfaceTexture.getTransformMatrix(latched)
        Matrix.multiplyMM(transform, 0, latched, 0, TOP_ROW_FIRST, 0)
        hasFrame = true
    }

    override fun draw(frame: Framebuffer) {
        check(hasFrame) { "No frame was latched" }
        program.draw(frame.target, listOf(texture), transform)
    }

    override fun close() {
        surface.release()
        surfaceTexture.release()
        texture.close()
    }

    private companion object {
        const val MATRIX_SIZE = 16
        val TOP_ROW_FIRST = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)
    }
}
