// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import android.media.AudioFormat
import android.media.MediaFormat
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.decode.intOrNull

class UnsupportedPcmEncoding(val androidEncoding: Int) :
    IllegalStateException("The decoder writes PCM in the encoding $androidEncoding")

internal val PcmEncoding.androidEncoding: Int
    get() = when (this) {
        PcmEncoding.UNSIGNED_8 -> AudioFormat.ENCODING_PCM_8BIT
        PcmEncoding.SIGNED_16 -> AudioFormat.ENCODING_PCM_16BIT
        PcmEncoding.SIGNED_24_PACKED -> AudioFormat.ENCODING_PCM_24BIT_PACKED
        PcmEncoding.SIGNED_32 -> AudioFormat.ENCODING_PCM_32BIT
        PcmEncoding.FLOAT_32 -> AudioFormat.ENCODING_PCM_FLOAT
    }

val MediaFormat.encoderDelayFrames: Long? get() = intOrNull(MediaFormat.KEY_ENCODER_DELAY)?.toLong()

internal val PcmFormat.androidChannelMask: Int get() = channelMask ?: AudioFormat.CHANNEL_INVALID

fun MediaFormat.toDecodedPcmFormat(): DecodedPcmFormat {
    val code = getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
    val encoding = PcmEncoding.entries.singleOrNull { it.androidEncoding == code } ?: throw UnsupportedPcmEncoding(code)
    val mask = getInteger(MediaFormat.KEY_CHANNEL_MASK, AudioFormat.CHANNEL_INVALID)
    val pcm = PcmFormat(
        rate = SampleRate(getInteger(MediaFormat.KEY_SAMPLE_RATE)),
        channels = ChannelCount(getInteger(MediaFormat.KEY_CHANNEL_COUNT)),
        channelMask = mask.takeUnless { it == AudioFormat.CHANNEL_INVALID },
    )
    return DecodedPcmFormat(pcm, encoding)
}
