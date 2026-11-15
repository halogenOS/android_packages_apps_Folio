// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.codec.isPermanentCodecFailure
import org.halogenos.apps.folio.media.decode.plan.CandidateTrial

class NoUsableDecoder : DecodeFailure.CodecUnavailable(
    "No decoder can read the source video format",
    cause = null,
    FailureClass.UNSUPPORTED_CONTENT,
)

class DecoderProbe(val format: MediaFormat, val decoder: DeviceDecoder)

private suspend fun <T> ProbeOutput.withOutput(use: suspend (DecoderOutput) -> T): T = when (this) {
    ProbeOutput.PLANE -> use(DecoderOutput.Images)
    ProbeOutput.SURFACE -> {
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        try {
            use(DecoderOutput.Rendered(surface))
        } finally {
            surface.release()
            texture.release()
        }
    }
}

suspend fun <T> CodecBudget.decoding(
    context: Context,
    source: Uri,
    track: FileTrack,
    output: DecoderOutput,
    candidate: DeviceDecoder? = null,
    inputEnd: SourceTime? = null,
    block: suspend OutputFrameDecoder.() -> T,
): T {
    val opened = withContext(Dispatchers.IO) { VideoTrack.open(context, source) { track.index } }
    val decoder = OutputFrameDecoder.open(
        opened,
        budget = this,
        CodecPriority.EXPORT,
        output,
        configuration = track.decoderInput,
        candidate = candidate,
        inputEnd = inputEnd,
    )
    return decoder.use { it.block() }
}

suspend fun OutputFrameDecoder.firstFrameFormat(source: MediaFormat, show: Boolean = false): MediaFormat {
    val frame = next { true } ?: throw DecodeFailure.EndedBeforeFrame()
    try {
        val decoded = outputFormat(frame).visible()
        source.checkDecodedContent(decoded)
        return source.withDecodedContent(decoded)
    } finally {
        if (show) render(frame) else drop(frame)
    }
}

suspend fun CodecBudget.probeDecoder(
    context: Context,
    source: Uri,
    track: FileTrack,
    mode: ProbeOutput,
): DecoderProbe {
    val trial = CandidateTrial(decoderCandidates(track), ::rejectsCandidate, ::NoUsableDecoder)
    return mode.withOutput { output ->
        trial.firstUsable { candidate ->
            decoding(context, source, track, output, candidate) {
                DecoderProbe(firstFrameFormat(track.format, show = output is DecoderOutput.Rendered), candidate)
            }
        }
    }
}

private suspend fun decoderCandidates(track: FileTrack): List<DeviceDecoder> = withContext(Dispatchers.IO) {
    val preferred = DeviceFrameCodecs.decoderFor(track.decoderInput)
    val listed = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { info -> !info.isEncoder && !info.isAlias }
        .mapNotNull { info ->
            val type = info.supportedTypes.firstOrNull { it.equals(track.mime, ignoreCase = true) }
            type?.let { DeviceDecoder(info.name, info.getCapabilitiesForType(it).maxSupportedInstances) }
        }
    (listOfNotNull(preferred) + listed).distinctBy(DeviceDecoder::name)
}

private fun rejectsCandidate(failure: Exception): Boolean = when (failure) {
    is DecodeFailure.Refused -> true
    is DecodeFailure.CodecFailed -> failure.cause?.isPermanentCodecFailure == true
    else -> false
}
