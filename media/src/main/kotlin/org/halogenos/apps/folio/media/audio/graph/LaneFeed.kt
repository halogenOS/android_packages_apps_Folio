// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm

internal class LaneFeed(
    private val graph: CoordinatedAudioGraph,
    private val lane: GraphLane,
    private val format: DecodedPcmFormat,
) {
    private val channels = format.pcm.channels.value
    private val block = FloatPcm(format.pcm.channels, format.pcm.rate.blockFrames)

    val first: Long = graph.firstFrameOf(lane).value

    var position: Long = first
        private set

    val emitted: Boolean get() = position > first

    suspend fun decoded(buffer: ByteBuffer, offset: Int, firstFrame: Int, frames: Int) {
        var done = 0
        while (done < frames) {
            val count = minOf(block.capacity, frames - done)
            format.read(buffer, offset + (firstFrame + done) * format.bytesPerFrame, count, block)
            push()
            done += count
        }
    }

    suspend fun silence(frames: Long) {
        var left = frames
        while (left > 0) {
            val count = minOf(block.capacity.toLong(), left).toInt()
            for (sample in 0 until count * channels) block.samples.put(sample, 0f)
            block.frames = count
            push()
            left -= count
        }
    }

    suspend fun silenceUntil(end: Long) = silence(end - position)

    suspend fun place(pcm: ResultPcm) {
        silenceUntil(pcm.start.value)
        var frame = Math.toIntExact((position - pcm.start.value).coerceAtLeast(0))
        while (frame < pcm.frames) {
            val count = minOf(block.capacity, pcm.frames - frame)
            block.samples.duplicate().put(pcm.samples, frame * channels, count * channels)
            block.frames = count
            push()
            frame += count
        }
    }

    suspend fun finish() = graph.finishLane(lane)

    private suspend fun push() {
        currentCoroutineContext().ensureActive()
        graph.process(lane, block, FrameCount(position))
        position += block.frames
    }
}
