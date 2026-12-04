// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaFormat
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.media.decode.RetainedDecoding

interface EncodeEvents {
    fun encoderChosen(transport: EncodeTransport, encoder: String)

    fun operatingRateRetried()

    fun encoderReplaced()

    fun samplesEncoded(count: Int)
}

class VideoTrackJob(
    val content: MediaFormat,
    val output: ResolvedOutput,
    val video: VideoGraphSpec,
    val expected: List<ResultTime>,
    val end: ResultTime,
    val encoders: DeviceEncoders,
    val decoding: RetainedDecoding,
    val staging: TrackStaging,
) {
    init {
        require(expected.isNotEmpty()) { "A video track keeps at least one frame" }
        require(expected.last() < end) { "The retained frames lie before the end of the track" }
    }

    fun candidates(input: EncoderInput, encoded: MediaFormat = content): List<EncoderCandidate> =
        encoders.candidates(
            EncoderRequest(
                content = encoded,
                codec = output.settings.codec,
                bitrate = output.settings.videoBitrate,
                frame = video.geometry.frame,
                frames = expected.size,
                duration = end - ResultTime.START,
                input = input,
            ),
            listOf(output.encoder) + output.alternates,
        )
}

class Hdr10PlusMetadata(bytes: ByteArray) {
    private val bytes = bytes.copyOf()

    fun toByteArray(): ByteArray = bytes.copyOf()

    override fun equals(other: Any?): Boolean = other is Hdr10PlusMetadata && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = bytes.contentHashCode()
}

data class VideoCodecRun(
    val decoder: String,
    val encoder: String,
    val input: EncoderInput,
    val encoded: EncodedVideo,
    val framesByDecodedStrides: Map<YuvStrides, Long> = emptyMap(),
    val hdr10Plus: Map<ResultTime, Hdr10PlusMetadata> = emptyMap(),
) {
    init {
        require(decoder.isNotBlank() && encoder.isNotBlank()) { "A run names its codecs" }
        require(framesByDecodedStrides.values.all { it > 0 }) { "Each stride layout counts copied frames" }
    }
}

fun DeviceEncoders.walk(candidates: List<EncoderCandidate>): EncoderWalk<EncoderCandidate> =
    EncoderWalk(candidates) { candidate, failure -> if (failure.unusable) markUnusable(candidate.combination) }

suspend fun VideoTrackJob.encodeWithFirstUsable(
    walk: EncoderWalk<EncoderCandidate>,
    events: EncodeEvents,
    encoded: MediaFormat = content,
    encode: suspend (EncoderSession) -> VideoCodecRun,
): VideoCodecRun =
    walk.encodeWithFirstUsable(
        start = { EncoderSession.start(it, staging.startOver(), events::operatingRateRetried, events::samplesEncoded) },
        restart = events::encoderReplaced,
    ) { candidate, session ->
        encode(session).also { checkEncoded(encoded, candidate, it.encoded, expected) }
    }
