// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.dsp.audio.FloatPcm

private const val BYTE_MASK = 0xff
private const val UNSIGNED_8_MIDPOINT = 1 shl 7
private const val SIGNED_16_FULL_SCALE = (1 shl 15).toFloat()
private const val SIGNED_24_FULL_SCALE = (1 shl 23).toFloat()
private const val SIGNED_32_FULL_SCALE = -Int.MIN_VALUE.toDouble()

enum class PcmEncoding(val bytesPerSample: Int) {
    UNSIGNED_8(Byte.SIZE_BYTES) {
        override fun read(buffer: ByteBuffer, offset: Int): Float =
            ((buffer.get(offset).toInt() and BYTE_MASK) - UNSIGNED_8_MIDPOINT) / UNSIGNED_8_MIDPOINT.toFloat()
    },
    SIGNED_16(Short.SIZE_BYTES) {
        override fun read(buffer: ByteBuffer, offset: Int): Float = buffer.getShort(offset) / SIGNED_16_FULL_SCALE
    },
    SIGNED_24_PACKED(Byte.SIZE_BYTES * 3) {
        override fun read(buffer: ByteBuffer, offset: Int): Float {
            val low = buffer.get(offset).toInt() and BYTE_MASK
            val middle = buffer.get(offset + 1).toInt() and BYTE_MASK
            val high = buffer.get(offset + 2).toInt()
            return (low or (middle shl Byte.SIZE_BITS) or (high shl Short.SIZE_BITS)) / SIGNED_24_FULL_SCALE
        }
    },
    SIGNED_32(Int.SIZE_BYTES) {
        override fun read(buffer: ByteBuffer, offset: Int): Float =
            (buffer.getInt(offset) / SIGNED_32_FULL_SCALE).toFloat()
    },
    FLOAT_32(Float.SIZE_BYTES) {
        override fun read(buffer: ByteBuffer, offset: Int): Float =
            buffer.getFloat(offset).also { check(it.isFinite()) { "The decoder wrote a sample that is not finite" } }
    },
    ;

    abstract fun read(buffer: ByteBuffer, offset: Int): Float
}

data class DecodedPcmFormat(val pcm: PcmFormat, val encoding: PcmEncoding) {
    val bytesPerFrame: Int get() = pcm.channels.value * encoding.bytesPerSample

    fun read(buffer: ByteBuffer, offset: Int, frames: Int, into: FloatPcm) {
        require(into.channels == pcm.channels) { "Decoded PCM of ${pcm.channels} channels fills ${into.channels}" }
        require(frames in 0..into.capacity) { "$frames frames do not fit a block of ${into.capacity}" }
        require(offset >= 0 && frames <= (buffer.limit() - offset) / bytesPerFrame) {
            "$frames frames from byte $offset lie outside the decoded buffer"
        }
        val ordered = buffer.duplicate().order(ByteOrder.nativeOrder())
        for (sample in 0 until frames * pcm.channels.value) {
            into.samples.put(sample, encoding.read(ordered, offset + sample * encoding.bytesPerSample))
        }
        into.frames = frames
    }
}
