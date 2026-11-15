// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.Image
import android.media.MediaFormat
import android.net.Uri
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.decode.plan.DecodePlan
import org.halogenos.apps.folio.media.decode.plan.DecodedRole
import org.halogenos.apps.folio.media.decode.plan.RetainedFrameSelection

class DecoderChoice(val images: DeviceDecoder?, val surface: DeviceDecoder?) {
    fun forOutput(output: DecoderOutput): DeviceDecoder? = when (output) {
        is DecoderOutput.Rendered -> surface
        DecoderOutput.Images -> images
        DecoderOutput.Buffers -> null
    }
}

class PlannedDecoding(
    private val context: Context,
    private val source: Uri,
    private val track: FileTrack,
    private val budget: CodecBudget,
    private val timeline: ResultTimeline,
    private val expected: List<ResultTime>,
    private val plan: DecodePlan,
    private val decoders: DecoderChoice,
    private val decoded: StageProgress,
) : RetainedDecoding {
    override val imageDecoder: String? get() = decoders.images?.name

    override val surfaceDecoder: String? get() = decoders.surface?.name

    override suspend fun <T> decode(output: DecoderOutput, block: suspend (RetainedFrames) -> T): T =
        budget.decoding(context, source, track, output, decoders.forOutput(output)) {
            block(SelectedFrames(this, RetainedFrameSelection(timeline, expected, plan), decoded))
        }
}

private class SelectedFrames(
    private val frames: OutputFrameDecoder,
    private val selection: RetainedFrameSelection,
    private val decoded: StageProgress,
) : RetainedFrames {
    private var outputs = 0L
    private var started = false

    override val decoder: String get() = frames.decoder.name

    override suspend fun next(): RetainedFrame? {
        while (!(started && selection.ended(endOfStream = frames.ended))) {
            started = true
            selection.prepare { syncUs -> frames.seekToSync(syncUs) }
            val frame = frames.next { true } ?: continue
            decoded.reach(++outputs)
            when (val role = selection.frame(frame.presentationUs)) {
                is DecodedRole.Retained ->
                    return DecodedRetainedFrame(frames, frame, role.result, frames.outputFormat(frame))
                DecodedRole.Discarded, DecodedRole.Dropped -> frames.drop(frame)
            }
        }
        return null
    }
}

private class DecodedRetainedFrame(
    private val frames: OutputFrameDecoder,
    private val frame: DecodedFrame,
    override val time: ResultTime,
    override val format: MediaFormat,
) : RetainedFrame {
    override val source: SourceTime get() = frame.time

    override suspend fun renderAtTime() = frames.render(frame, atUs = time.us)

    override suspend fun <R> readImage(read: (Image) -> R): R = frames.readImage(frame, read)
}
