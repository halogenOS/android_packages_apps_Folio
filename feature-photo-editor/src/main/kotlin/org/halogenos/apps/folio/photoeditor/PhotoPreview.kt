// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.pixelSize
import org.halogenos.apps.folio.photoeditor.render.edited
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.fittedInside

private val coarsePreviewSides = listOf(384, 1024)

private class PreviewFrame(val recipe: PhotoRecipe, val image: ImageBitmap)

@Composable
internal fun EditorPhoto(
    edit: PhotoEdit,
    recipe: PhotoRecipe,
    section: EditorSection,
    comparing: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val longSide = maxOf(viewport.width, viewport.height)
    val shown = section.shown(recipe)
    val frame = rememberCoarseToSharpPreviewFrame(edit, longSide, shown)
    val original by produceState<ImageBitmap?>(null, edit, longSide) {
        if (longSide > 0) value = withContext(Dispatchers.Default) { edit.previews.fitting(longSide).asImageBitmap() }
    }
    val name = edit.file.name
    Box(
        modifier.clipToBounds().onSizeChanged { viewport = it }.semantics { name?.let { contentDescription = it } },
        contentAlignment = Alignment.Center,
    ) {
        (if (comparing) original else frame?.image)?.let { FittedImage(it) }
        if (longSide > 0 && enabled && !comparing) {
            val frameSize = edit.photo.pixelSize.scaledToFit(longSide)
            when (section) {
                EditorSection.CROP -> CropOverlay(edit, frameSize, shown.geometryRecipe, recipe.geometry)
                EditorSection.MARKUP -> MarkupOverlay(edit, frameSize, shown.geometryRecipe, recipe.markup)
                EditorSection.ADJUST, EditorSection.FILTERS -> Unit
            }
        }
        if (!comparing && frame?.recipe != shown) {
            val rendering = stringResource(R.string.editor_rendering)
            CircularProgressIndicator(Modifier.semantics { contentDescription = rendering })
        }
    }
}

@Composable
private fun rememberCoarseToSharpPreviewFrame(edit: PhotoEdit, longSide: Int, shown: PhotoRecipe): PreviewFrame? {
    val latest by rememberUpdatedState(shown)
    val frame by produceState<PreviewFrame?>(null, edit, longSide) {
        if (longSide == 0) return@produceState
        val sides = coarsePreviewSides.filter { it < longSide } + longSide
        snapshotFlow { latest }.collectLatest { recipe ->
            sides.forEach { side ->
                val base = withContext(Dispatchers.Default) { edit.previews.fitting(side) }
                value = PreviewFrame(recipe, base.edited(recipe).asImageBitmap())
            }
        }
    }
    return frame
}

@Composable
private fun FittedImage(image: ImageBitmap) {
    Canvas(Modifier.fillMaxSize()) {
        val target = Size(image.width.toFloat(), image.height.toFloat()).fittedInside(size)
        drawImage(
            image,
            dstOffset = IntOffset(target.left.roundToInt(), target.top.roundToInt()),
            dstSize = IntSize(target.width.roundToInt(), target.height.roundToInt()),
        )
    }
}
