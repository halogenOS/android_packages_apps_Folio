// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.graphics.ImageFormat
import android.media.Image
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.PlaneOffset
import org.halogenos.apps.folio.gpu.StridedPlane
import org.halogenos.apps.folio.gpu.YuvPlane
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.yuv420Chroma

private const val CHROMA_SUBSAMPLING = 2

class VisiblePlane(val plane: StridedPlane, val origin: PlaneOffset, val size: PixelSize)

fun Image.visiblePlanes(size: PixelSize): List<VisiblePlane> {
    require(format == ImageFormat.YUV_420_888) { "Only 4:2:0 images hold YUV planes, not format $format" }
    val crop = cropRect
    require(PixelSize(crop.width(), crop.height()) == size) { "The image shows $crop, and the planes are of $size" }
    require(size.hasEvenSides && crop.left % 2 == 0 && crop.top % 2 == 0) { "The image shows $crop of 4:2:0 planes" }
    return planes.mapIndexed { index, plane ->
        val scale = if (index == 0) 1 else CHROMA_SUBSAMPLING
        VisiblePlane(
            StridedPlane(plane.buffer, plane.rowStride, plane.pixelStride),
            PlaneOffset(crop.left / scale, crop.top / scale),
            if (index == 0) size else size.yuv420Chroma,
        )
    }
}

private val YuvPlane.strided: StridedPlane get() = StridedPlane(samples, rowStride = size.width, pixelStride = 1)

fun YuvPlanes.copyFrom(image: Image) =
    image.visiblePlanes(size).zip(planes).forEach { (visible, plane) ->
        visible.plane.copyTo(plane.strided, visible.size, from = visible.origin)
    }

fun YuvPlanes.copyInto(image: Image): Int {
    planes.zip(image.visiblePlanes(size)).forEach { (plane, visible) ->
        plane.strided.copyTo(visible.plane, visible.size, to = visible.origin)
    }
    return samples
}
