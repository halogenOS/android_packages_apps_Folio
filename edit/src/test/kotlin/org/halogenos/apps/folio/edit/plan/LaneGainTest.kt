// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaneGainTest {
    private val fadeIn = AudioProcessorSpec.Ramp(ResultInterval(ResultTime(0), ResultTime(1_000)), GainRamp.FADE_IN)
    private val doubled = AudioProcessorSpec.Ramp(
        ResultInterval(ResultTime(0), ResultTime(4_000)),
        GainRamp.steady(Gain(2_000)),
    )

    @Test
    fun theGainOfALaneMultipliesTheRampsThatCoverTheTime() {
        val graph = AudioGraphSpec(OriginalLane(listOf(fadeIn, doubled)), added = null)

        assertEquals(Gain(1_000), graph.gainAt(MixedLane.ORIGINAL, ResultTime(500)))
        assertEquals(Gain(2_000), graph.gainAt(MixedLane.ORIGINAL, ResultTime(2_000)))
        assertEquals(Gain.UNITY, graph.gainAt(MixedLane.ORIGINAL, ResultTime(5_000)))
    }

    @Test
    fun aMissingLaneIsSilent() {
        val graph = AudioGraphSpec(OriginalLane(emptyList()), added = null)

        assertEquals(Gain.SILENT, graph.gainAt(MixedLane.ADDED, ResultTime(0)))
    }

    @Test
    fun onlyAnUntouchedOriginalLaneLeavesTheAudioAsItIs() {
        assertTrue(AudioGraphSpec(OriginalLane(emptyList()), added = null).identity)
        assertFalse(AudioGraphSpec(OriginalLane(listOf(fadeIn)), added = null).identity)
    }
}
