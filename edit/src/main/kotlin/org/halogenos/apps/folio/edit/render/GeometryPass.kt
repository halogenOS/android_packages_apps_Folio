// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.halogenos.apps.folio.edit.geometry.GeometryOp
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.geometry.toRecipe
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat

data class GeometryPass(val outputToSource: ProjectiveMatrix, val source: PixelSize, override val size: PixelSize) :
    PixelPass {
    override val stage: PixelStage get() = PixelStage.GEOMETRY
}

internal fun geometryPass(video: TrackFormat.Video, operations: List<GeometryOp>): GeometryPass {
    val upright = video.rotation.takeIf { it != Rotation.DEGREES_0 }?.let(GeometryOp::Turn)
    val recipe = (listOfNotNull(upright) + operations).toRecipe()
    val transform = ProjectiveGeometry.create(video.width, video.height, recipe)
    return GeometryPass(transform.outputToSource, video.size, PixelSize(transform.width, transform.height))
}
