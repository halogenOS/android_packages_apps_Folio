// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.edit.plan.Gain

class AudioMixer(lanes: LaneCount, original: MixerLane, sampleRate: SampleRate, val channels: ChannelCount) :
    AutoCloseable {
    init {
        require(original in lanes) { "The original lane ${original.index} lies outside ${lanes.value} lanes" }
    }

    private val handle = NativeHandle(
        AudioNative.createMixer(
            lanes = lanes.value,
            originalLane = original.index,
            sampleRate = sampleRate.hertz,
            channels = channels.value,
        ),
        AudioNative::releaseMixer,
    )

    fun duck(lane: MixerLane, strength: Gain) {
        handle.withObject { AudioNative.duckLane(it, lane.index, strength.perMille) }.checkNativeSuccess()
    }

    fun stopDucking(lane: MixerLane) {
        handle.withObject { AudioNative.stopDucking(it, lane.index) }.checkNativeSuccess()
    }

    fun process(lane: MixerLane, input: FloatPcm, output: FloatPcm, consume: (FloatPcm) -> Unit) {
        require(input.channels == channels) { "The mixer takes $channels channels, got ${input.channels}" }
        handle.withObject { AudioNative.pushLane(it, lane.index, input.bytes, input.frames) }.checkNativeSuccess()
        drain(output, consume)
    }

    fun endLane(lane: MixerLane, output: FloatPcm, consume: (FloatPcm) -> Unit) {
        handle.withObject { AudioNative.endLane(it, lane.index) }.checkNativeSuccess()
        drain(output, consume)
    }

    fun finish(output: FloatPcm, consume: (FloatPcm) -> Unit) {
        handle.withObject { AudioNative.endMixer(it) }.checkNativeSuccess()
        drain(output, consume)
    }

    override fun close() = handle.close()

    private fun drain(output: FloatPcm, consume: (FloatPcm) -> Unit) {
        require(output.channels == channels) { "The mixer writes $channels channels, got ${output.channels}" }
        output.fillRepeatedly({ buffer -> handle.withObject { AudioNative.pullMixer(it, buffer) } }, consume)
    }
}
