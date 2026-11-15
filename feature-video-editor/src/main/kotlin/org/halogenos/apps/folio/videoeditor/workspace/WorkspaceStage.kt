// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.controls.CompareButton
import org.halogenos.apps.folio.videoeditor.design.EditorSnackbarHost
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.ValueHud
import org.halogenos.apps.folio.videoeditor.session.DraftWriteState
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolSelection
import org.halogenos.apps.folio.videoeditor.transport.FrameClock

@Composable
internal fun WorkspaceStage(
    session: VideoEditorSession,
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>?,
    frameClock: FrameClock<SourceTime>?,
    selection: ToolSelection,
    host: ToolHost,
    stage: WorkspacePreviewStage,
    editing: Boolean,
    saving: Boolean,
    messages: SnackbarHostState,
    onTypeTime: () -> Unit,
) {
    val active = selection.active
    val tabShown = !saving
    Box {
        Box(Modifier.fillMaxSize().padding(if (tabShown) active.previewInset else 0.dp)) {
            StagePicture(session, transport, stage, saving)
        }
        if (tabShown) {
            selection.tool.PreviewOverlay(host)
            selection.previewOverlays.forEach { overlay -> overlay(host) }
        }
        StageBanner(session, video, Modifier.align(Alignment.TopCenter).fillMaxWidth())
        ValueHud(Modifier.align(Alignment.TopCenter).padding(top = EditorSpacing.Gap))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(EditorSpacing.Gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        ) {
            EditorSnackbarHost(messages)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!saving && transport != null && frameClock != null) {
                    StagePosition(transport, frameClock, video.facts.duration, onTypeTime)
                }
                Spacer(Modifier.weight(1f))
                if (active.compare && !saving) {
                    val comparing by session.choice.comparing.collectAsState()
                    CompareButton(enabled = editing, comparing = comparing, onCompare = session.choice::compare)
                }
            }
        }
    }
}

@Composable
private fun StagePicture(
    session: VideoEditorSession,
    transport: EditorTransport<SourceTime>?,
    stage: WorkspacePreviewStage,
    saving: Boolean,
) {
    val pausedFrame by session.playbacks.pausedFrame.collectAsState()
    val pausedImage = remember(pausedFrame) { pausedFrame?.asImageBitmap() }
    val claimed by stage.claimedGestures.collectAsState()
    when {
        saving -> pausedImage?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) }
        transport == null -> PreviewPlaceholder()
        else -> VideoPreviewSurface(transport, Modifier.fillMaxSize(), claimed)
    }
}

@Composable
private fun StageBanner(session: VideoEditorSession, video: OpenedVideo, modifier: Modifier) {
    val restricted by session.restricted.collectAsState()
    val running by session.runningExport.collectAsState()
    val draftWrites by video.drafts.writes.collectAsState()
    val banner = EditorBanner.of(
        otherSavePercent = running?.takeIf { restricted }?.progress?.percent,
        saveBlocker = video.facts.saveBlocker,
        draftWriteFailed = draftWrites == DraftWriteState.FAILED,
        restore = RestoreProblem.of(video.draftRead),
    )
    banner?.let { EditorBannerRow(it, modifier) }
}
