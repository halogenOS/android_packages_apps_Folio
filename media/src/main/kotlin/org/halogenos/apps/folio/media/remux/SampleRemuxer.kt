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
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.container.MuxedTrack
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.readingSource
import org.halogenos.apps.folio.media.decode.rejectEncryptedSample
import org.halogenos.apps.folio.media.decode.withExtractor
import org.halogenos.apps.folio.media.remux.timing.RemuxSample
import org.halogenos.apps.folio.media.remux.timing.RemuxTiming

enum class RemuxDeviation(val message: String) {
    NO_SAMPLES("The remux holds no video samples"),
    SOURCE_ENDED("The source ended before a span was copied"),
    SAMPLES_CHANGED("The source samples changed after planning"),
    SYNC_CHANGED("The source sync samples changed after planning"),
    EMPTY_SAMPLE("The source holds an empty video sample"),
    PARTIAL_READ("A video sample could not be read whole"),
    SPAN_OFF_SYNC("A span does not start at its planned sync sample"),
    PROOF_START_UNREADABLE("A proof cannot read its planned first sample"),
    PROOF_OMITTED_FRAME("A proof decode omitted an expected frame"),
    SPAN_NEEDS_CONTEXT("A span does not decode cleanly from its first sample"),
    PROOF_FRAMES_UNREADABLE("No decoder gives readable images of the frames a proof compares"),
}

class RemuxFailure(val deviation: RemuxDeviation, cause: Exception? = null) : Exception(deviation.message, cause)

class SampleRemuxer(
    private val context: Context,
    private val source: Uri,
    private val track: FileTrack,
    private val timeline: ResultTimeline,
    private val spool: PacketSpool,
) {
    private val expectedBySpan = RemuxTiming.bySpan(timeline, track.samples)

    val sampleCount: Int = expectedBySpan.sumOf { it.size }

    suspend fun remux(copied: StageProgress): MuxedTrack.Video = withContext(Dispatchers.IO) {
        if (sampleCount == 0) throw RemuxFailure(RemuxDeviation.NO_SAMPLES)
        withExtractor(context, source) { extractor ->
            extractor.selectTrack(track.index)
            val reader = SampleCopier(extractor, track.index)
            var done = 0L
            for ((span, expected) in timeline.spans.zip(expectedBySpan)) {
                if (expected.isEmpty()) continue
                reader.seekToStart(span.source)
                for ((index, sample) in expected.withIndex()) {
                    reader.copyUntil(sample, span.source, spool)
                    copied.reach(++done)
                    val more = index < expected.lastIndex
                    if (more && !extractor.advance()) throw RemuxFailure(RemuxDeviation.SOURCE_ENDED)
                }
            }
        }
        MuxedTrack.Video(spool, format = track.format, metadata = track.format, end = timeline.duration)
    }
}

private class SampleCopier(private val extractor: MediaExtractor, private val track: Int) {
    private var buffer = ByteBuffer.allocateDirect(0)

    fun seekToStart(span: SourceInterval) {
        extractor.seekTo(span.start.us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val synced = extractor.sampleTrackIndex == track && extractor.sampleTime == span.start.us &&
            extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
        if (!synced) throw RemuxFailure(RemuxDeviation.SPAN_OFF_SYNC)
    }

    suspend fun copyUntil(sample: RemuxSample, span: SourceInterval, spool: PacketSpool) {
        while (true) {
            currentCoroutineContext().ensureActive()
            if (extractor.sampleTrackIndex != track) throw RemuxFailure(RemuxDeviation.SOURCE_ENDED)
            val timeUs = extractor.sampleTime
            if (timeUs >= span.start.us && timeUs < span.end.us) break
            if (!extractor.advance()) throw RemuxFailure(RemuxDeviation.SOURCE_ENDED)
        }
        if (extractor.sampleTime != sample.source.us) throw RemuxFailure(RemuxDeviation.SAMPLES_CHANGED)
        val sync = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
        if (sync != sample.sync) throw RemuxFailure(RemuxDeviation.SYNC_CHANGED)
        extractor.rejectEncryptedSample()
        spool.append(read(), sample.result.us, keyframe = sync)
    }

    private fun read(): ByteBuffer {
        val size = Math.toIntExact(extractor.sampleSize)
        if (size <= 0) throw RemuxFailure(RemuxDeviation.EMPTY_SAMPLE)
        if (buffer.capacity() < size) buffer = ByteBuffer.allocateDirect(size)
        buffer.clear()
        val read = readingSource { extractor.readSampleData(buffer, 0) }
        if (read != size) throw RemuxFailure(RemuxDeviation.PARTIAL_READ)
        buffer.position(0)
        buffer.limit(size)
        return buffer
    }
}
