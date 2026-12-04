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

    fun queuedSamples(presentedSamples: Long): Long {
        require(presentedSamples > 0) { "An encoder presents at least one sample" }
        val packets = packetsSpanning(Math.addExact(presentedSamples, primingSamples))
        return Math.multiplyExact(packets, samplesPerPacket) - primingSamples
    }

    fun flushedPackets(queuedSamples: Long): IntRange {
        require(queuedSamples > 0) { "An encoder flushes at least one queued sample" }
        val exactDelay = packetsSpanning(Math.addExact(queuedSamples, primingSamples))
        val wholePacketDelay = Math.addExact(packetsSpanning(queuedSamples), packetsSpanning(primingSamples))
        return Math.toIntExact(exactDelay)..Math.toIntExact(wholePacketDelay)
    }

    fun checkFlushed(packets: Int, queuedSamples: Long) {
        val flushed = flushedPackets(queuedSamples)
        check(packets in flushed) {
            "$packets coded audio packets do not flush $queuedSamples queued samples after a delay of " +
                "$primingSamples samples in $flushed packets"
        }
    }

    fun checkCovers(packets: Int, end: MediaDuration) = checkFlushed(packets, queuedSamples(rate.nearestFrame(end.us)))

    private fun packetsSpanning(samples: Long): Long = Math.addExact(samples, samplesPerPacket - 1) / samplesPerPacket
}
