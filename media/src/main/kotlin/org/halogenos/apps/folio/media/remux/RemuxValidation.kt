// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux

import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.digest.sha256Digest
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.readingSource
import org.halogenos.apps.folio.media.decode.rejectEncryptedSample
import org.halogenos.apps.folio.media.decode.withExtractor
import org.halogenos.apps.folio.media.remux.timing.RemuxProofPlan
import org.halogenos.apps.folio.media.remux.timing.RemuxTiming
import org.halogenos.apps.folio.media.remux.timing.decodedFrames


enum class CopiedSampleChange(val message: String) {
    COUNT("The result changed the count of copied samples"),
    BYTES("The result changed a copied video sample"),
    EMPTY("The result holds an empty compressed sample"),
    PARTIAL("A compressed sample could not be read whole"),
}

class CopiedSampleChanged(val change: CopiedSampleChange) : IllegalStateException(change.message)

class RemuxValidation(
    private val context: Context,
    private val source: Uri,
    private val sourceTrack: FileTrack,
    private val result: Uri,
    private val resultTrack: FileTrack,
    timeline: ResultTimeline,
    private val budget: CodecBudget,
) {
    private val copied = RemuxTiming.bySpan(timeline, sourceTrack.samples).flatten()
    private val resultProof = RemuxProofPlan.writtenResult(timeline, resultTrack.samples)

    val hashUnits: Long = copied.size.toLong()
    val proofUnits: Long = resultProof.decodedFrames

    suspend fun validate(hashes: StageProgress, proof: StageProgress) {
        val copiedTimes = copied.map { it.source.us }
        var matched = 0
        val sourceDigests = digests(source, sourceTrack) { timeUs ->
            (copiedTimes.getOrNull(matched) == timeUs).also { if (it) matched++ }
        }
        if (sourceDigests.size != copied.size) throw RemuxFailure(RemuxDeviation.SAMPLES_CHANGED)
        val resultDigests = digests(result, resultTrack) { true }
        if (sourceDigests.size != resultDigests.size) throw CopiedSampleChanged(CopiedSampleChange.COUNT)
        sourceDigests.zip(resultDigests).forEachIndexed { index, (expected, actual) ->
            if (!expected.contentEquals(actual)) throw CopiedSampleChanged(CopiedSampleChange.BYTES)
            hashes.reach(index + 1L)
        }
        RemuxSpanProof(context, result, resultTrack, budget).prove(resultProof, proof)
    }

    private suspend fun digests(uri: Uri, track: FileTrack, wanted: (Long) -> Boolean): List<ByteArray> =
        withContext(Dispatchers.IO) {
            withExtractor(context, uri) { extractor ->
                extractor.selectTrack(track.index)
                val reader = SampleDigests(extractor, track.samples.maxSampleSize)
                buildList {
                    while (extractor.sampleTrackIndex == track.index) {
                        currentCoroutineContext().ensureActive()
                        if (wanted(extractor.sampleTime)) add(reader.digest())
                        if (!extractor.advance()) break
                    }
                }
            }
        }
}

private class SampleDigests(private val extractor: MediaExtractor, largestSample: Int) {
    private var buffer = ByteBuffer.allocateDirect(largestSample.coerceAtLeast(1))

    fun digest(): ByteArray {
        extractor.rejectEncryptedSample()
        val size = Math.toIntExact(extractor.sampleSize)
        if (size <= 0) throw CopiedSampleChanged(CopiedSampleChange.EMPTY)
        if (buffer.capacity() < size) buffer = ByteBuffer.allocateDirect(size)
        buffer.clear()
        val read = readingSource { extractor.readSampleData(buffer, 0) }
        if (read != size) throw CopiedSampleChanged(CopiedSampleChange.PARTIAL)
        buffer.position(0)
        buffer.limit(size)
        return sha256Digest().run {
            update(buffer)
            digest()
        }
    }
}
