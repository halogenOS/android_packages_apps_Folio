// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import kotlin.math.ceil
import kotlin.math.floor
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage

data class CanvasPass(val canvas: CanvasSpec, override val size: PixelSize) : PixelPass {
    override val stage: PixelStage get() = PixelStage.CANVAS
}

internal fun CanvasSpec.contentScale(content: PixelSize, frame: PixelSize): Double {
    val across = frame.width.toDouble() / content.width
    val down = frame.height.toDouble() / content.height
    val fitted = when (mode) {
        CanvasMode.FIT -> minOf(across, down)
        CanvasMode.FILL -> maxOf(across, down)
    }
    return fitted * placement.zoomPerMille / CanvasPlacement.UNZOOMED_PER_MILLE
}

internal fun CanvasSpec.placedIn(content: PixelSize, frame: PixelSize): CanvasSpec {
    val scale = contentScale(content, frame)
    return copy(
        placement = placement.copy(
            offsetX = clampedOffset(placement.offsetX, content.width * scale, frame.width),
            offsetY = clampedOffset(placement.offsetY, content.height * scale, frame.height),
        ),
    )
}

private fun clampedOffset(offset: Int, scaledContent: Double, frame: Int): Int {
    if (scaledContent < frame) return offset.coerceIn(-FIXED_POINT_UNIT / 2, FIXED_POINT_UNIT / 2)
    val halfExcess = (scaledContent - frame) * FIXED_POINT_UNIT / frame / 2
    return offset.coerceIn(ceil(-halfExcess).toInt(), floor(halfExcess).toInt())
}
