// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.media.decode.DecoderOutput

suspend fun VideoTrackJob.encodeFromSurface(events: EncodeEvents): VideoCodecRun =
    encodeWithFirstUsable(encoders.walk(candidates(EncoderInput.SURFACE)), events) { session ->
        events.encoderChosen(EncodeTransport.SURFACE, session.name)
        coroutineScope {
            val drained = async { session.drainToEnd() }
            val surface = checkNotNull(session.surface) { "${session.name} was started without an input surface" }
            decoding.decode(DecoderOutput.Rendered(surface)) { frames ->
                val forwarded = mutableMapOf<ResultTime, Hdr10PlusMetadata>()
                while (true) {
                    val frame = frames.next() ?: break
                    frame.format.hdr10Plus?.let { metadata ->
                        session.forwardHdr10Plus(metadata)
                        forwarded[frame.time] = Hdr10PlusMetadata(metadata)
                    }
                    frame.renderAtTime()
                }
                session.endInput(end)
                VideoCodecRun(
                    frames.decoder,
                    session.name,
                    session.candidate.input,
                    drained.await(),
                    hdr10Plus = forwarded.toMap(),
                )
            }
        }
    }

private val MediaFormat.hdr10Plus: ByteArray?
    get() = getByteBuffer(MediaFormat.KEY_HDR10_PLUS_INFO)?.takeIf { it.hasRemaining() }?.let { info ->
        ByteArray(info.remaining()).also { info.duplicate().get(it) }
    }
