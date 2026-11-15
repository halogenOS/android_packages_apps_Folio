// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.dsp.image.adjustTone
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.junit.Test

val toneChart = argbImage(
    8,
    0xff000000.toInt(), 0xff808080.toInt(), 0xffffffff.toInt(), 0xffff0000.toInt(),
    0xff00ff00.toInt(), 0xff0000ff.toInt(), 0xff40a0c0.toInt(), 0xffc06020.toInt(),
)

val toneTolerance = SampleTolerance(maxSteps = 2, maxMeanSteps = 0.5)

class GlColorTest {
    private val extremes = Adjustment.entries.filterNot(Adjustment::detail).flatMap { adjustment ->
        listOf(adjustment.fixedRange.first, adjustment.fixedRange.last).map { ColorState().with(adjustment, it) }
    }

    @Test
    fun colorControlsMatchTheCpuReferenceInRgba16f() = matchReference(WorkingFormat.RGBA16F)

    @Test
    fun colorControlsMatchTheCpuReferenceInRgba8() = matchReference(WorkingFormat.RGBA8)

    private fun matchReference(format: WorkingFormat) = assertRenderingMatchesReference(
        toneChart,
        format,
        extremes,
        toneTolerance,
        passes = { listOf(TonePass(color = it)) },
        reference = { adjustTone(it, FilterState()) },
    )
}
