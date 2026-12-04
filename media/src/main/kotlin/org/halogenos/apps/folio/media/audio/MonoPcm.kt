// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import java.nio.ByteBuffer
import org.halogenos.apps.folio.dsp.audio.FloatPcm

internal fun DecodedPcmFormat.readMono(buffer: ByteBuffer, offset: Int, frames: Int): FloatArray {
    val block = FloatPcm(pcm.channels, frames)
    read(buffer, offset, frames, block)
    val channels = pcm.channels.value
    return FloatArray(frames) { frame ->
        (0 until channels).sumOf { block.samples[frame * channels + it].toDouble() }.toFloat() / channels
    }
}

internal fun List<FloatArray>.joined(): FloatArray {
    val joined = FloatArray(sumOf { it.size })
    var offset = 0
    for (block in this) {
        block.copyInto(joined, offset)
        offset += block.size
    }
    return joined
}
