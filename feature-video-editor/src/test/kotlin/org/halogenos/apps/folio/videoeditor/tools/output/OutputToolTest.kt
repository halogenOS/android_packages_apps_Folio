// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import org.halogenos.apps.folio.edit.output.BitrateAdvice
import org.halogenos.apps.folio.edit.video.BitRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutputToolTest {
    private fun advice(firstKbps: Long, lastKbps: Long, stepKbps: Long): BitrateAdvice {
        val first = BitRate.ofKbps(firstKbps)
        return BitrateAdvice(recommended = first, range = first..BitRate.ofKbps(lastKbps), BitRate.ofKbps(stepKbps))
    }

    @Test
    fun theBitrateRulerEndsOnTheLastWholeStepInsideTheEncoderRange() {
        val scale = requireNotNull(advice(firstKbps = 1_000, lastKbps = 20_999, stepKbps = 500).rulerScale())

        assertEquals(1_000..20_500, scale.range)
        assertEquals(500, scale.step)
        assertEquals(1.5f, scale.shown(1_500))
    }

    @Test
    fun aRangeShorterThanOneStepHasNoRuler() {
        assertNull(advice(firstKbps = 1_000, lastKbps = 1_400, stepKbps = 500).rulerScale())
    }
}
