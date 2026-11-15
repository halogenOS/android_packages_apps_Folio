// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.ExportEstimate
import org.halogenos.apps.folio.engine.export.plan.ExportPlanner
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.SourceContainer

object ExportTimeEstimate {
    fun of(
        request: RenderRequest,
        facts: SourceFacts,
        container: SourceContainer,
        measuredCosts: (ExportWorkload) -> ExportStageCosts?,
    ): Duration? {
        val estimate = ExportEstimate.of(request, facts, container)
        val costs = plannedWorkload(request, facts, estimate.route)?.let(measuredCosts) ?: return null
        return ExportStageTotals.of(request.plan, facts, estimate).estimated(costs)
    }

    private fun plannedWorkload(request: RenderRequest, facts: SourceFacts, route: ExportRoute): ExportWorkload? {
        val side = ShortSide.of(request.plan.video.geometry.frame)
        return when (route) {
            ExportRoute.COPY -> ExportWorkload.Copied(side)
            ExportRoute.REMUX -> ExportWorkload.Remuxed(side)
            ExportRoute.ENCODE -> if (request.container.keepsVideo) {
                val transport = ExportPlanner.transport(request.plan, facts.video)
                ExportWorkload.Encoded(transport, request.output.encoder.name, side)
            } else {
                null
            }
        }
    }
}
