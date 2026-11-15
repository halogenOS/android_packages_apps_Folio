// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.GeometryTransform
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.photo.PhotoRecipe

object PhotoPipeline {
    suspend fun render(recipe: PhotoRecipe, consumed: ArgbImage): ArgbImage {
        consumed.enhanceDetail(recipe.color)
        currentCoroutineContext().ensureActive()
        consumed.adjustTone(recipe.color, recipe.filter)
        currentCoroutineContext().ensureActive()
        val placement = placement(recipe, PixelSize(consumed.width, consumed.height)) ?: return consumed
        return ArgbImage(placement.width, placement.height).also { consumed.warpInto(it, placement.outputToSource) }
    }

    fun heapBytes(recipe: PhotoRecipe, source: PixelSize): Long {
        val placed = placement(recipe, source)?.let { it.width.toLong() * it.height } ?: 0L
        return Math.multiplyExact(source.pixels + placed, Int.SIZE_BYTES.toLong())
    }

    private fun placement(recipe: PhotoRecipe, source: PixelSize): GeometryTransform? =
        recipe.geometryRecipe.takeIf { recipe.geometry.operations.isNotEmpty() }
            ?.let { ProjectiveGeometry.create(source.width, source.height, it) }
}
