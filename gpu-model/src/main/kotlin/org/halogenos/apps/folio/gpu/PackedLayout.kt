// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize

data class PackedRegion(val left: Int, val top: Int, val texels: Int, val rows: Int)

data class PackedLayout(val frame: PixelSize) {
    init {
        require(frame.hasEvenSides) { "4:2:0 frames have even sides, not ${frame.width} x ${frame.height}" }
    }

    val chroma = frame.yuv420Chroma

    val regions: List<PackedRegion> = texelsOf(chroma.width).let { chromaTexels ->
        listOf(
            PackedRegion(left = 0, top = 0, texels = texelsOf(frame.width), rows = frame.height),
            PackedRegion(left = 0, top = frame.height, texels = chromaTexels, rows = chroma.height),
            PackedRegion(left = chromaTexels, top = frame.height, texels = chromaTexels, rows = chroma.height),
        )
    }

    val packed = PixelSize(regions.maxOf { it.left + it.texels }, regions.maxOf { it.top + it.rows })

    fun unpack(bytes: ByteBuffer, planes: YuvPlanes) {
        require(planes.size == frame) { "The planes are of ${planes.size}, and the layout is of $frame" }
        val rowBytes = packed.width * SAMPLES_PER_TEXEL
        planes.planes.zip(regions).forEach { (plane, region) ->
            val target = plane.samples.duplicate().apply { clear() }
            val source = bytes.duplicate()
            for (row in 0 until plane.size.height) {
                val start = bytes.position() + (region.top + row) * rowBytes + region.left * SAMPLES_PER_TEXEL
                source.clear()
                source.limit(start + plane.size.width)
                source.position(start)
                target.put(source)
            }
        }
    }

    private fun texelsOf(samples: Int) = (samples + SAMPLES_PER_TEXEL - 1) / SAMPLES_PER_TEXEL

    private companion object {
        const val SAMPLES_PER_TEXEL = 4
    }
}
