// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.AudioFormat
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import org.halogenos.apps.folio.edit.output.AacBitrate
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.media.audio.PcmFormat

internal const val AAC_LC = MediaCodecInfo.CodecProfileLevel.AACObjectLC

internal data class AacEncoderSetup(val encoderName: String, val pcm: PcmFormat, val bitRate: BitRate) {
    val configuration: MediaFormat
        get() = requestedFormat(pcm).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, Math.toIntExact(bitRate.bitsPerSecond))
        }

    companion object {
        fun select(format: PcmFormat, source: BitRate?, requested: BitRate?): AacEncoderSetup {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val name = codecs.findEncoderForFormat(requestedFormat(format)) ?: throw AacEncoderUnavailable(format)
            val capabilities = codecs.codecInfos.first { it.name == name }
                .getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_AAC)
            val range = capabilities.audioCapabilities?.bitrateRange ?: throw AacEncoderUnavailable(format)
            val bitRate = AacBitrate.wanted(source, format.channels, requested)
                .coerceIn(BitRate(range.lower.toLong())..BitRate(range.upper.toLong()))
            val setup = AacEncoderSetup(name, format, bitRate)
            if (!capabilities.isFormatSupported(setup.configuration)) throw AacEncoderUnavailable(format)
            return setup
        }

        private fun requestedFormat(format: PcmFormat): MediaFormat =
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, format.rate.hertz, format.channels.value)
                .apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, AAC_LC)
                    setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    format.channelMask?.let { setInteger(MediaFormat.KEY_CHANNEL_MASK, it) }
                }
    }
}
