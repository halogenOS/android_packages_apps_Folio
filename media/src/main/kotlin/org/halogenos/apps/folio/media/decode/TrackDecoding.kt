// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.codec.ReportedColor
import org.halogenos.apps.folio.media.codec.colorRenderedIn
import org.halogenos.apps.folio.media.codec.reportedColor
import org.halogenos.apps.folio.media.decode.plan.CandidateTrial

class DecoderProbe(val format: MediaFormat, val decoder: DeviceDecoder)

internal class FirstFrame(val format: MediaFormat, val color: ReportedColor)

suspend fun <T> CodecBudget.decoding(
    context: Context,
    source: Uri,
    track: FileTrack,
    output: DecoderOutput,
    candidate: DeviceDecoder? = null,
    inputEnd: SourceTime? = null,
    block: suspend OutputFrameDecoder.() -> T,
): T {
    val decoder = openTrackDecoder(context, source, track, CodecPriority.EXPORT, output, candidate, inputEnd)
    return try {
        decoder.block()
    } finally {
        decoder.closeOnIo()
    }
}

private suspend fun CodecBudget.openTrackDecoder(
    context: Context,
    source: Uri,
    track: FileTrack,
    priority: CodecPriority,
    output: DecoderOutput,
    candidate: DeviceDecoder?,
    inputEnd: SourceTime? = null,
): OutputFrameDecoder {
    val opened = openOnIo { VideoTrack.open(context, source) { track.index } }
    return OutputFrameDecoder.open(
        opened,
        budget = this,
        priority,
        output,
        configuration = track.decoderInput,
        candidate = candidate,
        inputEnd = inputEnd,
    )
}

internal suspend fun CodecBudget.firstDecodedFrame(
    context: Context,
    source: Uri,
    track: FileTrack,
    output: ProbeOutput,
    unrendered: DecoderOutput.Unrendered,
    candidate: DeviceDecoder? = null,
): FirstFrame = when (output) {
    ProbeOutput.PLANE -> decoding(context, source, track, unrendered, candidate) {
        val frame = firstFrame()
        val format = outputFormat(frame).visible()
        releaseUnrendered(frame, unrendered)
        FirstFrame(format, format.reportedColor)
    }
    ProbeOutput.SURFACE -> DataSpaceSurface.open(track.format.videoFormat().size).use { rendered ->
        decoding(context, source, track, rendered.output, candidate) {
            val frame = firstFrame()
            val format = outputFormat(frame).visible()
            val dataSpace = rendered.dataSpaceRendered(decoder) { renderLast(frame) }
            FirstFrame(format, format.colorRenderedIn(dataSpace))
        }
    }
}

private suspend fun OutputFrameDecoder.releaseUnrendered(frame: DecodedFrame, output: DecoderOutput.Unrendered) =
    when (output) {
        DecoderOutput.Images -> readImage(frame) {}
        DecoderOutput.Buffers -> drop(frame)
    }

private suspend fun OutputFrameDecoder.firstFrame(): DecodedFrame =
    next { true } ?: throw DecodeFailure.EndedBeforeFrame()

suspend fun CodecBudget.probeDecoder(
    context: Context,
    source: Uri,
    track: FileTrack,
    mode: ProbeOutput,
): DecoderProbe = decoderTrial(track.decoderInput).firstUsable { candidate ->
    val first = firstDecodedFrame(context, source, track, mode, DecoderOutput.Images, candidate)
    track.format.checkDecodedContent(first.format, first.color)
    DecoderProbe(track.format.withDecodedContent(first.format, first.color), candidate)
}

suspend fun CodecBudget.decoderGivingImages(context: Context, source: Uri, track: FileTrack): DeviceDecoder {
    val decoder = whileDecodingImages(context, source, track, CodecPriority.EXPORT) { it.decoder }
    return checkNotNull(decoder) { "No priority outranks an export, so nothing revokes its lease" }
}

suspend fun <R> CodecBudget.whileDecodingImages(
    context: Context,
    source: Uri,
    track: FileTrack,
    priority: CodecPriority,
    triedFirst: DeviceDecoder? = null,
    block: suspend (OutputFrameDecoder) -> R,
): R? {
    val decoder = openGivingImages(context, source, track, priority, triedFirst) ?: return null
    return try {
        decoder.untilRevoked { block(decoder) }
    } finally {
        decoder.closeOnIo()
    }
}

private suspend fun CodecBudget.openGivingImages(
    context: Context,
    source: Uri,
    track: FileTrack,
    priority: CodecPriority,
    triedFirst: DeviceDecoder?,
): OutputFrameDecoder? = decoderTrial(track.decoderInput, triedFirst).firstUsable { candidate ->
    val decoder = openTrackDecoder(context, source, track, priority, DecoderOutput.Images, candidate)
    val probed = decoder.closingOnIoAfterFailure {
        decoder.untilRevoked {
            decoder.readFirstImage()
            decoder.seek(SourceTime.START)
        }
    }
    if (probed == null) decoder.closeOnIo()
    decoder.takeIf { probed != null }
}

private suspend fun OutputFrameDecoder.readFirstImage() = readImage(firstFrame()) {}

internal suspend fun decoderTrial(
    input: MediaFormat,
    triedFirst: DeviceDecoder? = null,
): CandidateTrial<DeviceDecoder> = decoderTrialOf(decoderCandidates(input, triedFirst))

private suspend fun decoderCandidates(input: MediaFormat, triedFirst: DeviceDecoder?): List<DeviceDecoder> =
    withContext(Dispatchers.IO) {
        val mime = checkNotNull(input.getString(MediaFormat.KEY_MIME)) { "The decoder input names no MIME type" }
        val preferred = DeviceFrameCodecs.decoderFor(input)
        val listed = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { info -> !info.isEncoder && !info.isAlias }
            .mapNotNull { info ->
                val type = info.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) }
                type?.let { DeviceDecoder(info.name, info.getCapabilitiesForType(it).maxSupportedInstances) }
            }
        (listOfNotNull(triedFirst, preferred) + listed).distinctBy(DeviceDecoder::name)
    }
