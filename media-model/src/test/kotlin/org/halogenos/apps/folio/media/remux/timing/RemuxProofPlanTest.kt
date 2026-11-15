// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux.timing

import org.junit.Assert.assertEquals
import org.junit.Test

class RemuxProofPlanTest {
    private val reordered = samples(
        longArrayOf(0, 300, 100, 200, 400, 700, 500, 600, 900, 1_000),
        syncTimes = longArrayOf(0, 400, 700, 900),
    )

    @Test
    fun aReorderedSpanUsesEarlierContextAndStopsBeforeTheNextSync() {
        val source = samples(longArrayOf(0, 300, 100, 200, 400, 700, 500, 600, 900), longArrayOf(0, 400, 700))

        val proof = RemuxProofPlan.source(timeline(400L to 900L), source).single()

        assertEquals(RemuxProofSpan(400, 0, 700, listOf(400L, 500L, 600L)), proof)
    }

    @Test
    fun aStreamWithoutReorderingProvesOneFramePastAnEndOffItsSyncSamples() {
        val source = samples(LongArray(10) { it * 100L }, syncTimes = longArrayOf(0, 500))

        val proofs = RemuxProofPlan.source(timeline(0L to 450L), source)

        assertEquals(450L, proofs.single().inputEndUs)
        assertEquals(listOf(0L), proofs.single().expectedTimesUs)
        assertEquals(2L, proofs.decodedFrames)
    }

    @Test
    fun aResultProofUsesMappedTimesAndResultSyncSamples() {
        val proofs = RemuxProofPlan.result(timeline(400L to 700L, 900L to 1_000L), reordered)

        assertEquals(2, proofs.size)
        assertEquals(listOf(0L), proofs[0].expectedTimesUs)
        assertEquals(300L, proofs[0].inputEndUs)
        assertEquals(300L, proofs[1].startUs)
        assertEquals(0L, proofs[1].contextStartUs)
        assertEquals(listOf(300L), proofs[1].expectedTimesUs)
    }

    @Test
    fun validationUnitsCountCopiedSamplesAndBothStartupDecodes() {
        val source = samples(LongArray(10) { it * 100L }, syncTimes = longArrayOf(0, 500))

        assertEquals(7L, RemuxProofPlan.validationUnits(timeline(0L to 450L), source))
        assertEquals(8L, RemuxProofPlan.validationUnits(timeline(400L to 700L, 900L to 1_000L), reordered))
    }

    @Test
    fun validationUnitsMatchTheProofOfAWrittenTrimmedResult() {
        val cut = timeline(400_000L to 700_000L)
        val source = samples(
            longArrayOf(0, 300_000, 100_000, 200_000, 400_000, 700_000, 600_000, 500_000, 900_000),
            syncTimes = longArrayOf(0, 400_000, 700_000, 900_000),
        )
        val written = samples(longArrayOf(0, 200_000, 100_000), syncTimes = longArrayOf(0))

        val writtenUnits = written.times.size + RemuxProofPlan.writtenResult(cut, written).decodedFrames

        assertEquals(9L, writtenUnits)
        assertEquals(RemuxProofPlan.validationUnits(cut, source), writtenUnits)
    }

    @Test
    fun writtenProofsFollowSamplesTheContainerMovedWithinItsTolerance() {
        val written = samples(longArrayOf(0, 1_000, 2_000, 2_950, 4_000, 5_000), syncTimes = longArrayOf(0, 2_950))

        val proofs = RemuxProofPlan.writtenResult(timeline(0L to 3_000L, 4_000L to 7_000L), written)

        assertEquals(listOf(0L, 2_950L), proofs.map { it.startUs })
        assertEquals(listOf(listOf(0L), listOf(2_950L)), proofs.map { it.expectedTimesUs })
    }
}
