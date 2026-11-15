// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaFormat
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.output.AvailableEncoder
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.codec.CodecProfile
import org.halogenos.apps.folio.media.codec.mime
import org.halogenos.apps.folio.media.codec.writeColor
import org.halogenos.apps.folio.media.decode.hdrStaticInfo
import org.halogenos.apps.folio.media.decode.intOrNull
import org.halogenos.apps.folio.media.decode.videoFormat

private const val KEYFRAME_INTERVAL_SECONDS = 1
private const val PRESENTATION_ORDER_ONLY = 0
private const val BEST_EFFORT_PRIORITY = 1

class EncoderRequest(
    val content: MediaFormat,
    val codec: VideoCodec,
    val bitrate: BitRate,
    val frame: PixelSize,
    val frames: Int,
    val duration: MediaDuration,
    val input: EncoderInput,
) {
    init {
        require(frames > 0 && !duration.isZero) { "An encode writes frames over a duration" }
    }

    internal val frameRateHint: Float get() = (frames / duration.inSeconds).toFloat()
}

class EncoderCandidate internal constructor(
    val encoder: AvailableEncoder,
    val profile: CodecProfile?,
    val input: EncoderInput,
    internal val format: MediaFormat,
    internal val combination: EncoderCombination,
)

private class Configuration(
    val encoder: AvailableEncoder,
    val capabilities: VideoEncoderCapabilities,
    val format: MediaFormat,
    val profile: CodecProfile?,
)

fun DeviceEncoders.candidates(request: EncoderRequest, encoders: List<AvailableEncoder>): List<EncoderCandidate> {
    val content = request.content.videoFormat()
    val base = requestedFormat(request, content)
    val configurations = encoders.filter { it.codec == request.codec }.flatMap { encoder ->
        val capabilities = capabilities(encoder)
        val requested = base.withBitrateOf(capabilities, request.bitrate)
        val requestedProfile = requested.intOrNull(MediaFormat.KEY_PROFILE)?.let { CodecProfile(request.codec, it) }
        (listOf(requestedProfile) + alternatives(content, request.codec, encoder.profiles)).distinct().map { profile ->
            Configuration(encoder, capabilities, requested.withProfile(profile), profile)
        }
    }
    val (advertised, unadvertised) = configurations.partition { it.capabilities.codec.isFormatSupported(it.format) }
    val accepted = unadvertised.filter { it.capabilities.codec.isFormatSupported(it.format.withoutFrameRate()) }
    val shortSide = ShortSide.of(request.frame)
    return (advertised + accepted).map {
        val combination = combination(it.encoder, it.profile, shortSide, request.input)
        EncoderCandidate(it.encoder, it.profile, request.input, it.format, combination)
    }.filter { isUsable(it.combination) }
}

private fun alternatives(content: TrackFormat.Video, codec: VideoCodec, advertised: Set<EncoderProfile>) =
    when {
        codec == VideoCodec.AVC && content.layout == DecodedLayout.SDR_EIGHT_BIT_420 -> ProfileDepth.EIGHT_BIT_420
        content.hdr -> ProfileDepth.TEN_BIT_420
        else -> null
    }?.let { depth -> advertised.filterIsInstance<CodecProfile>().filter { it.depth == depth } }.orEmpty()

private fun requestedFormat(request: EncoderRequest, content: TrackFormat.Video): MediaFormat =
    MediaFormat.createVideoFormat(request.codec.mime, request.frame.width, request.frame.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, request.input.colorFormat)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEYFRAME_INTERVAL_SECONDS)
        setInteger(MediaFormat.KEY_MAX_B_FRAMES, PRESENTATION_ORDER_ONLY)
        setInteger(MediaFormat.KEY_PRIORITY, BEST_EFFORT_PRIORITY)
        setFloat(MediaFormat.KEY_FRAME_RATE, request.frameRateHint)
        writeColor(content.color)
        if (content.pixelAspect != PixelAspect.SQUARE) {
            setInteger(MediaFormat.KEY_PIXEL_ASPECT_RATIO_WIDTH, content.pixelAspect.width)
            setInteger(MediaFormat.KEY_PIXEL_ASPECT_RATIO_HEIGHT, content.pixelAspect.height)
        }
        request.content.hdrStaticInfo?.let { setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, it) }
        sourceProfile(request, content)?.let { setInteger(MediaFormat.KEY_PROFILE, it.value) }
    }

private fun sourceProfile(request: EncoderRequest, content: TrackFormat.Video): CodecProfile? {
    val kept = request.content.intOrNull(MediaFormat.KEY_PROFILE).takeIf { content.codec == request.codec }
    return when {
        kept != null -> CodecProfile(request.codec, kept)
        content.hdr -> requireNotNull(CodecProfile.preferred(request.codec, ProfileDepth.TEN_BIT_420)) {
            "${request.codec} has no profile that carries HDR"
        }
        else -> null
    }
}

private fun MediaFormat.withBitrateOf(capabilities: VideoEncoderCapabilities, bitrate: BitRate): MediaFormat =
    MediaFormat(this).apply {
        val range = capabilities.video.bitrateRange
        val clamped = bitrate.bitsPerSecond.coerceIn(range.lower.toLong(), range.upper.toLong())
        setInteger(MediaFormat.KEY_BIT_RATE, Math.toIntExact(clamped))
        if (capabilities.encoder.isBitrateModeSupported(EncoderCapabilities.BITRATE_MODE_VBR)) {
            setInteger(MediaFormat.KEY_BITRATE_MODE, EncoderCapabilities.BITRATE_MODE_VBR)
        }
    }

private fun MediaFormat.withProfile(profile: CodecProfile?): MediaFormat =
    MediaFormat(this).apply {
        if (profile == null) removeKey(MediaFormat.KEY_PROFILE) else setInteger(MediaFormat.KEY_PROFILE, profile.value)
    }

private fun MediaFormat.withoutFrameRate(): MediaFormat =
    MediaFormat(this).apply { removeKey(MediaFormat.KEY_FRAME_RATE) }
