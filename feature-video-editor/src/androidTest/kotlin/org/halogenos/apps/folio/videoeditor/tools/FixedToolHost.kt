// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.history.EditGesture
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.FrameReadback

internal class FixedToolHost(
    override val facts: SourceFacts,
    private val registry: ModuleRegistry,
    document: VideoDocument,
    scope: EditScope,
    preset: OutputPreset,
) : ToolHost {
    private val chosen = MutableStateFlow(preset)

    override val transport: EditorTransport<SourceTime>? = null
    override val frameReadback: FrameReadback? = null
    override val document: StateFlow<VideoDocument> = MutableStateFlow(document)
    override val stage = object : PreviewStage {
        override val insideTemporaryPanel: PreviewStage get() = this

        override fun openTemporaryPanel(panel: TemporaryPanel) = Unit

        override fun closeTemporaryPanel() = Unit

        override fun claimPreviewGestures(gestures: Modifier): AutoCloseable = AutoCloseable {}
    }
    override val scope: StateFlow<EditScope> = MutableStateFlow(scope)
    override val output: StateFlow<OutputPreset> = chosen
    override val saves = object : SaveHost {
        override fun audio() = Unit

        override fun frame() = Unit
    }

    override fun edit(change: (VideoDocument) -> VideoDocument) = Unit

    override fun gesture(): EditGesture? = null

    override fun plan(document: VideoDocument): RenderPlan<*> =
        RenderPlanner(document, facts, registry).plan(PlanTarget.Preview, LoudnessLookup.PENDING)

    override fun comparisonPlan(document: VideoDocument): RenderPlan<*> = plan(document)

    override fun setOutput(preset: OutputPreset) {
        chosen.value = preset
    }

    override fun chooseScope(choice: ScopeChoice) = Unit

    override fun tabActions(tab: ToolKey): List<HostAction> = emptyList()

    override fun trackChoices(tab: ToolKey): List<TrackChoice> = emptyList()
}
