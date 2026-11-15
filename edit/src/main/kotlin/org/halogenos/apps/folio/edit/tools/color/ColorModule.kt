// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.color

import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.DetailPass
import org.halogenos.apps.folio.edit.tone.TonePass

object ColorModule : EditModule<ColorState> {
    override val id = ModuleId("color")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<ColorState>()
    override val default = ColorState()

    override fun contribute(state: ColorState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(DetailPass(state).takeIf { state.details }, TonePass(color = state).takeIf { state.tones })
}

fun VideoDocument.withEstimatedColor(scope: EditScope, estimate: ColorState): VideoDocument =
    with(ColorModule, scope, modules.effective(ColorModule, scope).withEstimate(estimate))
