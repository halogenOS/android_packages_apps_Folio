// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.DialogAction
import org.halogenos.apps.folio.videoeditor.design.DialogEmphasis
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorDialog
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.save.ExportNotificationPermission
import org.halogenos.apps.folio.videoeditor.save.SaveNotices
import org.halogenos.apps.folio.videoeditor.save.SavedCopySheet
import org.halogenos.apps.folio.videoeditor.save.rememberExportStart
import org.halogenos.apps.folio.videoeditor.session.BackOutcome
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.state.OpenFailure
import org.halogenos.apps.folio.videoeditor.state.view
import org.halogenos.apps.folio.videoeditor.timeline.rememberTimelineView
import org.halogenos.apps.folio.videoeditor.workspace.HeaderColumn
import org.halogenos.apps.folio.videoeditor.workspace.PreviewPlaceholder

@Composable
internal fun VideoEditorScreen(
    session: VideoEditorSession,
    notifications: ExportNotificationPermission,
    onFinished: (SavedMedia?) -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val video by session.opened.collectAsStateWithLifecycle()
    val closed by session.closed.collectAsStateWithLifecycle()
    val notice by session.exports.notice.collectAsStateWithLifecycle()
    val finished by rememberUpdatedState(onFinished)
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    val saveOrigin = remember { FocusRequester() }
    var discarding by rememberSaveable { mutableStateOf(false) }
    var savedAcknowledged by rememberSaveable { mutableStateOf(false) }
    var focusSaveOnReturn by remember { mutableStateOf(false) }
    val finish: () -> Unit = { scope.launch { session.finish() } }
    val close: () -> Unit = {
        when (session.back()) {
            BackOutcome.HANDLED -> Unit
            BackOutcome.ASK_DISCARD -> discarding = true
            BackOutcome.CLOSE -> {
                savedAcknowledged = true
                finish()
            }
        }
    }
    val chrome = EditorChrome(
        session = session,
        exportStart = rememberExportStart(notifications, session.exports::startOfferedSave),
        messages = messages,
        saveOrigin = saveOrigin,
        timeline = rememberTimelineView(),
        onClose = close,
        onKeepSavingInBackground = finish,
        onBackFromExport = { focusSaveOnReturn = true },
    )
    BackHandler(onBack = close)
    LaunchedEffect(closed, savedAcknowledged) {
        if (!closed) return@LaunchedEffect
        when (val last = state) {
            is EditorState.Saved -> if (savedAcknowledged) finished(last.media)
            else -> finished(null)
        }
    }
    LaunchedEffect(focusSaveOnReturn, state) {
        if (focusSaveOnReturn && state is EditorState.Editing) {
            withFrameNanos {}
            saveOrigin.requestFocus()
            focusSaveOnReturn = false
        }
    }
    CompositionLocalProvider(LocalContentColor provides EditorColors.content) {
        Box(Modifier.fillMaxSize().background(EditorColors.stage)) {
            val opened = video
            when (val shown = state) {
                is EditorState.Saved -> SavedCopySheet(shown.media, session.exports.media) { savedAcknowledged = true }
                is EditorState.OpenFailed -> Unopenable(chrome, shown.reason)
                EditorState.Opening -> Opening(chrome)
                is EditorState.Export -> opened?.let { ExportingEditor(chrome, it, shown) } ?: Opening(chrome)
                is EditorState.Editing, is EditorState.SaveSheet ->
                    opened?.let { OpenedEditor(chrome, it, shown.view) } ?: Opening(chrome)
            }
        }
        SaveNotices(notice, messages, session.exports::clearNotice)
        if (discarding) {
            DiscardDialog(
                onKeepEditing = { discarding = false },
                onDiscard = {
                    discarding = false
                    finish()
                },
            )
        }
    }
}

@Composable
private fun Opening(chrome: EditorChrome) {
    HeaderColumn({ chrome.Header(it) }) { PreviewPlaceholder() }
}

@Composable
private fun Unopenable(chrome: EditorChrome, reason: OpenFailure) {
    HeaderColumn({ chrome.Header(it) }) {
        Box(Modifier.fillMaxSize().padding(EditorSpacing.Margin), contentAlignment = Alignment.Center) {
            Text(
                stringResource(reason.message),
                Modifier.fillMaxWidth(),
                style = EditorType.Body,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DiscardDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit) {
    EditorDialog(
        title = stringResource(R.string.video_editor_discard_title),
        onDismissRequest = onKeepEditing,
        actions = listOf(
            DialogAction(stringResource(R.string.video_editor_keep_editing), onKeepEditing),
            DialogAction(
                stringResource(R.string.video_editor_discard),
                onDiscard,
                emphasis = DialogEmphasis.DESTRUCTIVE,
            ),
        ),
        message = stringResource(R.string.video_editor_discard_body),
    )
}
