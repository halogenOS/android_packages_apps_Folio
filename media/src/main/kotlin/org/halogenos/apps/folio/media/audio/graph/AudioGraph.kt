// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.util.EnumMap
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.AudioMixer
import org.halogenos.apps.folio.dsp.audio.AudioStage
import org.halogenos.apps.folio.dsp.audio.ChannelLayout
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.LaneCount
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.androidChannelMask

class AudioGraph(spec: AudioGraphSpec, private val formats: LaneFormats, val first: FrameCount) : AutoCloseable {
    val output: PcmFormat = formats.output

    val lanes: Set<GraphLane> = spec.lanes

    val start: ResultTime = output.timeOf(first)

    private val stretches = spec.stretches
    private val gains = EnumMap<GraphLane, GainStep>(GraphLane::class.java)
    private val chains = EnumMap<GraphLane, List<PcmStep>>(GraphLane::class.java)
    private val mixer: AudioMixer?
    private val mixed = FloatPcm(output.channels, output.rate.blockFrames)
    private val master = GainStep(GainCurve.of(spec.master, output.rate), output.channels, first)
    private var next = first.value

    init {
        require(GraphLane.entries.all { (it in lanes) == (formats[it] != null) }) {
            "The audio graph knows the format of every lane it mixes, and only of those"
        }
        lanes.forEach { lane ->
            val gain = GainStep(GainCurve.of(lane.processorsIn(spec).orEmpty(), output.rate), output.channels, first)
            gains[lane] = gain
            chains[lane] = conversionsOf(lane) + gain
        }
        mixer = if (lanes.size > 1) {
            AudioMixer(LaneCount(GraphLane.entries.size), GraphLane.ORIGINAL.mixerLane, output.rate, output.channels)
        } else {
            null
        }
        duck(spec)
    }

    fun formatOf(lane: GraphLane): PcmFormat = checkNotNull(formats[lane]) { "The audio graph mixes no $lane lane" }

    fun firstFrameOf(lane: GraphLane): FrameCount = formatOf(lane).frameNearest(start)

    fun process(lane: GraphLane, block: FloatPcm): List<ResultPcm> =
        emitting { out -> chainOf(lane).pushThrough(block, { mix(lane, it, out) }) }

    fun finishLane(lane: GraphLane): List<ResultPcm> = emitting { out ->
        chainOf(lane).finishThrough { mix(lane, it, out) }
        mixer?.endLane(lane.mixerLane, mixed) { toMaster(it, out) }
    }

    fun finish(): List<ResultPcm> = emitting { out -> mixer?.finish(mixed) { toMaster(it, out) } }

    fun update(spec: AudioGraphSpec) {
        require(spec.lanes == lanes) { "Adding or removing an audio lane needs a new graph" }
        require(spec.stretches == stretches) { "Changing the speed of the audio needs a new graph" }
        gains.forEach { (lane, gain) -> gain.curve = GainCurve.of(lane.processorsIn(spec).orEmpty(), output.rate) }
        master.curve = GainCurve.of(spec.master, output.rate)
        duck(spec)
    }

    override fun close() {
        try {
            chains.values.flatten().forEach(PcmStep::close)
        } finally {
            mixer?.close()
        }
    }

    private fun chainOf(lane: GraphLane): List<PcmStep> =
        checkNotNull(chains[lane]) { "The audio graph mixes no $lane lane" }

    private fun conversionsOf(lane: GraphLane): List<PcmStep> {
        val input = formatOf(lane)
        val resample = if (input.rate == output.rate) {
            null
        } else {
            val stage = AudioStage.resampler(
                from = input.rate,
                to = output.rate,
                channels = input.channels,
                startFrame = firstFrameOf(lane),
            )
            StageStep(stage, output.rate.blockFrames)
        }
        val sameLayout = input.channels == output.channels && input.channelMask == output.channelMask
        val map = if (sameLayout) null else ChannelMapStep(input.layout, output.layout)
        return listOfNotNull(resample, map)
    }

    private fun duck(spec: AudioGraphSpec) {
        val mixer = mixer ?: return
        val strength = spec.ducking
        if (strength == null) {
            mixer.stopDucking(GraphLane.ADDED.mixerLane)
        } else {
            mixer.duck(GraphLane.ADDED.mixerLane, strength)
        }
    }

    private fun mix(lane: GraphLane, pcm: FloatPcm, out: MutableList<ResultPcm>) {
        val mixer = mixer
        if (mixer == null) {
            toMaster(pcm, out)
        } else {
            mixer.process(lane.mixerLane, pcm, mixed) { toMaster(it, out) }
        }
    }

    private fun toMaster(pcm: FloatPcm, out: MutableList<ResultPcm>) = master.process(pcm) { gained ->
        out += gained.toResultPcm(FrameCount(next))
        next += gained.frames
    }

    private inline fun emitting(work: (MutableList<ResultPcm>) -> Unit): List<ResultPcm> =
        mutableListOf<ResultPcm>().also(work)
}

private val PcmFormat.layout: ChannelLayout get() = ChannelLayout.of(channels, androidChannelMask)
