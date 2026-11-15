// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls.crop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.fractionInFixedPoint
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.geometry.CropCorner
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.history.EditGesture
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.fittedInside

private const val SHADE_ALPHA = 0.55f
private const val GRID_ALPHA = 0.5f
private const val THIRDS = 3
private val cornerReach = 40.dp
private val cornerDot = 5.dp
private val lineWidth = 1.dp

private fun Rect.at(x: Int, y: Int) =
    Offset(left + width * x / FIXED_POINT_UNIT, top + height * y / FIXED_POINT_UNIT)

private fun Rect.of(region: CropRegion) = Rect(at(region.left, region.top), at(region.right, region.bottom))

private fun Rect.corner(region: CropRegion, corner: CropCorner) =
    at(if (corner.movesLeft) region.left else region.right, if (corner.movesTop) region.top else region.bottom)

private fun Rect.fixedX(x: Float) = ((x - left) / width).fractionInFixedPoint()

private fun Rect.fixedY(y: Float) = ((y - top) / height).fractionInFixedPoint()

@Composable
fun CropFrame(image: Size, crop: CropRegion, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val picture = image.fittedInside(size)
        val cropped = picture.of(crop)
        val grid = Color.White.copy(alpha = GRID_ALPHA)
        val shade = Color.Black.copy(alpha = SHADE_ALPHA)
        drawRect(shade, picture.topLeft, Size(picture.width, cropped.top - picture.top))
        drawRect(shade, Offset(picture.left, cropped.bottom), Size(picture.width, picture.bottom - cropped.bottom))
        drawRect(shade, Offset(picture.left, cropped.top), Size(cropped.left - picture.left, cropped.height))
        drawRect(shade, Offset(cropped.right, cropped.top), Size(picture.right - cropped.right, cropped.height))
        drawRect(Color.White, cropped.topLeft, cropped.size, style = Stroke(lineWidth.toPx()))
        for (part in 1 until THIRDS) {
            val x = cropped.left + cropped.width * part / THIRDS
            val y = cropped.top + cropped.height * part / THIRDS
            drawLine(grid, Offset(x, cropped.top), Offset(x, cropped.bottom), lineWidth.toPx())
            drawLine(grid, Offset(cropped.left, y), Offset(cropped.right, y), lineWidth.toPx())
        }
        CropCorner.entries.forEach { drawCircle(Color.White, cornerDot.toPx(), picture.corner(crop, it)) }
    }
}

fun Modifier.cropDrags(
    image: Size,
    currentCrop: () -> CropRegion,
    currentAspect: () -> CropAspect,
    onCrop: (CropRegion) -> Unit,
    onGestureStart: () -> EditGesture?,
): Modifier = this.pointerInput(image) {
    val bounds = image.fittedInside(size.toSize())
    var corner: CropCorner? = null
    var start = CropRegion.FULL
    var moved = Offset.Zero
    var gesture: EditGesture? = null
    try {
        detectDragGestures(
            onDragStart = { at ->
                start = currentCrop()
                moved = Offset.Zero
                corner = CropCorner.entries.firstOrNull {
                    (bounds.corner(start, it) - at).getDistance() < cornerReach.toPx()
                }
                gesture = onGestureStart()
            },
            onDragEnd = { gesture?.commit() },
            onDragCancel = { gesture?.cancel() },
        ) { change, delta ->
            change.consume()
            moved += delta
            val x = bounds.fixedX(change.position.x)
            val y = bounds.fixedY(change.position.y)
            val shift = bounds.topLeft + moved
            val free = currentAspect() == CropAspect.FREEFORM
            onCrop(
                when (val dragged = corner) {
                    null -> start.move(bounds.fixedX(shift.x), bounds.fixedY(shift.y))
                    else -> if (free) start.resize(dragged, x, y) else start.resizeLocked(dragged, x, y)
                },
            )
        }
    } finally {
        gesture?.commit()
    }
}
