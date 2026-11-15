// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.audio.AudioStage
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.ChannelLayout
import org.halogenos.apps.folio.dsp.audio.ChannelMap
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.firstFrameAt

internal val PCM_BLOCK_AS_LONG_AS_A_VIDEO_FRAME_AT_50_FPS = MediaDuration.ofMilliseconds(20)

internal val SampleRate.blockFrames: Int
    get() = Math.toIntExact(firstFrameAt(PCM_BLOCK_AS_LONG_AS_A_VIDEO_FRAME_AT_50_FPS.us))

internal interface PcmStep : AutoCloseable {
    fun process(input: FloatPcm, next: (FloatPcm) -> Unit)

    fun finish(next: (FloatPcm) -> Unit) = Unit

    override fun close() = Unit
}

internal fun List<PcmStep>.pushThrough(input: FloatPcm, sink: (FloatPcm) -> Unit, from: Int = 0) {
    if (from == size) sink(input) else this[from].process(input) { pushThrough(it, sink, from + 1) }
}

internal fun List<PcmStep>.finishThrough(sink: (FloatPcm) -> Unit) =
    forEachIndexed { index, step -> step.finish { pushThrough(it, sink, index + 1) } }

internal class ScratchPcm(private val channels: ChannelCount) {
    private var block: FloatPcm? = null

    fun holding(frames: Int): FloatPcm =
        block?.takeIf { it.capacity >= frames } ?: FloatPcm(channels, frames).also { block = it }
}

internal class StageStep(private val stage: AudioStage, capacity: Int) : PcmStep {
    private val output = FloatPcm(stage.channels, capacity)

    override fun process(input: FloatPcm, next: (FloatPcm) -> Unit) = stage.process(input, output, next)

    override fun finish(next: (FloatPcm) -> Unit) = stage.finish(output, next)

    override fun close() = stage.close()
}

internal class ChannelMapStep(inputs: ChannelLayout, outputs: ChannelLayout) : PcmStep {
    private val map = ChannelMap(inputs, outputs)
    private val output = ScratchPcm(outputs.channels)

    override fun process(input: FloatPcm, next: (FloatPcm) -> Unit) {
        val target = output.holding(input.frames)
        map.apply(input, target)
        next(target)
    }

    override fun close() = map.close()
}

internal class GainStep(var curve: GainCurve, private val channels: ChannelCount, first: FrameCount) : PcmStep {
    private val output = ScratchPcm(channels)
    private var position = first.value

    override fun process(input: FloatPcm, next: (FloatPcm) -> Unit) {
        val start = position
        position += input.frames
        if (curve.unity) return next(input)
        val target = output.holding(input.frames)
        curve.scale(
            source = input.samples,
            target = target.samples,
            frames = input.frames,
            channels = channels.value,
            firstFrame = start,
        )
        target.frames = input.frames
        next(target)
    }
}

internal fun FloatPcm.toResultPcm(start: FrameCount): ResultPcm =
    ResultPcm(start, channels, FloatArray(frames * channels.value).also { samples.duplicate().get(it) })
