// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.edit.analysis.RmsWindows

class RmsBuilder(sampleRate: SampleRate, val channels: ChannelCount) : AutoCloseable {
    private val handle = NativeHandle(
        AudioNative.createRms(
            sampleRate = sampleRate.hertz,
            channels = channels.value,
            windowUs = RmsWindows.WINDOW.us,
        ),
        AudioNative::releaseRms,
    )

    fun append(block: FloatPcm, start: Duration) {
        require(block.channels == channels) { "The RMS windows take $channels channels, got ${block.channels}" }
        handle.withObject { AudioNative.appendRms(it, block.bytes, block.frames, start.inWholeMicroseconds) }
            .checkNativeSuccess()
    }

    fun covering(duration: MediaDuration): RmsWindows {
        val windows = duration.windowsOf(RmsWindows.WINDOW)
        val means = ByteBuffer.allocateDirect(Math.multiplyExact(windows, Double.SIZE_BYTES))
            .order(ByteOrder.nativeOrder())
        handle.withObject { AudioNative.readRms(it, firstWindow = 0, means = means) }.checkNativeSuccess()
        return RmsWindows(DoubleArray(windows).also { means.asDoubleBuffer().get(it) }.asList())
    }

    override fun close() = handle.close()
}
