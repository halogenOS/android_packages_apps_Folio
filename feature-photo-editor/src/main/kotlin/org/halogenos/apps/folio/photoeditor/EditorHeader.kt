// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.photoeditor.save.SaveState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.R as UiR

@Composable
internal fun EditorHeader(
    edit: PhotoEdit,
    history: HistoryState<PhotoRecipe>,
    saveState: SaveState,
    onClose: () -> Unit,
) {
    val saving = saveState == SaveState.Saving
    val enabled = !saving
    val canSave by edit.canSave.collectAsStateWithLifecycle()
    val clipboard by edit.clipboardState.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorAction(AppIcon.CLOSE, UiR.string.close, enabled, onClose)
        EditorAction(AppIcon.UNDO, R.string.editor_undo, enabled && history.canUndo) { edit.undo() }
        EditorAction(AppIcon.REDO, R.string.editor_redo, enabled && history.canRedo) { edit.redo() }
        Box {
            EditorAction(AppIcon.MORE, R.string.editor_more, enabled) { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_reset)) },
                    enabled = history.current.changed,
                    onClick = {
                        menu = false
                        edit.reset()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_copy)) },
                    onClick = {
                        menu = false
                        edit.copyAdjustments()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_paste)) },
                    enabled = clipboard.pastable != null,
                    onClick = {
                        menu = false
                        edit.pasteAdjustments()
                    },
                )
            }
        }
        Spacer(Modifier.weight(1f))
        val requested = edit.destination is SaveDestination.Requested
        val description = stringResource(
            when {
                saving && requested -> R.string.editor_saving_output
                saving -> R.string.editor_saving
                requested -> R.string.editor_save_output
                else -> R.string.editor_save_copy
            },
        )
        Button(
            onClick = edit::save,
            enabled = canSave,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
        ) {
            if (saving) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.editor_save))
            }
        }
    }
}
