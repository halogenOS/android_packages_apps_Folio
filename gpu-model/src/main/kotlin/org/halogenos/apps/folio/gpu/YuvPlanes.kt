// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize

class YuvPlane internal constructor(val size: PixelSize) {
    val samples: ByteBuffer = ByteBuffer.allocateDirect(Math.toIntExact(size.pixels))
}

val PixelSize.yuv420Chroma: PixelSize get() = PixelSize(width / 2, height / 2)

val PixelSize.yuv420Samples: Long get() = pixels + yuv420Chroma.pixels * 2

class YuvPlanes(val size: PixelSize) {
    init {
        require(size.hasEvenSides) { "4:2:0 frames have even sides, not ${size.width} x ${size.height}" }
    }

    val chroma = size.yuv420Chroma
    val y = YuvPlane(size)
    val u = YuvPlane(chroma)
    val v = YuvPlane(chroma)

    val planes: List<YuvPlane> get() = listOf(y, u, v)

    val samples: Int get() = Math.toIntExact(size.yuv420Samples)
}
