// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.codec.OPUS_CODEC_DELAY_KEY

fun interface PacketTimes {
    fun timeUsOf(containerTimeUs: Long, packet: ByteBuffer): Long
}

class TrimmedCodecDelay(val delay: Duration, val packetTimes: PacketTimes)

class SourceAudioTrack(
    val index: Int,
    val format: MediaFormat,
    val maxSampleSize: Int?,
    val presentationEnd: SourceTime?,
    val trimmedDelay: TrimmedCodecDelay?,
) {
    init {
        require(index >= 0) { "A track index is never negative, got $index" }
        require(maxSampleSize == null || maxSampleSize > 0) { "A largest sample has a size, got $maxSampleSize" }
    }

    val mime: String = requireNotNull(format.getString(MediaFormat.KEY_MIME)) { "An audio track names its type" }

    val decoderFormat: MediaFormat
        get() = MediaFormat(format).apply {
            maxSampleSize?.let { setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, it) }
            if (trimmedDelay != null) setByteBuffer(OPUS_CODEC_DELAY_KEY, noCodecDelay())
        }

    fun packetTimeUs(containerTimeUs: Long, packet: ByteBuffer): Long =
        trimmedDelay?.packetTimes?.timeUsOf(containerTimeUs, packet) ?: containerTimeUs

    fun pcmOf(decoded: DecodedPcmFormat): SourcePcm =
        SourcePcm(decoded, trimmedDelay?.let { CodecDelayTrim(it.delay, decoded.pcm.rate) }, presentationEnd)

    private companion object {
        fun noCodecDelay(): ByteBuffer =
            ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.nativeOrder()).putLong(0, 0)
    }
}
