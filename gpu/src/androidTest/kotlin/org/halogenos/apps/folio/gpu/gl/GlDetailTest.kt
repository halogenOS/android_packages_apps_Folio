// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.enhanceDetail
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.DetailPass
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.junit.Test

private const val SAMPLE_MASK = 0xff
private const val OPAQUE = 0xff000000.toInt()

class GlDetailTest {
    private val chart = argbImage(PixelSize(200, 200)) { x, y ->
        val red = (x * 37 + y * 17) and SAMPLE_MASK
        val green = (x * 11 + y * 43) and SAMPLE_MASK
        val blue = (x * 29 + y * 7) and SAMPLE_MASK
        OPAQUE or (red shl RgbChannel.RED.shift) or (green shl RgbChannel.GREEN.shift) or blue
    }

    private val strongest = Adjustment.entries.filter(Adjustment::detail).map { adjustment ->
        ColorState().with(adjustment, adjustment.fixedRange.last)
    }

    private val states = strongest +
        ColorState()
            .with(Adjustment.SHARPNESS, 7_000)
            .with(Adjustment.DEFINITION, 6_000)
            .with(Adjustment.NOISE_REDUCTION, 5_000)

    @Test
    fun detailControlsMatchTheCpuReferenceInRgba16f() = matchReference(WorkingFormat.RGBA16F)

    @Test
    fun detailControlsMatchTheCpuReferenceInRgba8() = matchReference(WorkingFormat.RGBA8)

    private val lightnessSumsPackedIn24Bits = SampleTolerance(maxSteps = 4, maxMeanSteps = 1.0)

    private fun matchReference(format: WorkingFormat) = assertRenderingMatchesReference(
        chart,
        format,
        states,
        lightnessSumsPackedIn24Bits,
        passes = { listOf(DetailPass(it)) },
        reference = { enhanceDetail(it) },
    )
}
