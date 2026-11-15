// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import kotlin.math.abs
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.decode.plan.DECODED_FRAME_TOLERANCE_US

enum class DynamicHdrChange(val message: String) {
    OMITTED("The result omitted dynamic HDR metadata"),
    CHANGED("The result changed dynamic HDR metadata"),
}

class DynamicHdrChanged(val change: DynamicHdrChange) : IllegalStateException(change.message)

class Hdr10PlusCheck(forwarded: Map<Long, ByteArray>, private val checked: StageProgress) {
    private val expected = forwarded.entries.sortedBy { it.key }
    private var matched = 0

    fun frame(presentationUs: Long, format: MediaFormat) {
        checked.reach(presentationUs.coerceAtLeast(0))
        val next = expected.getOrNull(matched) ?: return
        if (presentationUs > next.key + DECODED_FRAME_TOLERANCE_US) throw DynamicHdrChanged(DynamicHdrChange.OMITTED)
        if (abs(presentationUs - next.key) > DECODED_FRAME_TOLERANCE_US) return
        if (format.getByteBuffer(MediaFormat.KEY_HDR10_PLUS_INFO) != ByteBuffer.wrap(next.value)) {
            throw DynamicHdrChanged(DynamicHdrChange.CHANGED)
        }
        matched++
    }

    fun finish() {
        if (matched != expected.size) throw DynamicHdrChanged(DynamicHdrChange.OMITTED)
    }
}

suspend fun CodecBudget.checkDecodedResult(
    context: Context,
    result: Uri,
    track: FileTrack,
    expected: MediaFormat,
    hdr10Plus: Hdr10PlusCheck?,
) = decoding(context, result, track, DecoderOutput.Buffers) {
    val first = next { true } ?: throw DecodeFailure.EndedBeforeFrame()
    expected.checkDecodedContent(outputFormat(first).visible())
    if (hdr10Plus == null) return@decoding drop(first)
    var frame: DecodedFrame? = first
    while (frame != null) {
        try {
            hdr10Plus.frame(frame.presentationUs, outputFormat(frame))
        } finally {
            drop(frame)
        }
        frame = next { true }
    }
    hdr10Plus.finish()
}
