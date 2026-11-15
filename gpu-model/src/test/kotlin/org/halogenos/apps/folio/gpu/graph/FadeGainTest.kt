// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.video.Fades
import org.junit.Assert.assertEquals
import org.junit.Test

class FadeGainTest {
    private val last = ResultTime(2_000_000)

    private fun gain(fadeInUs: Long = 0, fadeOutUs: Long = 0, timeUs: Long): Float =
        Fades(MediaDuration(fadeInUs), MediaDuration(fadeOutUs)).gainAt(FrameTime.Result(ResultTime(timeUs), last))

    @Test
    fun rampsAreLinearFromTheFirstFrameToTheLastFrame() {
        assertEquals(0f, gain(fadeInUs = 1_000_000, timeUs = 0), 1e-6f)
        assertEquals(0.5f, gain(fadeInUs = 1_000_000, timeUs = 500_000), 1e-6f)
        assertEquals(1f, gain(fadeInUs = 1_000_000, timeUs = 1_000_000), 1e-6f)
        assertEquals(0.5f, gain(fadeOutUs = 1_000_000, timeUs = 1_500_000), 1e-6f)
        assertEquals(0f, gain(fadeOutUs = 1_000_000, timeUs = 2_000_000), 1e-6f)
        assertEquals(0f, gain(fadeOutUs = 1_000_000, timeUs = 2_500_000), 1e-6f)
    }

    @Test
    fun overlappingRampsUseTheirMinimumAndSourceFramesHaveNoFade() {
        assertEquals(0.5f, gain(fadeInUs = 1_500_000, fadeOutUs = 1_500_000, timeUs = 750_000), 1e-6f)
        assertEquals(0.5f, gain(fadeInUs = 1_500_000, fadeOutUs = 1_500_000, timeUs = 1_250_000), 1e-6f)
        assertEquals(1f, gain(timeUs = 0), 0f)
        val fades = Fades(MediaDuration(1_000_000), MediaDuration(1_000_000))
        assertEquals(1f, fades.gainAt(FrameTime.Source), 0f)
    }
}
