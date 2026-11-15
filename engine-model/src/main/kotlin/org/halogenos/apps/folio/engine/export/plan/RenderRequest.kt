// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.SourceIdentity

typealias ExportPlan = RenderPlan<PlanTarget.Export>

data class RenderRequest(
    val source: SourceIdentity,
    val plan: ExportPlan,
    val kind: RenderedKind,
) {
    val output: ResolvedOutput get() = plan.target.output

    val container: ResultContainer get() = kind.container

    fun withLoudness(loudness: Loudness): RenderRequest {
        val audio = plan.audio ?: return this
        val master = audio.master.map { if (it is AudioProcessorSpec.Normalize) it.copy(loudness) else it }
        return copy(plan = plan.copy(audio = audio.copy(master = master)))
    }
}

val RenderPlan<*>.measuresLoudness: Boolean
    get() = audio?.master.orEmpty().any { it is AudioProcessorSpec.Normalize && it.loudness == Loudness.Pending }
