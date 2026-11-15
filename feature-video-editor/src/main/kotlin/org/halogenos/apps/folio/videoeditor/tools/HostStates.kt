// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleState

@Composable
internal fun ToolHost.collectPreviewOperable(): Boolean =
    transport?.state?.collectAsState()?.value?.health?.operable == true

@Composable
internal fun <S : ModuleState> ToolHost.collectScopedState(module: EditModule<S>): S {
    val shown by document.collectAsState()
    val chosen by scope.collectAsState()
    return shown.modules.effective(module, chosen)
}

@Composable
internal fun <S : ModuleState> ToolHost.collectWholeState(module: EditModule<S>): S {
    val shown by document.collectAsState()
    return shown.modules.effective(module, EditScope.Whole)
}

internal fun <S : ModuleState> ToolHost.updateScoped(module: EditModule<S>, change: (S) -> S) {
    val chosen = scope.value
    set(module, chosen, change(state(module, chosen)))
}

internal fun <S : ModuleState> ToolHost.updateWhole(module: EditModule<S>, change: (S) -> S) =
    set(module, EditScope.Whole, change(state(module, EditScope.Whole)))
