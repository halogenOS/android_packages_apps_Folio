// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.gl.FrameTarget
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.PlaneOutput
import org.halogenos.apps.folio.gpu.gl.WindowTarget
import org.halogenos.apps.folio.gpu.gl.copyInto
import org.halogenos.apps.folio.media.encode.EncodedVideo
import org.halogenos.apps.folio.media.encode.EncoderSession

sealed class GlOutlet : AutoCloseable {
    abstract val target: FrameTarget

    abstract suspend fun prepare()

    abstract suspend fun end()

    abstract suspend fun encode(end: ResultTime, firstFrameQueued: () -> Unit): EncodedVideo

    class Planes(
        resources: GlResources,
        size: PixelSize,
        encoding: YuvEncoding,
        private val encoder: EncoderSession,
    ) : GlOutlet() {
        private val frames = frameQueue<ResultTime>()
        private val free = planePool(size)

        override val target = PlaneOutput(resources, size, encoding)

        override suspend fun prepare() {
            if (!target.accepts) takeOldest()
        }

        override suspend fun end() {
            while (target.waiting > 0) takeOldest()
            frames.close()
        }

        override suspend fun encode(end: ResultTime, firstFrameQueued: () -> Unit): EncodedVideo {
            var queued = 0
            for (frame in frames) {
                encoder.nextInputImage().use { slot -> slot.queue(frame.planes.copyInto(slot.image), frame.position) }
                free.send(frame.planes)
                queued++
                if (queued == 1) firstFrameQueued()
            }
            encoder.endInput(end)
            return encoder.drainToEnd()
        }

        override fun close() = target.close()

        private suspend fun takeOldest() {
            val planes = free.receive()
            val time = target.takeOldest { packed ->
                packed.copyInto(planes)
                packed.time
            }
            frames.send(Pooled(time, planes))
        }
    }

    class EncoderSurface(resources: GlResources, private val encoder: EncoderSession) : GlOutlet() {
        private val rendered = CompletableDeferred<Unit>()

        override val target = WindowTarget(
            resources,
            checkNotNull(encoder.surface) { "${encoder.name} was started without an input surface" },
        )

        override suspend fun prepare() = Unit

        override suspend fun end() {
            rendered.complete(Unit)
        }

        override suspend fun encode(end: ResultTime, firstFrameQueued: () -> Unit): EncodedVideo {
            firstFrameQueued()
            return try {
                coroutineScope {
                    val drained = async { encoder.drainToEnd() }
                    rendered.await()
                    encoder.endInput(end)
                    drained.await()
                }
            } catch (failure: Throwable) {
                try {
                    encoder.stop()
                } catch (stopFailure: IllegalStateException) {
                    failure.addSuppressed(stopFailure)
                }
                throw failure
            }
        }

        override fun close() = target.close()
    }
}
