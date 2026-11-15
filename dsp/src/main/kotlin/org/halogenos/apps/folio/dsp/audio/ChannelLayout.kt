// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.dsp.nativeCode

class ChannelLayout private constructor(private val speakers: List<Speaker>) {
    val channels = ChannelCount(speakers.size)

    internal fun nativeSpeakers(): ByteBuffer =
        ByteBuffer.allocateDirect(speakers.size * Int.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
            asIntBuffer().put(speakers.map { it.nativeCode }.toIntArray())
        }

    companion object {
        fun of(channels: ChannelCount, mask: Int): ChannelLayout {
            val declared = mask.takeUnless { it == AudioFormat.CHANNEL_INVALID } ?: standardMask(channels)
            require(Integer.bitCount(declared) == channels.value) {
                "The channel mask $declared does not name ${channels.value} speakers"
            }
            val speakers = Speaker.entries.filter { declared and it.maskBit != 0 }.sortedBy { it.maskBit }
            require(speakers.size == channels.value) {
                "The channel mask $declared names a speaker that cannot be placed"
            }
            return ChannelLayout(speakers)
        }

        private fun standardMask(channels: ChannelCount): Int =
            requireNotNull(STANDARD_MASKS[channels.value]) { "No standard layout has ${channels.value} channels" }

        private val STANDARD_MASKS = mapOf(
            1 to AudioFormat.CHANNEL_OUT_MONO,
            2 to AudioFormat.CHANNEL_OUT_STEREO,
            3 to (AudioFormat.CHANNEL_OUT_STEREO or AudioFormat.CHANNEL_OUT_LOW_FREQUENCY),
            4 to AudioFormat.CHANNEL_OUT_QUAD,
            5 to (AudioFormat.CHANNEL_OUT_QUAD or AudioFormat.CHANNEL_OUT_FRONT_CENTER),
            6 to AudioFormat.CHANNEL_OUT_5POINT1,
            7 to (AudioFormat.CHANNEL_OUT_5POINT1 or AudioFormat.CHANNEL_OUT_BACK_CENTER),
            8 to AudioFormat.CHANNEL_OUT_7POINT1_SURROUND,
        )
    }
}
