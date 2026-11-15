// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import org.halogenos.apps.folio.core.video.ResultTime

enum class MixedLane(val processors: (AudioGraphSpec) -> List<AudioProcessorSpec>?) {
    ORIGINAL({ it.original?.processors }),
    ADDED({ it.added?.processors }),
}

fun GainRamp.amplitudeAt(progress: Double): Float =
    (start.amplitude + (end.amplitude - start.amplitude) * progress).toFloat()

fun AudioGraphSpec.gainAt(lane: MixedLane, time: ResultTime): Gain {
    val processors = lane.processors(this) ?: return Gain.SILENT
    return Gain.ofAmplitude((processors + master).fold(1f) { gain, processor -> gain * processor.amplitudeAt(time) })
}

private fun AudioProcessorSpec.amplitudeAt(time: ResultTime): Float = when (this) {
    is AudioProcessorSpec.Ramp -> if (time in span && excluded.none { time in it }) {
        ramp.amplitudeAt((time - span.start) / span.duration)
    } else {
        1f
    }
    is AudioProcessorSpec.Normalize -> loudness.amplitude
    is AudioProcessorSpec.Stretch, is AudioProcessorSpec.Duck -> 1f
}
