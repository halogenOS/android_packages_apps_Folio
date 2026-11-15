// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.PcmEncoding
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.toPcm16

val mono = ChannelCount(1)

fun monoAt(hertz: Int) = PcmFormat(SampleRate(hertz), mono)

fun pcm16At(hertz: Int) = DecodedPcmFormat(monoAt(hertz), PcmEncoding.SIGNED_16)

val plainOriginal = AudioGraphSpec(original = OriginalLane(emptyList()), added = null)

fun originalWith(vararg processors: AudioProcessorSpec) =
    AudioGraphSpec(OriginalLane(processors.toList()), added = null)

val tone = InputRef(ContentUri("content://audio/1"), size = 10, modified = null, name = "Tone", digest = null)

fun addedLane(offset: MediaDuration, trimStart: MediaDuration, trimEnd: MediaDuration, loop: Boolean) = AddedLane(
    input = tone,
    trimStart = trimStart,
    trimEnd = trimEnd,
    offset = ResultTime.START + offset,
    loop = loop,
    processors = emptyList(),
)

fun seconds(value: Double) = MediaDuration(value.toDuration(DurationUnit.SECONDS).inWholeMicroseconds)

fun resultSpan(start: Double, end: Double) =
    ResultInterval(ResultTime.START + seconds(start), ResultTime.START + seconds(end))

fun keptSpans(vararg spans: Pair<Long, Long>) =
    ResultTimeline.of(CutPlan(spans.map { (start, end) -> SourceInterval(SourceTime(start), SourceTime(end)) }))

fun int16(vararg samples: Short): ByteBuffer =
    ByteBuffer.allocate(samples.size * Short.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
        samples.forEachIndexed { index, sample -> putShort(index * Short.SIZE_BYTES, sample) }
    }

fun constantInt16(frames: Int, value: Short) = int16(*ShortArray(frames) { value })

fun block(frames: Int, value: Float) = FloatPcm(mono, frames).apply {
    repeat(frames) { samples.put(it, value) }
    this.frames = frames
}

fun List<ResultPcm>.samples(): FloatArray = flatMap { it.samples.asList() }.toFloatArray()

fun List<ResultPcm>.int16Samples(): ShortArray = samples().map { it.toPcm16() }.toShortArray()

fun List<ResultPcm>.contiguousFrom(first: Long): Boolean =
    firstOrNull()?.start?.value.let { it == null || it == first } &&
        zipWithNext().all { (earlier, later) -> earlier.end == later.start }

class CollectedGraph(spec: AudioGraphSpec, formats: LaneFormats, first: Long = 0) : AutoCloseable {
    val output = mutableListOf<ResultPcm>()
    val graph = CoordinatedAudioGraph(AudioGraph(spec, formats, FrameCount(first))) { output += it }

    override fun close() = graph.close()
}
