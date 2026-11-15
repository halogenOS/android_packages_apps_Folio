// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.render

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.dsp.extensions.android.graphics.toArgbImage
import org.halogenos.apps.folio.dsp.image.PhotoPipeline
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.pixelSize
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.toBitmap
import org.halogenos.apps.folio.photoeditor.extensions.org.halogenos.apps.folio.edit.geometry.toMatrix
import org.halogenos.apps.folio.ui.edit.AnnotationLayout
import org.halogenos.apps.folio.ui.edit.drawAnnotations

suspend fun Bitmap.edited(recipe: PhotoRecipe): Bitmap = withContext(Dispatchers.Default) {
    val frame = pixelSize
    val placement = ProjectiveGeometry.create(frame.width, frame.height, recipe.geometryRecipe)
    PhotoPipeline.render(recipe, toArgbImage()).toBitmap().also { result ->
        Canvas(result).apply {
            concat(placement.sourceToOutput.toMatrix())
            drawAnnotations(recipe.markup.annotations, AnnotationLayout(frame))
        }
    }
}
