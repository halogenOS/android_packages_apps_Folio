// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.FloatBuffer
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.amplitude
import org.halogenos.apps.folio.edit.plan.amplitudeAt
import org.halogenos.apps.folio.media.audio.nearestFrame

internal class GainCurve private constructor(private val ramps: List<FrameRamp>, private val scale: Float) {
    val unity: Boolean get() = ramps.isEmpty() && scale == 1f

    fun gainAt(frame: Long): Float = ramps.fold(scale) { gain, ramp -> gain * ramp.gainAt(frame) }

    fun scale(source: FloatBuffer, target: FloatBuffer, frames: Int, channels: Int, firstFrame: Long) {
        for (frame in 0 until frames) {
            val gain = gainAt(firstFrame + frame)
            for (sample in frame * channels until (frame + 1) * channels) target.put(sample, source.get(sample) * gain)
        }
    }

    companion object {
        fun of(processors: List<AudioProcessorSpec>, rate: SampleRate): GainCurve = GainCurve(
            ramps = processors.filterIsInstance<AudioProcessorSpec.Ramp>().map { FrameRamp.of(it, rate) },
            scale = processors.filterIsInstance<AudioProcessorSpec.Normalize>()
                .fold(1f) { gain, normalize -> gain * normalize.loudness.amplitude },
        )
    }
}

private class FrameRamp(
    private val start: Long,
    private val end: Long,
    private val ramp: GainRamp,
    private val excluded: List<LongRange>,
) {
    fun gainAt(frame: Long): Float {
        if (frame < start || frame >= end || excluded.any { frame in it }) return 1f
        return ramp.amplitudeAt((frame - start).toDouble() / (end - start))
    }

    companion object {
        fun of(spec: AudioProcessorSpec.Ramp, rate: SampleRate) = FrameRamp(
            start = rate.nearestFrame(spec.span.start.us),
            end = rate.nearestFrame(spec.span.end.us),
            ramp = spec.ramp,
            excluded = spec.excluded.map { rate.nearestFrame(it.start.us) until rate.nearestFrame(it.end.us) },
        )
    }
}
