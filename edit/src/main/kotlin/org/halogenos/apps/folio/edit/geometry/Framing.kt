// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import org.halogenos.apps.folio.edit.plan.ExclusiveSlot
import org.halogenos.apps.folio.edit.plan.PlanPart

data class Framing(val operations: List<GeometryOp> = emptyList(), val canvas: CanvasSpec? = null)

interface FramingEdit : PlanPart {
    fun applyTo(framing: Framing): Framing
}

data object CanvasSlot : ExclusiveSlot
