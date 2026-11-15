// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal object EditorButtonColors {
    @Composable
    fun filled(): ButtonColors = ButtonDefaults.buttonColors(
        disabledContainerColor = EditorColors.disabledContainer,
        disabledContentColor = EditorColors.disabledContent,
    )

    @Composable
    fun tonal(container: Color = Color.Unspecified, content: Color = Color.Unspecified): ButtonColors =
        ButtonDefaults.filledTonalButtonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = EditorColors.disabledContainer,
            disabledContentColor = EditorColors.disabledContent,
        )

    @Composable
    fun text(): ButtonColors = ButtonDefaults.textButtonColors(disabledContentColor = EditorColors.disabledContent)
}
