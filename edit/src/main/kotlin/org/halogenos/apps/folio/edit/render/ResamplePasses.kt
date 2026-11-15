// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage

enum class Axis {
    HORIZONTAL,
    VERTICAL,
}

data class BoxHalving(override val size: PixelSize) : PixelPass {
    override val stage: PixelStage get() = PixelStage.RESAMPLE
}

data class Lanczos3(val axis: Axis, override val size: PixelSize) : PixelPass {
    override val stage: PixelStage get() = PixelStage.RESAMPLE
}

data class SharperUpscale(override val size: PixelSize) : PixelPass {
    override val stage: PixelStage get() = PixelStage.RESAMPLE
}

private const val MAX_LANCZOS_SHRINK = 4

fun resamplePasses(from: PixelSize, to: PixelSize, upscale: UpscaleFilter): List<PixelPass> = buildList {
    var size = from
    while (shrinksTooFar(size.width, to.width) || shrinksTooFar(size.height, to.height)) {
        size = PixelSize(halvedToward(size.width, to.width), halvedToward(size.height, to.height))
        add(BoxHalving(size))
    }
    val sharper = upscale == UpscaleFilter.SHARPER && (to.width > from.width || to.height > from.height)
    if (size.width != to.width && (!sharper || size.width > to.width)) {
        size = size.copy(width = to.width)
        add(Lanczos3(Axis.HORIZONTAL, size))
    }
    if (size.height != to.height && (!sharper || size.height > to.height)) {
        size = size.copy(height = to.height)
        add(Lanczos3(Axis.VERTICAL, size))
    }
    if (size != to) add(SharperUpscale(to))
}

private fun shrinksTooFar(from: Int, to: Int) = from.toLong() > to.toLong() * MAX_LANCZOS_SHRINK

private fun halvedToward(from: Int, to: Int) = if (shrinksTooFar(from, to)) from / 2 + from % 2 else from
