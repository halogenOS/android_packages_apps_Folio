// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.material3.Snackbar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.halogenos.apps.folio.ui.notices.Notices

@Composable
internal fun EditorSnackbarHost(notices: Notices, modifier: Modifier = Modifier) {
    notices.Host(modifier) { data ->
        Snackbar(
            data,
            shape = EditorShapes.Media,
            containerColor = EditorColors.raised,
            contentColor = EditorColors.content,
            actionContentColor = EditorColors.accent,
        )
    }
}
