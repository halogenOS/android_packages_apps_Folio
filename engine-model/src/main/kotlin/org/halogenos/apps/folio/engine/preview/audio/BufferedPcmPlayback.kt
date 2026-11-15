// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.engine.preview.playback.HeardAudio
import org.halogenos.apps.folio.engine.preview.playback.HeardPosition
import org.halogenos.apps.folio.engine.preview.playback.PlaybackClock
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm

internal class BufferedPcmPlayback(
    private val sink: PcmSink,
    private val format: PcmFormat,
    private val first: FrameCount,
    private val clock: PlaybackClock,
) : HeardAudio {
    @Volatile private var outputFirst: FrameCount? = null
    @Volatile private var writtenFrames = 0L
    private var playing = false

    @Volatile override var complete = false
        private set

    override val underruns: Int get() = sink.underruns

    override val written: ResultTime get() = format.timeOf(FrameCount((outputFirst ?: first).value + writtenFrames))

    override fun heard(): HeardPosition? = sink.heard()?.let { position ->
        HeardPosition(format.timeOf(FrameCount(checkNotNull(outputFirst).value + position.frames.value)), position.at)
    }

    suspend fun write(block: ResultPcm) {
        require(block.channels == format.channels) { "Result PCM reaches an output of another channel count" }
        if (block.end.value <= first.value) return
        val start = maxOf(first.value, block.start.value)
        val outputStart = outputFirst ?: FrameCount(start).also { outputFirst = it }
        check(start == outputStart.value + writtenFrames) { "Result PCM reaches the output with a gap" }
        val channels = format.channels.value
        var from = Math.toIntExact((start - block.start.value) * channels)
        if (!playing) {
            val room = (sink.bufferFrames.value - writtenFrames).coerceAtLeast(0)
            val untilFull = Math.toIntExact(minOf(block.samples.size.toLong(), from + room * channels))
            writeToSink(block.samples, from, untilFull)
            from = untilFull
            if (writtenFrames < sink.bufferFrames.value) return
            start()
        }
        if (from < block.samples.size) writeToSink(block.samples, from, block.samples.size)
    }

    fun finish() {
        complete = true
        start()
    }

    private suspend fun writeToSink(samples: FloatArray, from: Int, until: Int) {
        writtenFrames += (until - from) / format.channels.value
        sink.write(samples, from, until)
        currentCoroutineContext().ensureActive()
    }

    private fun start() {
        if (playing) return
        playing = true
        sink.play()
        clock.follow(this)
    }
}
