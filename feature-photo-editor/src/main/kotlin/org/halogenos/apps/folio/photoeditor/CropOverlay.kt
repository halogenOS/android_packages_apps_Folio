// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.GeometryRecipe
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.ui.controls.crop.CropFrame
import org.halogenos.apps.folio.ui.controls.crop.cropDrags

@Composable
internal fun CropOverlay(edit: PhotoEdit, frame: PixelSize, uncropped: GeometryRecipe, geometry: GeometryState) {
    val image = remember(frame, uncropped) {
        val transform = ProjectiveGeometry.create(frame.width, frame.height, uncropped)
        Size(transform.width.toFloat(), transform.height.toFloat())
    }
    val label = stringResource(R.string.editor_crop)
    CropFrame(
        image,
        geometry.crop,
        Modifier.semantics { contentDescription = label }.cropDrags(
            image,
            currentCrop = { edit.history.value.current.geometry.crop },
            currentAspect = { edit.history.value.current.geometry.cropAspect },
            onCrop = { next -> edit.update { it.copy(geometry = it.geometry.withCrop(next)) } },
            onGestureStart = edit::beginGesture,
        ),
    )
}
