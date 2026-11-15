// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.result

import kotlin.time.Duration
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.edit.output.OutputConditions
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.OutputResolver
import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.ExportEstimate
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.engine.export.progress.ExportCostModel
import org.halogenos.apps.folio.engine.export.progress.ExportTimeEstimate

internal class ResultRequests(
    private val facts: SourceFacts,
    private val registry: ModuleRegistry,
    private val container: SourceContainer,
    private val encoders: EncoderCaps,
    private val graphics: GraphicsCheck,
) {
    fun resolution(document: VideoDocument, preset: OutputPreset): OutputResolution =
        OutputResolver.resolve(preset, OutputConditions(facts, encoders, graphics, planner(document)))

    fun request(document: VideoDocument, output: ResolvedOutput, kind: RenderedKind): RenderRequest =
        RenderRequest(facts.identity, planner(document).plan(PlanTarget.Export(output), LoudnessLookup.PENDING), kind)

    fun estimate(request: RenderRequest): ExportEstimate = ExportEstimate.of(request, facts, container)

    fun timeNeeded(request: RenderRequest, costs: ExportCostModel): Duration? =
        ExportTimeEstimate.of(request, facts, container, costs::costs)

    private fun planner(document: VideoDocument) = RenderPlanner(document, facts, registry)
}
