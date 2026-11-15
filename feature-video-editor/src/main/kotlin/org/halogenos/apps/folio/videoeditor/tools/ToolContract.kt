// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.history.EditGesture
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.FrameReadback
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.ui.AppIcon

internal interface ToolKey

internal data class TabDescriptor(@param:StringRes val label: Int, val icon: AppIcon)

internal interface VideoTool {
    val key: ToolKey
    val tab: TabDescriptor? get() = null
    val modules: List<EditModule<*>> get() = emptyList()

    fun availability(context: ToolContext): Availability = Availability.Available

    fun contributions(context: ToolContext): ToolContributions = ToolContributions()

    fun contributionFlow(context: ToolContext): Flow<ToolContributions> = flowOf(contributions(context))

    fun edited(document: VideoDocument): Boolean = modules.any { document.modules.has(it) }

    @Composable
    fun Panel(host: ToolHost) = Unit

    @Composable
    fun PinnedRow(host: ToolHost) = Unit

    @Composable
    fun LoadingRow(host: ToolHost) = LinearProgressIndicator(Modifier.fillMaxWidth())

    @Composable
    fun PreviewOverlay(host: ToolHost) = Unit

    @Composable
    fun Dialog(host: ToolHost) = Unit

    @Composable
    fun BlockedPanel(host: ToolHost, availability: Availability.Blocked) = Unit
}

internal interface ToolBlocker {
    @Composable
    fun text(): String
}

internal sealed interface Availability {
    data object Available : Availability

    sealed interface Blocked : Availability

    data class Unavailable(val blocker: ToolBlocker) : Blocked

    data object Restricted : Blocked
}

internal interface ExternalInputTool {
    fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) = Unit

    fun releaseInputsExcept(uris: Set<ContentUri>)
}

internal data class ToolContext(
    val facts: SourceFacts,
    val document: VideoDocument,
    val selection: SourceInterval?,
    val transport: TransportCapabilities?,
    val running: SaveKind?,
    val plan: RenderPlan<*>,
    val shownFrame: SourceTime?,
) {
    val saveBusy: Boolean get() = running != null

    val resultHasAudio: Boolean get() = plan.audio != null

    val pixelPlan: Boolean get() = !plan.video.pixelIdentity
}

internal interface SaveHost {
    fun audio()

    fun frame()
}

internal class TemporaryPanel(
    val choices: @Composable RowScope.(ToolHost) -> Unit,
    val controls: @Composable (ToolHost) -> Unit,
)

internal interface PreviewStage {
    val insideTemporaryPanel: PreviewStage

    fun openTemporaryPanel(panel: TemporaryPanel)

    fun closeTemporaryPanel()

    fun claimPreviewGestures(gestures: Modifier): AutoCloseable
}

internal enum class ScopeChoice {
    WHOLE,
    SELECTED_PART,
}

internal interface ToolHost {
    val facts: SourceFacts
    val transport: EditorTransport<SourceTime>?
    val frameReadback: FrameReadback?
    val document: StateFlow<VideoDocument>
    val scope: StateFlow<EditScope>
    val output: StateFlow<OutputPreset>
    val stage: PreviewStage
    val saves: SaveHost

    fun <S : ModuleState> state(module: EditModule<S>, scope: EditScope): S =
        document.value.modules.effective(module, scope)

    fun <S : ModuleState> set(module: EditModule<S>, scope: EditScope, state: S) =
        edit { it.with(module, scope, state) }

    fun edit(change: (VideoDocument) -> VideoDocument)

    fun gesture(): EditGesture?

    fun plan(document: VideoDocument): RenderPlan<*>

    fun comparisonPlan(document: VideoDocument): RenderPlan<*>

    fun setOutput(preset: OutputPreset)

    fun chooseScope(choice: ScopeChoice)

    fun tabActions(tab: ToolKey): List<HostAction>

    fun trackChoices(tab: ToolKey): List<TrackChoice>
}
