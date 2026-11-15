// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.ColorDialog
import org.halogenos.apps.folio.ui.edit.MarkupTextField
import org.halogenos.apps.folio.videoeditor.design.DialogAction
import org.halogenos.apps.folio.videoeditor.design.DialogEmphasis
import org.halogenos.apps.folio.videoeditor.design.EditorDialog
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

@Composable
internal fun MarkupDialogs(host: ToolHost, state: MarkupToolState) {
    val dialog by state.dialog.collectAsState()
    val pen by state.pen.collectAsState()
    when (val open = dialog) {
        null -> Unit
        MarkupDialog.CustomColor -> ColorDialog(
            pen.color,
            onApply = { color -> state.changePen { it.copy(color = color) } },
            onClose = state::closeDialog,
        )
        is MarkupDialog.Text -> MarkupTextDialog(
            onApply = { state.addText(host, open, it) },
            onClose = state::closeDialog,
        )
    }
}

@Composable
private fun MarkupTextDialog(onApply: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val apply = {
        onApply(text.trim())
        onClose()
    }
    EditorDialog(
        title = stringResource(UiR.string.markup_text),
        onDismissRequest = onClose,
        actions = listOf(
            DialogAction(stringResource(UiR.string.cancel), onClose),
            DialogAction(stringResource(UiR.string.apply), apply, text.isNotBlank(), DialogEmphasis.PRIMARY),
        ),
        modifier = Modifier.imePadding(),
    ) {
        MarkupTextField(text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin))
    }
}
