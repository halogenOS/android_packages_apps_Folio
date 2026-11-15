// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorButtonColors
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.StatusChip
import org.halogenos.apps.folio.videoeditor.design.busyStatusChipWidth
import org.halogenos.apps.folio.videoeditor.save.SaveAvailability
import org.halogenos.apps.folio.videoeditor.save.text
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.text

private val HeaderPadding = EditorSpacing.Gap

private val EditorState.closable: Boolean
    get() = when (this) {
        EditorState.Opening, is EditorState.OpenFailed, is EditorState.Editing, is EditorState.Failed -> true
        is EditorState.SaveSheet, is EditorState.Exporting, is EditorState.Stopping, is EditorState.Saved -> false
    }

private val EditorState.offersSave: Boolean
    get() = this is EditorState.Editing || this is EditorState.SaveSheet

private val EditorState.saving: Boolean
    get() = this is EditorState.Exporting || this is EditorState.Stopping

@Composable
internal fun VideoEditorHeader(
    session: VideoEditorSession,
    host: ToolHost?,
    saveOrigin: FocusRequester,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HeaderRow(session, host, saveOrigin, onClose, modifier.padding(horizontal = HeaderPadding))
}

@Composable
internal fun rememberHeaderMinimumWidth(): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val save = stringResource(R.string.video_editor_save_copy)
    val saving = stringResource(R.string.video_editor_saving)
    val buttonStyle = MaterialTheme.typography.labelLarge
    val chipStyle = EditorType.Label
    return remember(measurer, density, direction, save, saving, buttonStyle, chipStyle) {
        fun widthOf(text: String, style: TextStyle) = with(density) {
            measurer.measure(text, style, softWrap = false, maxLines = 1, density = density).size.width.toDp()
        }
        val padding = ButtonDefaults.ContentPadding
        val buttonPadding = padding.calculateStartPadding(direction) + padding.calculateEndPadding(direction)
        val saveButton = max(ButtonDefaults.MinWidth, buttonPadding + widthOf(save, buttonStyle))
        val savingChip = busyStatusChipWidth(widthOf(saving, chipStyle))
        HeaderPadding * 2 + EditorSpacing.Target * 2 + EditorSpacing.Gap + max(saveButton, savingChip)
    }
}

@Composable
private fun HeaderRow(
    session: VideoEditorSession,
    host: ToolHost?,
    saveOrigin: FocusRequester,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val state by session.state.collectAsState()
    val video by session.opened.collectAsState()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        EditorIconButton(AppIcon.CLOSE, UiR.string.close, state.closable, onClose)
        Spacer(Modifier.weight(1f))
        val opened = video
        if (opened != null && host != null && state == EditorState.Editing(EditorView.EDIT)) {
            MoreMenu(opened, host)
        }
        when {
            opened != null && state.offersSave -> SaveButton(session, opened, saveOrigin)
            state.saving -> StatusChip(
                stringResource(R.string.video_editor_saving),
                Modifier.padding(start = EditorSpacing.Gap),
                busy = true,
            )
        }
    }
}

@Composable
private fun MoreMenu(video: OpenedVideo, host: ToolHost) {
    val selection by video.tools.selection.collectAsState()
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val actions = selection.moreItems
    if (actions.isEmpty()) return
    Box {
        EditorIconButton(AppIcon.MORE, R.string.video_editor_more, enabled = true, { open = true })
        DropdownMenu(open, { open = false }) {
            actions.forEach { action -> MoreMenuItem(action, host, scope) { open = false } }
        }
    }
}

@Composable
private fun MoreMenuItem(action: HostAction, host: ToolHost, scope: CoroutineScope, close: () -> Unit) {
    val reason = (action.availability as? Availability.Blocked)?.text()
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(action.label))
                reason?.let { Text(it, style = EditorType.Caption) }
            }
        },
        onClick = {
            close()
            scope.launch { action.run(host) }
        },
        enabled = reason == null,
        modifier = Modifier.stateDescribedBy(reason),
        leadingIcon = action.icon?.let { icon -> { AppIconImage(icon) } },
    )
}

@Composable
private fun SaveButton(session: VideoEditorSession, video: OpenedVideo, saveOrigin: FocusRequester) {
    val availability by video.tools.saveAvailability.collectAsState()
    Button(
        session::openSaveSheet,
        Modifier.padding(start = EditorSpacing.Gap)
            .focusRequester(saveOrigin)
            .stateDescribedBy(availability.text())
            .focusable(),
        enabled = availability == SaveAvailability.Allowed,
        colors = EditorButtonColors.filled(),
    ) {
        Text(stringResource(R.string.video_editor_save_copy), maxLines = 1, softWrap = false)
    }
}

private fun Modifier.stateDescribedBy(reason: String?): Modifier =
    reason?.let { semantics { stateDescription = it } } ?: this
