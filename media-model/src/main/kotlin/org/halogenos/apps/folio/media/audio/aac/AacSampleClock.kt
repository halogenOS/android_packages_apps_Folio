// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.nearestFrame
import org.halogenos.apps.folio.media.container.mp4.AudioPacketClock

object AacSampleClock {
    const val SAMPLES_PER_PACKET = 1_024L

    fun packetClock(rate: SampleRate, primingSamples: Long) = AudioPacketClock(rate, SAMPLES_PER_PACKET, primingSamples)

    fun statedPriming(rate: SampleRate, encoderDelay: Long?, firstPacketUs: Long): Long? {
        check(firstPacketUs <= 0) { "The AAC encoder placed its first packet at $firstPacketUs us" }
        val shifted = rate.nearestFrame(-firstPacketUs)
        if (encoderDelay == null) return shifted.takeIf { firstPacketUs < 0 }
        check(firstPacketUs == 0L || shifted == encoderDelay) {
            "The AAC encoder states a delay of $encoderDelay samples but places its first packet at $firstPacketUs us"
        }
        return encoderDelay
    }
}
