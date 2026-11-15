// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipSize
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.tools.ScopeChoice

@Composable
internal fun ScopeChip(
    chosen: ScopeChoice,
    partNumber: Int,
    onChoose: (ScopeChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val partChosen = chosen == ScopeChoice.SELECTED_PART
    val label = if (partChosen) {
        stringResource(R.string.video_editor_scope_part, partNumber)
    } else {
        stringResource(R.string.video_editor_scope_whole)
    }
    EditorChip(
        label,
        { onChoose(if (partChosen) ScopeChoice.WHOLE else ScopeChoice.SELECTED_PART) },
        modifier.semantics { role = Role.Button },
        behavior = ControlBehavior.Choice(partChosen),
        state = label,
        size = ChipSize.COMPACT_WITH_SYSTEM_TARGET,
    )
}
