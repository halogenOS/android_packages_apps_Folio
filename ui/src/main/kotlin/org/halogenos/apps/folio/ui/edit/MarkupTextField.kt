// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.ui.R

@Composable
fun MarkupTextField(text: String, onTextChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        text,
        { onTextChange(MarkupDrawing.cleanText(it)) },
        modifier,
        label = { Text(stringResource(R.string.markup_text_hint)) },
        singleLine = true,
    )
}
