// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EstimateTest {
    @Test
    fun aDarkImageGetsTheFullExposureEstimate() {
        val dark = ArgbImage(8, 8).apply { repeat(64) { pixels.put(it, 0xff202020.toInt()) } }
        assertEquals(5_000, dark.estimateColor()?.get(Adjustment.EXPOSURE))
    }

    @Test
    fun anImageWithoutOpaquePixelsHasNoEstimate() {
        assertNull(ArgbImage(2, 2).estimateColor())
    }
}
