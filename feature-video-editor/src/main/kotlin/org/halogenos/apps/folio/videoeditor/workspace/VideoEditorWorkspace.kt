// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.PreviewTransport
import org.halogenos.apps.folio.videoeditor.design.ProvideDragFeedback
import org.halogenos.apps.folio.videoeditor.design.ToolTabBar
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.SessionToolHost
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.session.WorkspaceDialog
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.tools.SaveHost
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.transport.FrameClock
import org.halogenos.apps.folio.videoeditor.transport.rememberFrameClock

internal class TimelineSlot(
    val host: ToolHost,
    val ruler: Dp,
    val frameClock: FrameClock<SourceTime>?,
    val saving: Boolean,
    val onTypeTime: () -> Unit,
    val onExactTimes: () -> Unit,
)

internal class WorkspaceParts(
    val messages: SnackbarHostState,
    val saves: SaveHost,
    val timeline: @Composable (TimelineSlot) -> Unit,
    val sheet: @Composable (ToolHost) -> Unit,
    val exportCard: (@Composable () -> Unit)? = null,
)

private object WorkspaceContent

@Composable
internal fun VideoEditorWorkspace(
    session: VideoEditorSession,
    video: OpenedVideo,
    transport: PreviewTransport<SourceTime>?,
    saveOrigin: FocusRequester,
    onClose: () -> Unit,
    parts: WorkspaceParts,
) {
    val frameClock = transport?.let { rememberFrameClock(it) }
    val stage = remember(video) { WorkspacePreviewStage(session.choice) }
    DisposableEffect(stage) { onDispose(stage::closeTemporaryPanel) }
    val dialogs = session.dialogs
    val dialog by dialogs.shown.collectAsState()
    val host = remember(video, transport, parts.saves) { SessionToolHost(video, transport, stage, parts.saves) }
    val typeTime: () -> Unit = {
        if (transport?.state?.value?.health?.operable == true && frameClock != null) {
            dialogs.show(WorkspaceDialog.TypeTime(frameClock.position))
        }
    }
    val tabBar = if (video.tools.tools.showsTabBar) TabBar.SHOWN else TabBar.HIDDEN
    val panes = PaneMinimums(
        media = rememberTransportRowMinimumWidth(video.facts.duration),
        side = rememberHeaderMinimumWidth(),
    )
    val safeDrawing = WindowInsets.safeDrawing
    val saving = parts.exportCard != null
    val selection by video.tools.selection.collectAsState()
    val laneCount = if (saving) 0 else selection.lanes.size
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val metrics = WorkspaceMetrics.of(
            window = DpSize(constraints.maxWidth.toDp(), constraints.maxHeight.toDp()),
            insets = workspaceInsets(safeDrawing),
            tabBar = tabBar,
            panes = panes,
            laneCount = laneCount,
        )
        val content = subcompose(WorkspaceContent) {
            ProvideDragFeedback {
                Box(Modifier.fillMaxSize().workspaceBackdrop(metrics)) {
                    PauseWhileTooSmall(transport, metrics.tooSmall)
                    WorkspaceSlots(
                        session,
                        video,
                        transport,
                        frameClock,
                        host,
                        stage,
                        metrics,
                        parts,
                        saveOrigin,
                        onClose,
                        typeTime,
                    ) { dialogs.show(WorkspaceDialog.ExactTimes) }
                    if (!saving) video.tools.tools.Dialogs(host)
                    parts.sheet(host)
                    when (val shown = dialog) {
                        WorkspaceDialog.Sections -> SectionListDialog(video, dialogs::close)
                        WorkspaceDialog.ExactTimes ->
                            ExactTimesDialog(video, dialogs::close) { start -> transport?.inspect(start) }
                        is WorkspaceDialog.TypeTime -> transport?.let {
                            TypeTimeDialog(video.facts, shown.from, it::inspect, dialogs::close)
                        }
                        null -> Unit
                    }
                    if (metrics.tooSmall) SmallWindowMessage()
                }
            }
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) { content.forEach { it.place(0, 0) } }
    }
}

@Composable
private fun WorkspaceSlots(
    session: VideoEditorSession,
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>?,
    frameClock: FrameClock<SourceTime>?,
    host: SessionToolHost,
    stage: WorkspacePreviewStage,
    metrics: WorkspaceMetrics,
    parts: WorkspaceParts,
    saveOrigin: FocusRequester,
    onClose: () -> Unit,
    onTypeTime: () -> Unit,
    onExactTimes: () -> Unit,
) {
    val state by session.state.collectAsState()
    val selection by video.tools.selection.collectAsState()
    val temporaryPanel by stage.temporaryPanel.collectAsState()
    val editing = state == EditorState.Editing(EditorView.EDIT)
    val saving = parts.exportCard != null
    WorkspaceLayout(metrics, if (metrics.tooSmall) Modifier.clearAndSetSemantics {} else Modifier) { slot ->
        when (slot) {
            WorkspaceSlot.HEADER -> VideoEditorHeader(session, host, saveOrigin, onClose)
            WorkspaceSlot.PREVIEW -> WorkspaceStage(
                session,
                video,
                transport,
                frameClock,
                selection,
                host,
                stage,
                editing,
                saving,
                parts.messages,
                onTypeTime,
            )
            WorkspaceSlot.TRANSPORT -> transport?.let { EditTransportRow(video, editing, it) }
            WorkspaceSlot.TIMELINE ->
                parts.timeline(TimelineSlot(host, metrics.ruler, frameClock, saving, onTypeTime, onExactTimes))
            WorkspaceSlot.PANEL -> {
                val exportCard = parts.exportCard
                if (exportCard != null) {
                    exportCard()
                } else {
                    VideoToolPanel(selection, host, stage, metrics.fixedRowOnly, temporaryPanel)
                }
            }
            WorkspaceSlot.TABS -> {
                val tabs by video.tools.tabs.collectAsState()
                ToolTabBar(tabs, selection.tool.key, editing, session.choice::select)
            }
        }
    }
}

@Composable
private fun PauseWhileTooSmall(transport: EditorTransport<SourceTime>?, tooSmall: Boolean) {
    var resumeWhenLarger by remember(transport) { mutableStateOf(false) }
    LaunchedEffect(transport, tooSmall) {
        val shown = transport ?: return@LaunchedEffect
        when {
            tooSmall && shown.state.value.playing -> {
                resumeWhenLarger = true
                shown.pause()
            }
            !tooSmall && resumeWhenLarger -> {
                resumeWhenLarger = false
                shown.play()
            }
        }
    }
}

private fun SubcomposeMeasureScope.workspaceInsets(insets: WindowInsets) = WorkspaceInsets(
    left = insets.getLeft(this, layoutDirection).toDp(),
    top = insets.getTop(this).toDp(),
    right = insets.getRight(this, layoutDirection).toDp(),
    bottom = insets.getBottom(this).toDp(),
)
