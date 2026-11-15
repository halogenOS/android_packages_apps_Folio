// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.RgbInput
import org.halogenos.apps.folio.gpu.testing.addRgb
import org.halogenos.apps.folio.gpu.testing.copied
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.rendered
import org.junit.Assert.assertTrue

class SampleTolerance(val maxSteps: Int, val maxMeanSteps: Double) {
    fun allows(difference: Difference): Boolean = difference.max <= maxSteps && difference.mean <= maxMeanSteps
}

fun <S> assertRenderingMatchesReference(
    chart: ArgbImage,
    format: WorkingFormat,
    states: List<S>,
    tolerance: SampleTolerance,
    passes: (S) -> List<PixelPass>,
    reference: ArgbImage.(S) -> Unit,
) {
    val shown = onGl { RgbInput(this, chart).use { input -> states.map { rendered(input, format, passes(it)) } } }
    states.zip(shown).forEach { (state, image) ->
        val difference = Difference().apply { addRgb(chart.copied().apply { reference(state) }, image) }
        assertTrue("$state in $format differs $difference", tolerance.allows(difference))
    }
}
