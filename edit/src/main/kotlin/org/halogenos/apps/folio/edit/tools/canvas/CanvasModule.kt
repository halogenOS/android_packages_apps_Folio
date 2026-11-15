// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.canvas

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSlot
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart

@Serializable
enum class CanvasAspect(val ratio: AspectRatio?) {
    @SerialName("original")
    ORIGINAL(null),

    @SerialName("9:16")
    PORTRAIT_9_16(AspectRatio(9, 16)),

    @SerialName("16:9")
    LANDSCAPE_16_9(AspectRatio(16, 9)),

    @SerialName("1:1")
    SQUARE(AspectRatio.SQUARE),

    @SerialName("4:5")
    PORTRAIT_4_5(AspectRatio(4, 5)),

    @SerialName("3:4")
    PORTRAIT_3_4(AspectRatio(3, 4)),

    @SerialName("4:3")
    LANDSCAPE_4_3(AspectRatio(4, 3)),

    @SerialName("21:9")
    WIDESCREEN_21_9(AspectRatio(21, 9)),
}

@Serializable
data class CanvasState(
    @Required val aspect: CanvasAspect = CanvasAspect.ORIGINAL,
    @Required val mode: CanvasMode = CanvasMode.FIT,
    @Required val background: CanvasBackground = CanvasBackground.Solid(Argb.BLACK),
    @Required val placement: CanvasPlacement = CanvasPlacement.CENTERED,
) : ModuleState {
    fun spec(): CanvasSpec? = aspect.ratio?.let { CanvasSpec(it, mode, background, placement) }

    fun withAspect(aspect: CanvasAspect): CanvasState =
        if (aspect.ratio == null) CanvasState() else copy(aspect = aspect, placement = CanvasPlacement.CENTERED)

    fun withPlacement(placement: CanvasPlacement): CanvasState = copy(placement = placement)

    fun resetPosition(): CanvasState = copy(placement = CanvasPlacement.CENTERED)
}

object CanvasModule : EditModule<CanvasState> {
    override val id = ModuleId("canvas")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of<CanvasState>()
    override val default = CanvasState()
    override val fills = setOf(CanvasSlot)

    override fun contribute(state: CanvasState, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(state.spec())
}
