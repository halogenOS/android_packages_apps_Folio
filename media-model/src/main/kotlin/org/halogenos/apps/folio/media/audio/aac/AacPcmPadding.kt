// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.ChannelCount

class AacPcmPadding(private val channels: ChannelCount) {
    private val packetFrames = AacSampleClock.SAMPLES_PER_PACKET.toInt()
    private val history = ShortArray(Math.multiplyExact(packetFrames, channels.value))
    private var written = 0L

    fun append(sample: Short) {
        history[(written % history.size).toInt()] = sample
        written++
    }

    fun append(samples: ShortArray, offset: Int = 0, count: Int = samples.size) {
        require(offset in 0..samples.size && count in 0..samples.size - offset) {
            "$count samples from $offset lie outside ${samples.size}"
        }
        var source = offset
        var left = count
        while (left > 0) {
            val destination = (written % history.size).toInt()
            val size = minOf(left, history.size - destination)
            samples.copyInto(history, destination, source, source + size)
            written += size
            source += size
            left -= size
        }
    }

    fun padding(queuedFrames: Long): ShortArray {
        val channels = channels.value
        check(written > 0 && written % channels == 0L) { "Padding reflects whole frames of written PCM" }
        val frames = written / channels
        require(queuedFrames >= frames) { "Padding extends $frames written frames, it cannot end at $queuedFrames" }
        val count = Math.toIntExact(queuedFrames - frames)
        val available = minOf(frames, packetFrames.toLong()).toInt()
        return ShortArray(Math.multiplyExact(count, channels)) { index ->
            val phase = (index / channels) % (2 * available)
            val back = if (phase < available) phase else 2 * available - phase - 1
            val source = written - (back + 1L) * channels + index % channels
            history[(source % history.size).toInt()]
        }
    }
}
