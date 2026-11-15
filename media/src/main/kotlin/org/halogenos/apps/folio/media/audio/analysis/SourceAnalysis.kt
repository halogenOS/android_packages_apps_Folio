// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.nio.ByteBuffer
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.PeakWindows
import org.halogenos.apps.folio.edit.analysis.RmsWindows

class SourceAnalysis(val peaks: PeakWindows, val rms: RmsWindows)

internal object StoredPeaks {
    private const val HEADER_BYTES = 2 * Int.SIZE_BYTES
    private const val PEAK_BYTES = 2 * Short.SIZE_BYTES

    fun encode(peaks: PeakWindows): ByteArray {
        val channels = peaks.channels.value
        val buffer = ByteBuffer.allocate(HEADER_BYTES + peaks.windows * channels * PEAK_BYTES)
        buffer.putInt(channels).putInt(peaks.windows)
        for (window in 0 until peaks.windows) {
            for (channel in 0 until channels) {
                buffer.putShort(peaks.minimum(window, channel)).putShort(peaks.maximum(window, channel))
            }
        }
        return buffer.array()
    }

    fun decode(bytes: ByteArray): PeakWindows {
        if (bytes.size < HEADER_BYTES) throw CorruptAnalysis(AnalysisKind.WAVEFORM)
        val buffer = ByteBuffer.wrap(bytes)
        val channels = buffer.getInt()
        val windows = buffer.getInt()
        val expected = windows.toLong() * channels * PEAK_BYTES
        if (channels <= 0 || windows < 0 || expected != buffer.remaining().toLong()) {
            throw CorruptAnalysis(AnalysisKind.WAVEFORM)
        }
        val values = ShortArray(buffer.remaining() / Short.SIZE_BYTES) { buffer.getShort() }
        return PeakWindows(ChannelCount(channels), values)
    }
}
