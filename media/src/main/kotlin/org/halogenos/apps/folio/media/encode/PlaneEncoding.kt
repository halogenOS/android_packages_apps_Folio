// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.Image
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.gpu.gl.visiblePlanes
import org.halogenos.apps.folio.gpu.yuv420Samples
import org.halogenos.apps.folio.media.decode.DecoderOutput

suspend fun VideoTrackJob.encodePlanes(events: EncodeEvents): VideoCodecRun {
    val size = video.geometry.frame
    return encodeWithFirstUsable(encoders.walk(candidates(EncoderInput.FLEXIBLE_YUV)), events) { session ->
        decoding.decode(DecoderOutput.Images) { frames ->
            val strides = mutableMapOf<YuvStrides, Long>()
            var copied = 0
            while (true) {
                val frame = frames.next() ?: break
                checkSdrPlanes(frame.format)
                session.nextInputImage().use { slot ->
                    frame.readImage { decoded ->
                        strides.merge(decoded.yuvStrides, 1L, Long::plus)
                        slot.queue(copyYuv(decoded, slot.image, size), frame.time)
                    }
                }
                copied++
                if (copied == 1) events.encoderChosen(EncodeTransport.PLANE, session.name)
            }
            session.endInput(end)
            VideoCodecRun(
                frames.decoder,
                session.name,
                session.candidate.input,
                session.drainToEnd(),
                framesByDecodedStrides = strides.toMap(),
            )
        }
    }
}

fun copyYuv(source: Image, target: Image, size: PixelSize): Int {
    source.visiblePlanes(size).zip(target.visiblePlanes(size)).forEach { (read, written) ->
        read.plane.copyTo(written.plane, read.size, read.origin, written.origin)
    }
    return Math.toIntExact(size.yuv420Samples)
}

private val Image.yuvStrides: YuvStrides
    get() = planes.map { PlaneStrides(row = it.rowStride, pixel = it.pixelStride) }
        .let { (y, u, v) -> YuvStrides(y, u, v) }
