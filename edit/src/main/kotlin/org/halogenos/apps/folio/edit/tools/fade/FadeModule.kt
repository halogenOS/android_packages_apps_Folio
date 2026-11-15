// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.fade

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.FadedPart
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.video.Fades

enum class FadeEnd {
    IN,
    OUT,
}

@Serializable
data class FadeState(@Required val fades: Fades = Fades()) : ModuleState {
    init {
        require(fades.fadeIn <= LONGEST && fades.fadeOut <= LONGEST) {
            "A video fade lasts up to ${LONGEST.inSeconds} s"
        }
    }

    operator fun get(end: FadeEnd): MediaDuration =
        when (end) {
            FadeEnd.IN -> fades.fadeIn
            FadeEnd.OUT -> fades.fadeOut
        }

    fun with(end: FadeEnd, length: MediaDuration): FadeState =
        when (end) {
            FadeEnd.IN -> FadeState(fades.copy(fadeIn = length))
            FadeEnd.OUT -> FadeState(fades.copy(fadeOut = length))
        }

    companion object {
        val LONGEST = MediaDuration.ofSeconds(3)
    }
}

object FadeModule : EditModule<FadeState> {
    override val id = ModuleId("fade")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<FadeState>()
    override val default = FadeState()

    override fun contribute(state: FadeState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOf(VideoFade(context.timeline.whole, state.fades))
}

data class VideoFade(override val range: ResultInterval, override val fades: Fades) : FadedPart {
    override fun shown(fades: Fades): List<PlanPart> = listOfNotNull(TonePass(fades = fades).takeIf { fades.any })
}
