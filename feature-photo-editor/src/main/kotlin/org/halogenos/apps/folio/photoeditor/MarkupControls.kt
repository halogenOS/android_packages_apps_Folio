// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.ChoiceStrip
import org.halogenos.apps.folio.ui.controls.ColorDialog
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.StrokeProperty

@Composable
internal fun MarkupControls(
    edit: PhotoEdit,
    enabled: Boolean,
    settingsOpen: Boolean,
    onSettings: (Boolean) -> Unit,
    compare: @Composable () -> Unit,
) {
    val pen by edit.pen.collectAsStateWithLifecycle()
    val selected by edit.selectedAnnotation.collectAsStateWithLifecycle()
    var property by rememberSaveable { mutableStateOf(StrokeProperty.WIDTH) }
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (settingsOpen) {
            ChoiceStrip(
                choices = StrokeProperty.entries,
                selected = property,
                enabled = enabled,
                description = R.string.editor_markup_settings,
                label = { it.label },
                onSelect = { property = it },
                modifier = Modifier.weight(1f),
                value = { if (it == property) rememberRulerNumber(it.scale, it.read(pen)) else null },
            )
            EditorAction(AppIcon.PALETTE, UiR.string.color, enabled) { choosingColor = true }
            EditorAction(AppIcon.CHECK, R.string.editor_done, enabled) { onSettings(false) }
        } else {
            ChoiceStrip(
                choices = MarkupAction.GROUPS.flatten(),
                selected = pen.action,
                enabled = enabled,
                description = R.string.editor_markup_tools,
                label = { it.label },
                onSelect = edit::chooseAction,
                modifier = Modifier.weight(1f),
            )
            EditorAction(AppIcon.SETTINGS, R.string.editor_markup_settings, enabled) { onSettings(true) }
            compare()
        }
        if (selected != null) {
            EditorAction(AppIcon.TRASH, R.string.editor_delete_annotation, enabled, edit::deleteSelected)
        }
    }
    if (settingsOpen) {
        AdjustmentRuler(
            key = property,
            value = property.read(pen),
            scale = property.scale,
            label = stringResource(property.label),
            enabled = enabled,
            onValueChange = { next -> edit.changePen { property.write(it, next) } },
            onGestureStart = null,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
    if (choosingColor) {
        ColorDialog(pen.color, onApply = { color -> edit.changePen { it.copy(color = color) } }) {
            choosingColor = false
        }
    }
}
