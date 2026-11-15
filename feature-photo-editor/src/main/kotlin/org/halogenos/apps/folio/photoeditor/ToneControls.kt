// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.pixelSize
import org.halogenos.apps.folio.photoeditor.render.edited
import org.halogenos.apps.folio.ui.controls.ChoiceStrip
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.scale
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.strengthScale

private val filterTile = 48.dp

@Composable
internal fun AdjustControls(edit: PhotoEdit, recipe: PhotoRecipe, enabled: Boolean, compare: @Composable () -> Unit) {
    var adjustment by rememberSaveable { mutableStateOf(Adjustment.BRIGHTNESS) }
    val value = recipe.color[adjustment]
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ChoiceStrip(
            choices = Adjustment.entries,
            selected = adjustment,
            enabled = enabled,
            description = R.string.editor_adjustments,
            label = { it.label },
            onSelect = {
                edit.commitGestures()
                adjustment = it
            },
            modifier = Modifier.weight(1f),
            value = { if (it == adjustment) rememberRulerNumber(it.scale, value) else null },
        )
        compare()
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EditorAction(AppIcon.AUTO, R.string.editor_auto, enabled, edit::autoAdjust)
        AdjustmentRuler(
            key = adjustment,
            value = value,
            scale = adjustment.scale,
            label = stringResource(adjustment.label),
            enabled = enabled,
            onValueChange = { next -> edit.update { it.copy(color = it.color.with(adjustment, next)) } },
            onGestureStart = edit::beginGesture,
            modifier = Modifier.weight(1f),
        )
        EditorAction(AppIcon.RESTORE, R.string.editor_reset_adjustment, enabled && value != 0) {
            edit.update { it.copy(color = it.color.with(adjustment, 0)) }
        }
    }
}

@Composable
internal fun FilterControls(edit: PhotoEdit, recipe: PhotoRecipe, enabled: Boolean, compare: @Composable () -> Unit) {
    val tiles = rememberFilterTilesOverAdjustments(edit, recipe.color)
    val strip = stringResource(R.string.editor_filters)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).semantics { contentDescription = strip },
        ) {
            items(FilterStyle.entries) { style ->
                FilterTile(style, tiles[style], style == recipe.filter.style, enabled) {
                    edit.update { it.copy(filter = it.filter.copy(style = style)) }
                }
            }
        }
        compare()
    }
    AdjustmentRuler(
        key = FilterState::strength,
        value = recipe.filter.strength,
        scale = FilterState.strengthScale,
        label = stringResource(R.string.editor_filter_strength),
        enabled = enabled && recipe.filter.style != FilterStyle.ORIGINAL,
        onValueChange = { next -> edit.update { it.copy(filter = it.filter.copy(strength = next)) } },
        onGestureStart = edit::beginGesture,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun FilterTile(
    style: FilterStyle,
    preview: ImageBitmap?,
    chosen: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (chosen) colors.primaryContainer else colors.surfaceContainer)
            .heightIn(min = 48.dp)
            .selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(filterTile).clip(RoundedCornerShape(8.dp))) {
            preview?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop) }
        }
        Text(
            stringResource(style.label),
            color = if (chosen) colors.onPrimaryContainer else Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(4.dp),
        )
    }
}

@Composable
private fun rememberFilterTilesOverAdjustments(edit: PhotoEdit, color: ColorState): Map<FilterStyle, ImageBitmap> {
    val side = with(LocalDensity.current) { filterTile.roundToPx() }
    val tiles by produceState(emptyMap<FilterStyle, ImageBitmap>(), edit, side, color) {
        val frame = edit.photo.pixelSize
        val small = withContext(Dispatchers.Default) {
            edit.previews.fitting(Math.toIntExact(side.toLong() * frame.longSide / frame.shortSide))
        }
        value = FilterStyle.entries.associateWith { style ->
            small.edited(PhotoRecipe(color = color, filter = FilterState(style))).asImageBitmap()
        }
    }
    return tiles
}
