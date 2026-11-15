// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.media.audio.PcmFormat

internal class AudioTrackSink(format: PcmFormat, private val clock: MonotonicClock) : PcmSink {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(movieAudioAttributes)
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(format.rate.hertz)
                .placing(format)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    private val timestamp = AudioTimestamp()
    @Volatile private var closed = false

    override val bufferFrames: FrameCount = FrameCount(track.bufferSizeInFrames.toLong())

    override val underruns: Int
        @Synchronized get() = if (closed) 0 else track.underrunCount

    override fun write(samples: FloatArray, from: Int, until: Int) {
        check(!closed) { "The audio output is closed" }
        val written = track.write(samples, from, until - from, AudioTrack.WRITE_BLOCKING)
        check(written >= 0) { "The audio output refused PCM with error $written" }
    }

    @Synchronized
    override fun play() {
        check(!closed) { "The audio output is closed" }
        track.play()
    }

    @Synchronized
    override fun pause() {
        if (!closed) track.pause()
    }

    @Synchronized
    override fun heard(): SinkPosition? {
        if (closed || !track.getTimestamp(timestamp) || timestamp.framePosition <= 0) return null
        val reported = MonotonicTime(timestamp.nanoTime)
        return SinkPosition(FrameCount(timestamp.framePosition), minOf(reported, clock.now()))
    }

    @Synchronized
    override fun duck(ducked: Boolean) {
        if (!closed) track.setVolume(movieVolume(ducked))
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        track.release()
    }

    private companion object {
        fun AudioFormat.Builder.placing(format: PcmFormat): AudioFormat.Builder =
            format.channelMask?.let { setChannelMask(it) } ?: setChannelIndexMask((1 shl format.channels.value) - 1)
    }
}

val deviceSinks = PcmSinks { AudioTrackSink(it, SystemMonotonicClock) }
