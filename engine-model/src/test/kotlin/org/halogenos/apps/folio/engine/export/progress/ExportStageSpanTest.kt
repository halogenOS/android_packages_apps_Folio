// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import org.halogenos.apps.folio.engine.preview.playback.SteppedClock
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportStageSpanTest {
    private val meter = ExportMeter(mapOf(ExportStage.VIDEO to 30L), SteppedClock())

    @Test
    fun positionsOutsideTheSpanAreClampedAndNeverMoveBack() {
        val span = ExportStageSpan(meter, ExportStage.VIDEO, total = 10)

        span.reach(4)
        span.reach(2)
        assertEquals(4L, done())
        span.reach(15)
        assertEquals(10L, done())
    }

    @Test
    fun spansOfOneStageAddUpToTheirTotals() {
        val decoded = ExportStageSpan(meter, ExportStage.VIDEO, total = 20)
        val encoded = ExportStageSpan(meter, ExportStage.VIDEO, total = 10)

        decoded.finish()
        encoded.advance(3)
        assertEquals(23L, done())
        encoded.finish()
        assertEquals(30L, done())
    }

    @Test
    fun aRestartRecountsTheWorkKeptAndCountsTheRerunFromItsStart() {
        val kept = ExportStageSpan(meter, ExportStage.VIDEO, total = 20)
        val rerun = ExportStageSpan(meter, ExportStage.VIDEO, total = 10)
        kept.reach(20)
        rerun.reach(6)

        meter.restart(ExportStage.VIDEO, ExportRestartReason.ENCODER, total = 30)
        kept.recount()
        rerun.startOver()
        rerun.reach(2)

        assertEquals(22L, done())
        assertEquals(28L, meter.snapshot().work.getValue(ExportStage.VIDEO).processedUnits)
    }

    @Test
    fun skippedUnitsCountAsDoneWithoutCountingAsProcessed() {
        val proof = ExportStageSpan(meter, ExportStage.VIDEO, total = 10)
        proof.reach(3)

        proof.skipRemaining()

        assertEquals(10L, done())
        assertEquals(3L, meter.snapshot().work.getValue(ExportStage.VIDEO).processedUnits)
    }

    private fun done(): Long = meter.snapshot().units(ExportStage.VIDEO).done
}
