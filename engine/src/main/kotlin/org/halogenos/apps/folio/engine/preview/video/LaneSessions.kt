// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.gl.FrameInput
import org.halogenos.apps.folio.gpu.gl.Framebuffer
import org.halogenos.apps.folio.gpu.gl.GlThread
import org.halogenos.apps.folio.gpu.gl.OesInput
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.gl.copyFrom
import org.halogenos.apps.folio.gpu.gl.presentationTimestamp
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodedFrame
import org.halogenos.apps.folio.media.decode.DecoderOutput
import org.halogenos.apps.folio.media.decode.OutputFrameDecoder

internal class LaneThread(val thread: GlThread, val gl: LaneGl) {
    suspend fun <R> onGl(block: suspend LaneGl.() -> R): R = thread.withGl { gl.block() }
}

internal class Positioned(val session: LaneSession, val restarted: Boolean, val keyframe: SourceTime?)

internal sealed class LaneInput : AutoCloseable {
    abstract val frame: FrameInput
    abstract val output: DecoderOutput

    class External(val input: OesInput) : LaneInput() {
        override val frame: FrameInput get() = input
        override val output: DecoderOutput = DecoderOutput.Rendered(input.surface)

        override fun close() = input.close()
    }

    class Planes(val input: PlaneInput) : LaneInput() {
        val planes = YuvPlanes(input.planeSize)
        override val frame: FrameInput get() = input
        override val output: DecoderOutput get() = DecoderOutput.Images

        override fun close() = input.close()
    }
}

internal class LaneSession(val decoder: OutputFrameDecoder, val input: LaneInput) {
    var stale = false
        private set

    var closed = false
        private set

    suspend fun <R> convert(lane: LaneThread, decoded: DecodedFrame, use: LaneGl.(Framebuffer) -> R): R {
        try {
            return when (val current = input) {
                is LaneInput.External -> {
                    withContext(NonCancellable) { decoder.render(decoded) }
                    lane.onGl { use(take(current.input, decoded.time.presentationTimestamp)) }
                }
                is LaneInput.Planes -> {
                    withContext(NonCancellable) { decoder.readImage(decoded, current.planes::copyFrom) }
                    lane.onGl { use(take(current.input, current.planes)) }
                }
            }
        } catch (cancelled: CancellationException) {
            stale = input is LaneInput.External
            throw cancelled
        }
    }

    suspend fun close(lane: LaneThread) = withContext(NonCancellable) {
        if (closed) return@withContext
        closed = true
        try {
            withContext(Dispatchers.IO) { decoder.close() }
        } finally {
            lane.thread.withGl { input.close() }
        }
    }
}

internal class LaneSessions(private val context: Context, private val source: Uri, private val codecs: CodecBudget) {
    var current: LaneSession? = null
        private set

    suspend fun current(lane: LaneThread): LaneSession {
        current?.takeIf { it.stale }?.let {
            current = null
            it.close(lane)
        }
        return current ?: open(lane, CodecPriority.PREVIEW).also { current = it }
    }

    suspend fun at(lane: LaneThread, index: FrameIndex, frame: Frame): Positioned {
        val keyframe = index.keyframeAtOrBefore(frame.time)
        val decoder = current(lane).decoder
        val position = decoder.position?.takeUnless { decoder.ended }
        val follows = position != null && index.followsDirectly(position, frame)
        if (follows || decoder.decodesOnTo(frame.time, keyframe)) {
            return Positioned(current(lane), restarted = false, keyframe)
        }
        return Positioned(seek(lane, keyframe ?: frame.time), restarted = true, keyframe)
    }

    fun replace(session: LaneSession?): LaneSession? = current.also { current = session }

    suspend fun open(lane: LaneThread, priority: CodecPriority): LaneSession {
        val input = lane.onGl { input() }
        try {
            return LaneSession(OutputFrameDecoder.open(context, source, codecs, priority, input.output), input)
        } catch (failure: Throwable) {
            withContext(NonCancellable) { lane.thread.withGl { input.close() } }
            throw failure
        }
    }

    private suspend fun seek(lane: LaneThread, time: SourceTime): LaneSession {
        current?.takeUnless { it.decoder.canSeek }?.let {
            current = null
            it.close(lane)
        }
        return current(lane).also { it.decoder.seek(time) }
    }
}
