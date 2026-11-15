// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.keepScreenOn
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.engine.preview.PreviewTransport
import org.halogenos.apps.folio.videoeditor.export.ExportCard
import org.halogenos.apps.folio.videoeditor.export.ExportCardActions
import org.halogenos.apps.folio.videoeditor.result.ResultReview
import org.halogenos.apps.folio.videoeditor.result.ReviewedResult
import org.halogenos.apps.folio.videoeditor.save.ExportStart
import org.halogenos.apps.folio.videoeditor.save.SaveSheet
import org.halogenos.apps.folio.videoeditor.save.SaveSheetActions
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.timeline.FrozenTimeline
import org.halogenos.apps.folio.videoeditor.timeline.TimelineStripPlaceholder
import org.halogenos.apps.folio.videoeditor.timeline.TimelineView
import org.halogenos.apps.folio.videoeditor.timeline.VideoTimeline
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.transport.KeepScreenOnWhilePlaying
import org.halogenos.apps.folio.videoeditor.transport.PreviewRequest
import org.halogenos.apps.folio.videoeditor.transport.rememberEditorTransport
import org.halogenos.apps.folio.videoeditor.transport.rememberTransportMode
import org.halogenos.apps.folio.videoeditor.workspace.HeaderColumn
import org.halogenos.apps.folio.videoeditor.workspace.PreviewPlaceholder
import org.halogenos.apps.folio.videoeditor.workspace.TimelineSlot
import org.halogenos.apps.folio.videoeditor.workspace.VideoEditorHeader
import org.halogenos.apps.folio.videoeditor.workspace.VideoEditorWorkspace
import org.halogenos.apps.folio.videoeditor.workspace.VideoPreviewSurface
import org.halogenos.apps.folio.videoeditor.workspace.WorkspaceParts

internal class EditorChrome(
    val session: VideoEditorSession,
    val exportStart: ExportStart,
    val messages: SnackbarHostState,
    val saveOrigin: FocusRequester,
    val timeline: TimelineView,
    val onClose: () -> Unit,
    val onKeepSavingInBackground: () -> Unit,
    val onBackFromExport: () -> Unit,
) {
    @Composable
    fun Header(modifier: Modifier) = VideoEditorHeader(session, host = null, saveOrigin, onClose, modifier)
}

@Composable
internal fun OpenedEditor(chrome: EditorChrome, video: OpenedVideo, view: EditorView) {
    val playbacks = chrome.session.playbacks
    val request = remember(video) {
        PreviewRequest.onSource(video.source.preview, video.playhead.source.value, video.shownPlan)
    }
    val previewOpen = rememberEditorTransport(playbacks, request, video.drafts::flush) != null
    val clocks by playbacks.clocks.collectAsState()
    val opened = clocks.takeIf { previewOpen }
    val reviewing = view == EditorView.REVIEW
    val source = rememberTransportMode(opened, PreviewClocks::source, !reviewing, video.playhead.source)
    val result = rememberTransportMode(opened, PreviewClocks::result, reviewing, video.playhead.review)
    KeepScreenOnWhilePlaying(if (reviewing) result else source)
    if (reviewing) Review(chrome, video, result) else Workspace(chrome, video, source, exportCard = null)
}

@Composable
internal fun ExportingEditor(chrome: EditorChrome, video: OpenedVideo, export: EditorState.Export) {
    val exports = chrome.session.exports
    val actions = ExportCardActions(
        stop = exports::stop,
        retry = chrome.exportStart::start,
        backToEditing = {
            video.backToEditing()
            chrome.onBackFromExport()
        },
        keepInBackground = chrome.onKeepSavingInBackground,
    )
    val screen = if (export is EditorState.Failed) Modifier else Modifier.keepScreenOn()
    Workspace(chrome, video, transport = null, exportCard = { ExportCard(export, actions, screen) })
}

@Composable
private fun Workspace(
    chrome: EditorChrome,
    video: OpenedVideo,
    transport: PreviewTransport<SourceTime>?,
    exportCard: (@Composable () -> Unit)?,
) {
    val session = chrome.session
    val parts = WorkspaceParts(
        messages = chrome.messages,
        saves = session.exports,
        timeline = { slot -> EditorTimeline(chrome, video, transport, slot) },
        sheet = { host -> SaveSheetOver(chrome, video, host) },
        exportCard = exportCard,
    )
    VideoEditorWorkspace(session, video, transport, chrome.saveOrigin, chrome.onClose, parts)
}

@Composable
private fun EditorTimeline(
    chrome: EditorChrome,
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>?,
    slot: TimelineSlot,
) {
    val state by chrome.session.state.collectAsState()
    val frameClock = slot.frameClock
    when {
        slot.saving -> FrozenTimeline(video, chrome.timeline.viewport, slot.ruler)
        transport != null && frameClock != null -> VideoTimeline(
            video,
            transport,
            frameClock,
            chrome.timeline,
            slot.ruler,
            slot.host,
            editing = state == EditorState.Editing(EditorView.EDIT),
            onPrecision = slot.onExactTimes,
            onTypeTime = slot.onTypeTime,
        )
        else -> TimelineStripPlaceholder(slot.ruler)
    }
}

@Composable
private fun Review(chrome: EditorChrome, video: OpenedVideo, transport: EditorTransport<ResultTime>?) {
    val document by video.document.collectAsState()
    val plan by video.plan.collectAsState()
    HeaderColumn({ chrome.Header(it) }) {
        ResultReview(
            ReviewedResult(video.facts, plan, document.cuts.removedDuration, video.filmstrip),
            transport,
            onBackToEditing = video::backToEditing,
            Modifier.weight(1f),
        ) { modifier ->
            transport?.let { VideoPreviewSurface(it, modifier) } ?: PreviewPlaceholder(modifier)
        }
    }
    SaveSheetOver(chrome, video, host = null)
}

@Composable
private fun SaveSheetOver(chrome: EditorChrome, video: OpenedVideo, host: ToolHost?) {
    val session = chrome.session
    val state by session.state.collectAsState()
    if (state !is EditorState.SaveSheet) return
    val models = remember(video) { session.exports.sheetModels(video) }
    val model by models.collectAsState(initial = null)
    val actions = SaveSheetActions(session::dismissSaveSheet, video::setOutput)
    model?.let { SaveSheet(it, chrome.exportStart, actions, host) }
}
