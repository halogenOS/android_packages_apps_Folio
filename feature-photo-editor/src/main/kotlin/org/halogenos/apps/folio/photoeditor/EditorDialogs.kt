// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.edit.MarkupTextField

@Composable
internal fun TextDialog(onApply: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(UiR.string.markup_text)) },
        text = { MarkupTextField(text, { text = it }) },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(text.trim())
                    onClose()
                },
                enabled = text.isNotBlank(),
            ) {
                Text(stringResource(UiR.string.apply))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(UiR.string.cancel)) } },
    )
}

@Composable
internal fun DiscardDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.editor_discard_title)) },
        confirmButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.editor_discard)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.editor_keep_editing)) } },
    )
}
