// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.gl.FrameInput
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.OesInput
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.gl.copyFrom
import org.halogenos.apps.folio.gpu.gl.presentationTimestamp
import org.halogenos.apps.folio.media.decode.DecoderOutput
import org.halogenos.apps.folio.media.decode.RetainedFrame

private const val FRAMES_WAITING_BETWEEN_STAGES = 2
private const val FRAMES_IN_FLIGHT = FRAMES_WAITING_BETWEEN_STAGES + 2

data class FramePosition(val source: SourceTime, val time: ResultTime)

internal class Pooled<P>(val position: P, val planes: YuvPlanes)

internal fun planePool(size: PixelSize) =
    Channel<YuvPlanes>(FRAMES_IN_FLIGHT).apply { repeat(FRAMES_IN_FLIGHT) { trySend(YuvPlanes(size)).getOrThrow() } }

internal fun <P> frameQueue() = Channel<Pooled<P>>(FRAMES_WAITING_BETWEEN_STAGES)

interface DecodedFrameSink {
    val output: DecoderOutput

    suspend fun handOver(frame: RetainedFrame)

    fun end()
}

sealed class GlIntake : DecodedFrameSink, AutoCloseable {
    abstract val input: FrameInput

    abstract suspend fun take(): FramePosition?

    class Planes(override val input: PlaneInput) : GlIntake() {
        private val frames = frameQueue<FramePosition>()
        private val free = planePool(input.planeSize)

        override val output: DecoderOutput get() = DecoderOutput.Images

        override suspend fun handOver(frame: RetainedFrame) {
            val planes = free.receive()
            frame.readImage(planes::copyFrom)
            frames.send(Pooled(FramePosition(frame.source, frame.time), planes))
        }

        override suspend fun take(): FramePosition? {
            val frame = frames.receiveCatching().getOrNull() ?: return null
            input.upload(frame.planes)
            free.send(frame.planes)
            return frame.position
        }

        override fun end() {
            frames.close()
        }

        override fun close() = input.close()
    }

    class External(resources: GlResources, size: PixelSize) : GlIntake() {
        private class Released(val position: FramePosition, val latched: CompletableDeferred<Unit>)

        private val frames = Channel<Released>(Channel.RENDEZVOUS)

        override val input = OesInput(resources, size)

        override val output: DecoderOutput = DecoderOutput.Rendered(input.surface)

        override suspend fun handOver(frame: RetainedFrame) {
            frame.renderAtTime()
            val latched = CompletableDeferred<Unit>()
            frames.send(Released(FramePosition(frame.source, frame.time), latched))
            latched.await()
        }

        override suspend fun take(): FramePosition? {
            val frame = frames.receiveCatching().getOrNull() ?: return null
            input.latch(frame.position.time.presentationTimestamp)
            frame.latched.complete(Unit)
            return frame.position
        }

        override fun end() {
            frames.close()
        }

        override fun close() = input.close()
    }
}
