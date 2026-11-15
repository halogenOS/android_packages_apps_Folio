// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.frame

import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart

object FrameModule : EditModule<GeometryState> {
    override val id = ModuleId("frame")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<GeometryState>()
    override val default = GeometryState()

    override fun contribute(state: GeometryState, scope: EditScope, context: PlanContext): List<PlanPart> =
        state.operations
}
