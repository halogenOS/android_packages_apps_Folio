// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux

import android.content.Context
import android.net.Uri
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.DecoderOutput
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.FrameDigest
import org.halogenos.apps.folio.media.decode.decoding
import org.halogenos.apps.folio.media.decode.digestOf
import org.halogenos.apps.folio.media.remux.timing.RemuxProofSpan

class RemuxSpanProof(
    private val context: Context,
    private val source: Uri,
    private val track: FileTrack,
    private val budget: CodecBudget,
) {
    private var decoded = 0L

    suspend fun prove(spans: List<RemuxProofSpan>, progress: StageProgress) {
        for (span in spans) {
            val fresh = decode(span.startUs, span, progress)
            val withContext = decode(span.contextStartUs, span, progress)
            val same = fresh.keys == withContext.keys &&
                fresh.all { (time, digest) -> digest matches withContext.getValue(time) }
            if (!same) throw RemuxFailure(RemuxDeviation.SPAN_NEEDS_CONTEXT)
        }
    }

    private suspend fun decode(startUs: Long, span: RemuxProofSpan, progress: StageProgress): Map<Long, FrameDigest> {
        val expected = span.expectedTimesUs.toSet()
        val digests = mutableMapOf<Long, FrameDigest>()
        budget.decoding(context, source, track, DecoderOutput.Images, inputEnd = SourceTime(span.inputEndUs)) {
            if (!seekToSync(startUs)) throw RemuxFailure(RemuxDeviation.PROOF_START_UNREADABLE)
            while (digests.size < expected.size) {
                val frame = next { true } ?: break
                if (frame.presentationUs in expected) {
                    digests[frame.presentationUs] = digestOf(frame)
                    progress.reach(++decoded)
                } else {
                    drop(frame)
                }
            }
        }
        if (digests.keys != expected) throw RemuxFailure(RemuxDeviation.PROOF_OMITTED_FRAME)
        return digests
    }
}
