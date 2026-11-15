// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.speed

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.document.ChangesRate
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.plan.RateChange
import org.halogenos.apps.folio.edit.video.Rate

@Serializable
data class SpeedState(@Required val rate: Rate = Rate.NORMAL, @Required val keepsPitch: Boolean = true) :
    ModuleState {
    init {
        require(rate != Rate.NORMAL || keepsPitch) { "The normal rate keeps the pitch" }
    }

    companion object {
        fun of(rate: Rate, keepsPitch: Boolean) = SpeedState(rate, keepsPitch || rate == Rate.NORMAL)
    }
}

object SpeedModule : EditModule<SpeedState>, ChangesRate {
    override val id = ModuleId("speed.rate")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<SpeedState>()
    override val default = SpeedState()

    override fun contribute(state: SpeedState, scope: EditScope, context: PlanContext): List<PlanPart> = emptyList()

    override fun rateChange(states: ModuleStates, part: EditScope.Part): RateChange =
        states.effective(this, part).let { RateChange(it.rate, it.keepsPitch) }
}
