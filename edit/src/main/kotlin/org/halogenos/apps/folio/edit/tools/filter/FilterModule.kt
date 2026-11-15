// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.filter

import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.TonePass

object FilterModule : EditModule<FilterState> {
    override val id = ModuleId("filter")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<FilterState>()
    override val default = FilterState()

    override fun contribute(state: FilterState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(TonePass(filter = state).takeIf { state.renders })
}
