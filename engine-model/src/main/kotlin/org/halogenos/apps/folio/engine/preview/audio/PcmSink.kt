// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.media.audio.PcmFormat

data class SinkPosition(val frames: FrameCount, val at: MonotonicTime)

interface PcmSink : AutoCloseable {
    val bufferFrames: FrameCount

    val underruns: Int

    fun write(samples: FloatArray, from: Int, until: Int)

    fun play()

    fun pause()

    fun heard(): SinkPosition?

    fun duck(ducked: Boolean)
}

fun interface PcmSinks {
    fun open(format: PcmFormat): PcmSink
}
