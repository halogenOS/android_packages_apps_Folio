// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.history.EditGesture
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.preview.FrameReadback
import org.halogenos.apps.folio.engine.preview.PreviewTransport
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.PreviewStage
import org.halogenos.apps.folio.videoeditor.tools.SaveHost
import org.halogenos.apps.folio.videoeditor.tools.ScopeChoice
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.TrackChoice

internal class SessionToolHost(
    private val video: OpenedVideo,
    override val transport: PreviewTransport<SourceTime>?,
    override val stage: PreviewStage,
    override val saves: SaveHost,
) : ToolHost {
    private val tools: SessionTools get() = video.tools

    override val facts: SourceFacts get() = video.facts
    override val frameReadback: FrameReadback? get() = transport
    override val document: StateFlow<VideoDocument> get() = video.document
    override val scope: StateFlow<EditScope> get() = video.editScope
    override val output: StateFlow<OutputPreset> get() = video.output

    fun withStage(stage: PreviewStage) = SessionToolHost(video, transport, stage, saves)

    override fun edit(change: (VideoDocument) -> VideoDocument) = video.edit(change)

    override fun gesture(): EditGesture? = video.beginGesture()

    override fun plan(document: VideoDocument): RenderPlan<*> = video.planOf(document)

    override fun comparisonPlan(document: VideoDocument): RenderPlan<*> =
        plan(document.withoutModules(tools.tools.comparisonModules(tools.selection.value.contributions)))

    override fun setOutput(preset: OutputPreset) = video.setOutput(preset)

    override fun chooseScope(choice: ScopeChoice) = video.chooseScope(choice)

    override fun tabActions(tab: ToolKey): List<HostAction> = tools.selection.value.tabActions(tab)

    override fun trackChoices(tab: ToolKey): List<TrackChoice> = tools.selection.value.trackChoices(tab)
}
