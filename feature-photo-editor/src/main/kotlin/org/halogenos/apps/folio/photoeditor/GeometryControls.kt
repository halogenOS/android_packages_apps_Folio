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
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.ui.controls.ChoiceStrip
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.scale

@Composable
internal fun CropControls(
    edit: PhotoEdit,
    recipe: PhotoRecipe,
    enabled: Boolean,
    aspectsOpen: Boolean,
    onAspects: (Boolean) -> Unit,
    compare: @Composable () -> Unit,
) {
    val geometry = recipe.geometry
    var adjustment by rememberSaveable { mutableStateOf(CropAdjustment.STRAIGHTEN) }
    if (aspectsOpen) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChoiceStrip(
                choices = CropAspect.entries,
                selected = geometry.cropAspect,
                enabled = enabled,
                description = R.string.editor_choose_aspect,
                label = { it.label },
                onSelect = edit::chooseAspect,
                modifier = Modifier.weight(1f),
            )
            EditorAction(AppIcon.CHECK, R.string.editor_done, enabled) { onAspects(false) }
        }
        return
    }
    val value = geometry[adjustment]
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ChoiceStrip(
            choices = CropAdjustment.entries,
            selected = adjustment,
            enabled = enabled,
            description = R.string.editor_crop_adjustments,
            label = { it.label },
            onSelect = {
                edit.commitGestures()
                adjustment = it
            },
            modifier = Modifier.weight(1f),
            value = { if (it == adjustment) rememberRulerNumber(it.scale, value) else null },
        )
        EditorAction(AppIcon.CROP, R.string.editor_choose_aspect, enabled) { onAspects(true) }
        compare()
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AdjustmentRuler(
            key = adjustment,
            value = value,
            scale = adjustment.scale,
            label = stringResource(adjustment.label),
            enabled = enabled,
            onValueChange = { next -> edit.update { it.copy(geometry = it.geometry.with(adjustment, next)) } },
            onGestureStart = edit::beginGesture,
            modifier = Modifier.weight(1f),
        )
        EditorAction(AppIcon.ROTATE, R.string.editor_rotate, enabled) { edit.update(PhotoRecipe::turned) }
        EditorAction(AppIcon.FLIP_HORIZONTAL, R.string.editor_flip_horizontal, enabled) {
            edit.update { it.copy(geometry = it.geometry.flippedHorizontally()) }
        }
        EditorAction(AppIcon.FLIP_VERTICAL, R.string.editor_flip_vertical, enabled) {
            edit.update { it.copy(geometry = it.geometry.flippedVertically()) }
        }
    }
}
