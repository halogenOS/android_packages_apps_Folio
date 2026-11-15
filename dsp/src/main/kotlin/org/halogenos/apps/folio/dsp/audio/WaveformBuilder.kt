// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.checkNativeSuccess

class PeakWindows(val channels: ChannelCount, private val values: ShortArray) {
    val windows: Int get() = values.size / (channels.value * VALUES_PER_PEAK)

    fun minimum(window: Int, channel: Int): Short = values[index(window, channel)]

    fun maximum(window: Int, channel: Int): Short = values[index(window, channel) + 1]

    private fun index(window: Int, channel: Int): Int {
        require(window in 0 until windows && channel in 0 until channels.value) { "No peak at $window, $channel" }
        return (window * channels.value + channel) * VALUES_PER_PEAK
    }

    internal companion object {
        const val VALUES_PER_PEAK = 2
    }
}

class WaveformBuilder(sampleRate: SampleRate, val channels: ChannelCount) : AutoCloseable {
    private val handle = NativeHandle(
        AudioNative.createWaveform(sampleRate = sampleRate.hertz, channels = channels.value, windowUs = WINDOW.us),
        AudioNative::releaseWaveform,
    )

    fun append(block: FloatPcm, start: Duration) {
        require(block.channels == channels) { "The waveform takes $channels channels, got ${block.channels}" }
        handle.withObject { AudioNative.appendWaveform(it, block.bytes, block.frames, start.inWholeMicroseconds) }
            .checkNativeSuccess()
    }

    fun peaks(duration: MediaDuration): PeakWindows {
        val values = Math.multiplyExact(duration.windowsOf(WINDOW), channels.value * PeakWindows.VALUES_PER_PEAK)
        val peaks = ByteBuffer.allocateDirect(Math.multiplyExact(values, Short.SIZE_BYTES))
            .order(ByteOrder.nativeOrder())
        handle.withObject { AudioNative.readWaveform(it, firstWindow = 0, peaks = peaks) }.checkNativeSuccess()
        return PeakWindows(channels, ShortArray(values).also { peaks.asShortBuffer().get(it) })
    }

    override fun close() = handle.close()

    companion object {
        val WINDOW = MediaDuration.ofMilliseconds(10)
    }
}
