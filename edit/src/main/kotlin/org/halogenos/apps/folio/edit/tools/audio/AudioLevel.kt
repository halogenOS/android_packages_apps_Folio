// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.audio

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.FadedPart
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.plan.gained
import org.halogenos.apps.folio.edit.plan.gainedUntil
import org.halogenos.apps.folio.edit.video.Fades

@Serializable
data class AudioLevel(@Required val volume: Gain = Gain.UNITY, @Required val fades: Fades = Fades()) {
    init {
        require(volume <= LOUDEST) { "A volume reaches up to ${LOUDEST.perMille} per mille" }
    }

    companion object {
        val LOUDEST = Gain(2_000)
    }
}

data class LevelOver(override val range: ResultInterval, val gain: Gain, override val fades: Fades) : FadedPart {
    override fun shown(fades: Fades): List<PlanPart> = levelRamps(range, gain, fades)
}

internal fun levelRamps(range: ResultInterval, gain: Gain, fades: Fades): List<AudioProcessorSpec> {
    val steady = range.gained(GainRamp.steady(gain))
    if (gain.silent) return listOfNotNull(steady)
    return listOfNotNull(
        steady,
        range.start.gainedUntil(range.start + fades.fadeIn, GainRamp.FADE_IN),
        (range.end - fades.fadeOut).gainedUntil(range.end, GainRamp.FADE_OUT),
    )
}
