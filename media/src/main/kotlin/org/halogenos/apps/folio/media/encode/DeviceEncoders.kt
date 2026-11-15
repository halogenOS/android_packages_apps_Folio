// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.edit.output.AvailableEncoder
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.ProfileChoice
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.codec.CodecProfile
import org.halogenos.apps.folio.media.codec.mime
import org.halogenos.apps.folio.media.memory.BuildDocumentMemory
import org.halogenos.apps.folio.media.memory.DeviceMemory

val EncoderInput.colorFormat: Int
    get() = when (this) {
        EncoderInput.SURFACE -> CodecCapabilities.COLOR_FormatSurface
        EncoderInput.FLEXIBLE_YUV -> CodecCapabilities.COLOR_FormatYUV420Flexible
    }

class DeviceEncoders(private val codecs: List<MediaCodecInfo>, private val unusable: UnusableEncoders) : EncoderCaps {
    override fun encoders(codec: VideoCodec): List<AvailableEncoder> =
        codecs.mapNotNull { describe(it, codec) }.hardwareFirst(AvailableEncoder::hardware)

    override fun supports(encoder: AvailableEncoder, frame: PixelSize, rate: FrameRate, input: EncoderInput): Boolean {
        val capabilities = capabilities(encoder)
        val video = capabilities.video
        return input.colorFormat in capabilities.codec.colorFormats &&
            frame.width % video.widthAlignment == 0 && frame.height % video.heightAlignment == 0 &&
            video.areSizeAndRateSupported(frame.width, frame.height, rate.perSecond.toDouble())
    }

    override fun isUsable(
        encoder: AvailableEncoder,
        profile: ProfileChoice,
        shortSide: ShortSide,
        input: EncoderInput,
    ): Boolean = isUsable(combination(encoder, profile.chosen, shortSide, input))

    internal fun isUsable(combination: EncoderCombination): Boolean = combination !in unusable

    suspend fun markUnusable(combination: EncoderCombination) = unusable.mark(combination)

    internal fun capabilities(encoder: AvailableEncoder): VideoEncoderCapabilities =
        checkNotNull(capabilitiesOf(codecs.single { it.name == encoder.name }, encoder.codec.mime)) {
            "${encoder.name} was listed as a video encoder"
        }

    private fun capabilitiesOf(info: MediaCodecInfo, type: String) =
        VideoEncoderCapabilities.of(info.getCapabilitiesForType(type))

    private fun describe(info: MediaCodecInfo, codec: VideoCodec): AvailableEncoder? {
        val type = info.supportedTypes.firstOrNull { it.equals(codec.mime, ignoreCase = true) } ?: return null
        val capabilities = capabilitiesOf(info, type) ?: return null
        val video = capabilities.video
        val inputs = EncoderInput.entries.filterTo(mutableSetOf()) { it.colorFormat in capabilities.codec.colorFormats }
        if (inputs.isEmpty()) return null
        return AvailableEncoder(
            name = info.name,
            codec = codec,
            hardware = info.isHardwareAccelerated,
            alignment = FrameAlignment(video.widthAlignment, video.heightAlignment),
            bitrateRange = BitRate(video.bitrateRange.lower.toLong().coerceAtLeast(1))..
                BitRate(video.bitrateRange.upper.toLong()),
            profiles = capabilities.codec.profileLevels.mapTo(mutableSetOf()) { CodecProfile(codec, it.profile) },
            inputs = inputs,
        )
    }

    companion object {
        private const val DOCUMENT = "unusableEncoders"

        suspend fun load(documents: BuildDocuments): DeviceEncoders =
            load(BuildDocumentMemory(documents, DOCUMENT, EncoderCombination.serializer()))

        suspend fun load(memory: DeviceMemory<EncoderCombination>): DeviceEncoders {
            val codecs = withContext(Dispatchers.IO) {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder && !it.isAlias }
            }
            return DeviceEncoders(codecs, UnusableEncoders.load(memory))
        }
    }
}

private val ProfileChoice.chosen: EncoderProfile?
    get() = when (this) {
        ProfileChoice.Default -> null
        is ProfileChoice.Specific -> profile
    }

internal fun combination(
    encoder: AvailableEncoder,
    profile: EncoderProfile?,
    shortSide: ShortSide,
    input: EncoderInput,
) = EncoderCombination(encoder.name, encoder.codec, profile?.value, shortSide, input)
