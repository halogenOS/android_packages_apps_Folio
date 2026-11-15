// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.nearestFrame

data class AudioPacketClock(val rate: SampleRate, val samplesPerPacket: Long, val primingSamples: Long) {
    init {
        require(samplesPerPacket > 0 && primingSamples >= 0) { "An audio packet clock counts whole samples" }
    }

    fun codedSamples(packets: Int): Long {
        require(packets > 0) { "A coded audio track holds packets" }
        return Math.multiplyExact(packets.toLong(), samplesPerPacket)
    }

    fun mediaDuration(packets: Int): MediaDuration = MediaDuration(rate.framesToUs(codedSamples(packets)))

    fun packetTimeUs(index: Int): Long {
        require(index >= 0) { "A packet index is never negative, got $index" }
        val samples = Math.multiplyExact(index.toLong(), samplesPerPacket) - primingSamples
        return if (samples < 0) -rate.framesToUs(-samples) else rate.framesToUs(samples)
    }

    fun trailingPadding(packets: Int, presentedSamples: Long): Long {
        val padding = codedSamples(packets) - Math.addExact(presentedSamples, primingSamples)
        check(padding in 0 until samplesPerPacket) {
            "$packets coded audio packets do not end within one packet after $presentedSamples presented samples"
        }
        return padding
    }

    fun checkCovers(packets: Int, end: MediaDuration) {
        trailingPadding(packets, rate.nearestFrame(end.us))
    }
}
