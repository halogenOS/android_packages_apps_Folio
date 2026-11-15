// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.asCustom
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.StoragePreflight
import org.halogenos.apps.folio.engine.export.progress.ExportCostModel
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.output.OutputSummary
import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.result.ResultRequests
import org.halogenos.apps.folio.videoeditor.save.EditorSaveNote
import org.halogenos.apps.folio.videoeditor.save.SaveAvailability
import org.halogenos.apps.folio.videoeditor.save.SaveSheetModel
import org.halogenos.apps.folio.videoeditor.save.VideoEditorSaveServices
import org.halogenos.apps.folio.videoeditor.save.saveBadges
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolSelection

internal class SessionSaveSheet(
    private val video: OpenedVideo,
    private val services: VideoEditorSaveServices,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val models: Flow<SaveSheetModel> = flow {
        val requests = services.requestsFor(video.source, video.tools.tools.registry)
        val free = services.freeCacheSpace()
        val costs = services.runs.costs.restore()
        var shown: SheetOutput.Writable? = null
        val outputs = combine(video.document, video.output, ::Pair).transformLatest { (document, preset) ->
            emit(SheetOutput.Resolving(shown))
            val output = withContext(Dispatchers.IO) { requests.sheetOutput(document, preset, free, costs) }
            shown = output as? SheetOutput.Writable
            emit(output)
        }
        val tools = video.tools
        emitAll(combine(outputs, video.output, tools.selection, tools.context, tools.saveAvailability, ::modelOf))
    }

    private fun modelOf(
        output: SheetOutput,
        preset: OutputPreset,
        selection: ToolSelection,
        context: ToolContext,
        availability: SaveAvailability,
    ) = SaveSheetModel(
        output,
        preset,
        availability,
        selection.saveRows,
        notes = listOfNotNull(EditorSaveNote.ORIGINAL_FORMAT.takeIf { output.keepsSourceFormat(preset) }) +
            selection.saveNotes,
        badges = saveBadges(selection.saveBadges, context.transport?.pixelPasses == true, context.plan),
    )

    private fun ResultRequests.sheetOutput(
        document: VideoDocument,
        preset: OutputPreset,
        free: ByteSize,
        costs: ExportCostModel,
    ): SheetOutput = when (val resolution = resolution(document, preset)) {
        is OutputResolution.Unwritable -> SheetOutput.Unwritable(
            resolution.requested,
            unwritableSummary(resolution.requested),
            resolution.remedies,
        )
        is OutputResolution.Writable -> {
            val request = request(document, resolution.output, RenderedKind.VIDEO)
            val estimate = estimate(request)
            SheetOutput.Writable(
                OutputSummary(
                    ShortSide.of(request.plan.video.geometry.frame),
                    estimate.frameRate,
                    estimate.videoCodec,
                ),
                size = estimate.size,
                free = free,
                preflight = StoragePreflight.check(free, estimate.size),
                timeNeeded = timeNeeded(request, costs),
                route = estimate.route,
                resolution = resolution,
                custom = resolution.output.settings.asCustom(video.facts.video.codec),
            )
        }
    }

    private fun unwritableSummary(requested: OutputPreset.Custom): OutputSummary {
        val timeline = video.plan.value.timeline
        return OutputSummary(
            requested.shortSide ?: ShortSide.of(video.facts.video.size),
            FrameRate.averageOf(timeline.expectedFrames(video.facts.frames, requested.fpsCap).size, timeline.duration),
            requested.codec.resolve(video.facts.video.codec),
        )
    }
}

private fun SheetOutput.keepsSourceFormat(preset: OutputPreset): Boolean =
    preset == OutputPreset.Original && this is SheetOutput.Writable && !codecChanged
