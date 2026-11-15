// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.dsp.audio.AudioStage
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.TimelineSpan
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.firstFrameAt

internal class SpeedPlacement(
    private val timeline: ResultTimeline,
    private val format: DecodedPcmFormat,
    stretches: List<AudioProcessorSpec.Stretch>,
    private val feed: LaneFeed,
    private val silence: TerminalSilence,
) : LanePlacement {
    private class Placement(val span: TimelineSpan, val keepsPitch: Boolean)

    private class Piece(val placement: Int, val first: Int, val sourceFirst: Long, val frames: Int)

    private val rate = format.pcm.rate
    private val channels = format.pcm.channels
    private val input = FloatPcm(channels, rate.blockFrames)
    private val placements = timeline.spans.flatMap { span -> placementsOf(span, stretches) }
    private var current: SpanRun

    init {
        val start = format.pcm.timeOf(FrameCount(feed.first))
        current = SpanRun(placements.indexOfFirst { start < it.span.resultEnd }.coerceAtLeast(0), start)
    }

    override suspend fun append(buffer: ByteBuffer, window: SourceWindow) {
        for (piece in piecesOf(window)) {
            while (current.index < piece.placement) {
                current.finish(padToEnd = true)
                current = SpanRun(current.index + 1, ResultTime.START)
            }
            appendPiece(buffer, window.offset, piece)
        }
    }

    override fun resume() = Unit

    override suspend fun finish() {
        val pads = silence.padsAfter(feed.emitted)
        current.finish(padToEnd = pads)
        if (pads) feed.silenceUntil(rate.firstFrameAt(timeline.duration.us))
    }

    override fun close() = current.close()

    private fun piecesOf(window: SourceWindow): List<Piece> = buildList {
        for (index in current.index until placements.size) {
            val source = placements[index].span.source
            val first = rate.firstFrameAt(source.start.us - window.timeUs).coerceAtMost(window.frames.toLong())
            val end = rate.firstFrameAt(source.end.us - window.timeUs).coerceAtMost(window.frames.toLong())
            if (end <= first) continue
            val sourceFirst = if (window.timeUs <= source.start.us) {
                0L
            } else {
                rate.firstFrameAt(window.timeUs - source.start.us) + first
            }
            add(Piece(index, first.toInt(), sourceFirst, (end - first).toInt()))
        }
    }

    private suspend fun appendPiece(buffer: ByteBuffer, offset: Int, piece: Piece) {
        if (piece.sourceFirst > current.nextSource) current.appendSilence(piece.sourceFirst - current.nextSource)
        val first = maxOf(piece.sourceFirst, current.nextSource)
        val end = piece.sourceFirst + piece.frames
        if (end <= first) return
        val bufferFirst = Math.toIntExact(piece.first + (first - piece.sourceFirst))
        var done = 0
        val frames = Math.toIntExact(end - first)
        while (done < frames) {
            val count = minOf(input.capacity, frames - done)
            format.read(buffer, offset + (bufferFirst + done) * format.bytesPerFrame, count, input)
            current.stretch(input)
            done += count
        }
    }

    private inner class SpanRun(val index: Int, requested: ResultTime) : AutoCloseable {
        private val placement = placements[index]
        private val span = placement.span
        private val inputFrames = rate.firstFrameAt(span.source.duration.us)
        private val outputStart: Long
        private val outputEnd = rate.firstFrameAt(span.resultEnd.us)
        private val output = FloatPcm(channels, rate.blockFrames)
        private val stage: AudioStage
        private val placed = mutableListOf<ResultPcm>()
        private var emitted = 0L

        var nextSource: Long
            private set

        init {
            val spanStart = rate.firstFrameAt(span.resultStart.us)
            val target = if (requested <= span.resultStart) {
                0L
            } else {
                rate.firstFrameAt(timeline.sourceAt(requested).us - span.source.start.us).coerceIn(0, inputFrames)
            }
            val keepsPitch = placement.keepsPitch && span.rate != Rate.NORMAL
            val anchorFrames = rate.firstFrameAt(PITCH_ANCHOR_OF_REPEATABLE_STRETCH_PHASES.us)
            val anchor = if (keepsPitch) target / anchorFrames * anchorFrames else target
            val anchorOutput = ceilDiv(Math.multiplyExact(anchor, Rate.NORMAL.percent.toLong()), span.rate.percent)
                .coerceAtMost(outputEnd - spanStart)
            outputStart = spanStart + anchorOutput
            nextSource = anchor
            val frames = FrameCount(outputEnd - outputStart)
            stage = if (keepsPitch) {
                AudioStage.pitchKeepingStretch(rate, span.rate, channels, frames)
            } else {
                AudioStage.speedChange(span.rate, channels, frames)
            }
        }

        suspend fun stretch(block: FloatPcm) {
            stage.process(block, output, ::place)
            nextSource += block.frames
            flush()
        }

        suspend fun appendSilence(frames: Long) {
            var left = frames
            while (left > 0) {
                val count = minOf(input.capacity.toLong(), left).toInt()
                for (sample in 0 until count * channels.value) input.samples.put(sample, 0f)
                input.frames = count
                stretch(input)
                left -= count
            }
        }

        suspend fun finish(padToEnd: Boolean) {
            if (padToEnd) appendSilence(inputFrames - nextSource)
            stage.finish(output, ::place)
            flush()
            close()
        }

        override fun close() = stage.close()

        private fun place(pcm: FloatPcm) {
            val start = outputStart + emitted
            emitted += pcm.frames
            val clippedStart = maxOf(start, feed.first)
            val clippedEnd = minOf(start + pcm.frames, outputEnd)
            if (clippedEnd <= clippedStart) return
            val skip = Math.toIntExact(clippedStart - start) * channels.value
            val count = Math.toIntExact(clippedEnd - clippedStart) * channels.value
            val samples = FloatArray(count)
            pcm.samples.duplicate().apply { position(skip) }.get(samples)
            placed += ResultPcm(FrameCount(clippedStart), channels, samples)
        }

        private suspend fun flush() {
            placed.forEach { feed.place(it) }
            placed.clear()
        }
    }

    private companion object {
        val PITCH_ANCHOR_OF_REPEATABLE_STRETCH_PHASES = MediaDuration.ofSeconds(2)

        fun ceilDiv(value: Long, divisor: Int): Long = -Math.floorDiv(-value, divisor.toLong())

        fun placementsOf(span: TimelineSpan, stretches: List<AudioProcessorSpec.Stretch>): List<Placement> {
            if (span.rate == Rate.NORMAL) return listOf(Placement(span, keepsPitch = true))
            val covering = stretches.filter { it.span in span.result }.sortedBy { it.span.start }
            require(covering.isNotEmpty() && covering.first().span.start == span.resultStart) {
                "A span at ${span.rate.percent} per cent starts with a stretch"
            }
            require(covering.last().span.end == span.resultEnd) { "A stretch ends with its span" }
            require(covering.zipWithNext().all { (earlier, later) -> earlier.span.end == later.span.start }) {
                "The stretches of a span follow each other"
            }
            require(covering.all { it.rate == span.rate }) { "A stretch plays at the rate of its span" }
            return covering.map { stretch ->
                val source = SourceInterval(span.sourceAt(stretch.span.start), span.sourceAt(stretch.span.end))
                Placement(TimelineSpan(source, stretch.span.start, span.rate), stretch.keepsPitch)
            }
        }
    }
}
