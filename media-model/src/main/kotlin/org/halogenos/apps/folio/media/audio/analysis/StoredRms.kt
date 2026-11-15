// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.nio.ByteBuffer
import org.halogenos.apps.folio.edit.analysis.RmsWindows

internal object StoredRms {
    private const val HEADER_BYTES = Int.SIZE_BYTES

    fun encode(rms: RmsWindows): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_BYTES + rms.meanSquares.size * Double.SIZE_BYTES)
        buffer.putInt(rms.meanSquares.size)
        rms.meanSquares.forEach { buffer.putDouble(it) }
        return buffer.array()
    }

    fun decode(bytes: ByteArray): RmsWindows {
        if (bytes.size < HEADER_BYTES) throw CorruptAnalysis(AnalysisKind.RMS)
        val buffer = ByteBuffer.wrap(bytes)
        val windows = buffer.getInt()
        if (windows < 0 || windows.toLong() * Double.SIZE_BYTES != buffer.remaining().toLong()) {
            throw CorruptAnalysis(AnalysisKind.RMS)
        }
        val meanSquares = List(windows) { buffer.getDouble() }
        if (meanSquares.any { !it.isFinite() || it < 0.0 }) throw CorruptAnalysis(AnalysisKind.RMS)
        return RmsWindows(meanSquares)
    }
}
