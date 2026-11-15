// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.video.Rate

@Serializable
data class GainRamp(val start: Gain, val end: Gain) {
    val unity: Boolean get() = start == Gain.UNITY && end == Gain.UNITY

    companion object {
        val FADE_IN = GainRamp(Gain.SILENT, Gain.UNITY)
        val FADE_OUT = GainRamp(Gain.UNITY, Gain.SILENT)

        fun steady(gain: Gain) = GainRamp(gain, gain)
    }
}

@Serializable
sealed interface AudioProcessorSpec : PlanPart {
    @Serializable
    data class Ramp(val span: ResultInterval, val ramp: GainRamp, val excluded: List<ResultInterval> = emptyList()) :
        AudioProcessorSpec

    @Serializable
    data class Stretch(val rate: Rate, val keepsPitch: Boolean, val span: ResultInterval) : AudioProcessorSpec

    @Serializable
    data class Normalize(val loudness: Loudness) : AudioProcessorSpec {
        companion object {
            val TARGET_LOUDNESS = Decibels.of(-16)
        }
    }

    @Serializable
    data class Duck(val strength: Gain) : AudioProcessorSpec {
        init {
            require(!strength.silent && strength <= Gain.UNITY) { "A ducking strength lies above silence up to unity" }
        }
    }
}

fun ResultInterval.gained(ramp: GainRamp): AudioProcessorSpec.Ramp? =
    AudioProcessorSpec.Ramp(this, ramp).takeUnless { ramp.unity }

fun ResultTime.gainedUntil(end: ResultTime, ramp: GainRamp): AudioProcessorSpec.Ramp? =
    if (end > this) ResultInterval(this, end).gained(ramp) else null
