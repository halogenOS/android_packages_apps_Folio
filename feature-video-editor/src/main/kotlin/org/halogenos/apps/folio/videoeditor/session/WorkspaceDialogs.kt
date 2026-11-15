// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.core.video.SourceTime

internal sealed interface WorkspaceDialog {
    data object Sections : WorkspaceDialog

    data object ExactTimes : WorkspaceDialog

    data class TypeTime(val from: SourceTime) : WorkspaceDialog
}

internal class WorkspaceDialogs {
    private val mutableShown = MutableStateFlow<WorkspaceDialog?>(null)

    val shown: StateFlow<WorkspaceDialog?> = mutableShown.asStateFlow()

    fun show(dialog: WorkspaceDialog) {
        mutableShown.value = dialog
    }

    fun close() {
        mutableShown.value = null
    }
}
