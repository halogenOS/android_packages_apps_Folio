// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.dsp.image.adjustTone
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.junit.Test

class GlFilterTest {
    private val filters = FilterStyle.entries.map { FilterState(style = it) }

    @Test
    fun filtersAtFullStrengthMatchTheCpuReferenceInRgba16f() = matchReference(WorkingFormat.RGBA16F)

    @Test
    fun filtersAtFullStrengthMatchTheCpuReferenceInRgba8() = matchReference(WorkingFormat.RGBA8)

    private fun matchReference(format: WorkingFormat) = assertRenderingMatchesReference(
        toneChart,
        format,
        filters,
        toneTolerance,
        passes = { listOf(TonePass(filter = it)) },
        reference = { adjustTone(ColorState(), it) },
    )
}
