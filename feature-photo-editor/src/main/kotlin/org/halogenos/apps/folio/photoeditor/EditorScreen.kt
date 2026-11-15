// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.photoeditor.save.SaveState
import org.halogenos.apps.folio.ui.controls.CompareButton

@Composable
internal fun EditorScreen(edit: PhotoEdit) {
    val history by edit.history.collectAsStateWithLifecycle()
    val saveState by edit.saveState.collectAsStateWithLifecycle()
    val notices by edit.notices.collectAsStateWithLifecycle()
    val section by edit.section.collectAsStateWithLifecycle()
    val textPlacement by edit.textPlacement.collectAsStateWithLifecycle()
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var comparing by remember { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    val enabled = saveState != SaveState.Saving
    val recipe = history.current
    fun close() {
        edit.commitGestures()
        if (edit.hasChanges()) discarding = true else edit.close()
    }
    BackHandler {
        when {
            !enabled -> Unit
            panelOpen -> panelOpen = false
            else -> close()
        }
    }
    val compare = @Composable { CompareButton(enabled, comparing) { comparing = it } }
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        EditorHeader(edit, history, saveState, onClose = ::close)
        EditorWorkspace(
            modifier = Modifier.weight(1f),
            photo = { modifier -> EditorPhoto(edit, recipe, section, comparing, enabled, modifier) },
            controls = {
                (saveState as? SaveState.Failed)?.let { EditorNotice(it.failure.message(edit.destination)) }
                notices.forEach { EditorNotice(it.message) }
                when (section) {
                    EditorSection.ADJUST -> AdjustControls(edit, recipe, enabled, compare)
                    EditorSection.FILTERS -> FilterControls(edit, recipe, enabled, compare)
                    EditorSection.CROP -> CropControls(edit, recipe, enabled, panelOpen, { panelOpen = it }, compare)
                    EditorSection.MARKUP -> MarkupControls(edit, enabled, panelOpen, { panelOpen = it }, compare)
                }
            },
            tabs = {
                EditorTabs(section, enabled) {
                    panelOpen = false
                    comparing = false
                    edit.selectSection(it)
                }
            },
        )
    }
    textPlacement?.let { placement ->
        TextDialog(onApply = { edit.addText(placement, it) }, onClose = edit::dismissText)
    }
    if (discarding) {
        DiscardDialog(
            onDiscard = {
                discarding = false
                edit.close()
            },
            onKeep = { discarding = false },
        )
    }
}

@Composable
private fun EditorNotice(@StringRes message: Int) {
    Text(
        stringResource(message),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}
