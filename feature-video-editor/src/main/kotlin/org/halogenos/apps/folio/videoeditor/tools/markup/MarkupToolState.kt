// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.tools.markup.MarkupAddition
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

internal class MarkupToolState {
    private val mutablePen = MutableStateFlow(MarkupPen())
    private val mutableSelection = MutableStateFlow<MarkupSelection?>(null)
    private val mutableDialog = MutableStateFlow<MarkupDialog?>(null)

    val pen: StateFlow<MarkupPen> = mutablePen.asStateFlow()
    val selection: StateFlow<MarkupSelection?> = mutableSelection.asStateFlow()
    val dialog: StateFlow<MarkupDialog?> = mutableDialog.asStateFlow()

    fun choose(action: MarkupAction) {
        mutablePen.update { it.copy(action = action) }
        mutableSelection.value = null
    }

    fun changePen(change: (MarkupPen) -> MarkupPen) = mutablePen.update(change)

    fun select(selection: MarkupSelection?) {
        mutableSelection.value = selection
    }

    fun open(dialog: MarkupDialog) {
        mutableDialog.value = dialog
    }

    fun closeDialog() {
        mutableDialog.value = null
    }

    fun deleteSelected(host: ToolHost) {
        val chosen = mutableSelection.value ?: return
        host.edit { it.withoutAnnotation(chosen) }
        mutableSelection.value = null
    }

    fun addText(host: ToolHost, target: MarkupDialog.Text, text: String) {
        val drawing = mutablePen.value.drawing(MarkupShape.TEXT, listOf(target.anchor), text)
        host.edit { document ->
            when (val addition = MarkupModule.add(document, target.scope, drawing)) {
                is MarkupAddition.Added -> addition.document
                is MarkupAddition.Refused -> document
            }
        }
    }
}
