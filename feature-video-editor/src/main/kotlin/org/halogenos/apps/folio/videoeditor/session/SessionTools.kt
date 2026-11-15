// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.videoeditor.save.SaveAvailability
import org.halogenos.apps.folio.videoeditor.tools.ToolChoice
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.ToolSelection
import org.halogenos.apps.folio.videoeditor.tools.ToolTab
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.VideoTools

private class ShownTransport(val capabilities: TransportCapabilities?, val shownFrame: SourceTime?)

private class ContributedContext(val context: ToolContext, val contributions: Map<ToolKey, ToolContributions>)

internal class SessionTools(
    private val video: OpenedVideo,
    val tools: VideoTools,
    val choice: ToolChoice,
    capabilities: Flow<TransportCapabilities?>,
    running: Flow<SaveKind?>,
    otherExport: Flow<ExportProgress?>,
    shownFrame: Flow<SourceTime?>,
    private val scope: CoroutineScope,
) {
    private val transport = combine(capabilities, shownFrame, ::ShownTransport)

    val context: StateFlow<ToolContext> =
        combine(video.document, video.selection, transport, running, video.plan, ::contextOf).eagerly(
            contextOf(
                video.document.value,
                video.selection.value,
                ShownTransport(capabilities = null, shownFrame = null),
                running = null,
                video.plan.value,
            ),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val contributed: StateFlow<ContributedContext> = context
        .flatMapLatest { shown -> tools.contributions(shown).map { ContributedContext(shown, it) } }
        .eagerly(ContributedContext(context.value, tools.tools.associate { it.key to it.contributions(context.value) }))

    val selection: StateFlow<ToolSelection> = combine(choice.active, contributed, ::selectionOf)
        .eagerly(selectionOf(choice.active.value, contributed.value))

    val tabs: StateFlow<List<ToolTab>> = selection.map(::tabsOf).eagerly(tabsOf(selection.value))

    val previewPlan: StateFlow<RenderPlan<*>> =
        combine(selection, choice.comparing, ::previewPlanOf)
            .eagerly(previewPlanOf(selection.value, choice.comparing.value))

    val saveAvailability: StateFlow<SaveAvailability> = combine(selection, otherExport, ::saveAvailabilityOf)
        .eagerly(saveAvailabilityOf(selection.value, otherExport = null))

    private fun contextOf(
        document: VideoDocument,
        selection: SourceInterval?,
        transport: ShownTransport,
        running: SaveKind?,
        plan: RenderPlan<*>,
    ) = ToolContext(video.facts, document, selection, transport.capabilities, running, plan, transport.shownFrame)

    private fun selectionOf(tool: VideoTool, contributed: ContributedContext) =
        ToolSelection(tool, contributed.context, contributed.contributions)

    private fun tabsOf(selection: ToolSelection) = tools.toolTabs(selection.context, selection.contributions)

    private fun previewPlanOf(selection: ToolSelection, comparing: Boolean): RenderPlan<*> {
        val document = selection.context.document
        val compared = if (comparing && selection.active.compare) {
            document.withoutModules(tools.comparisonModules(selection.contributions))
        } else {
            document
        }
        return video.planOf(selection.active.previewDocument(compared))
    }

    private fun saveAvailabilityOf(selection: ToolSelection, otherExport: ExportProgress?) =
        SaveAvailability.of(video.facts.saveBlocker, otherExport, selection.saveBlockers)

    private fun <T> Flow<T>.eagerly(initial: T): StateFlow<T> = stateIn(scope, SharingStarted.Eagerly, initial)
}
