// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.engine.preview.playback.SteppedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportAggregatorTest {
    private val clock = SteppedClock()
    private val meter = ExportMeter(mapOf(ExportStage.VIDEO to 10L, ExportStage.CHECKING to 10L), clock)
    private val aggregator = ExportAggregator(meter, ExportStage.VIDEO, clock)

    @Test
    fun theEstimateWarmsUpBeforeItNamesATimeLeft() {
        assertEquals(ExportTimeLeft.Warming, aggregator.sample().timeLeft)
    }

    @Test
    fun theBarStopsShortOfTheEndUntilTheExportFinishes() {
        meter.advance(ExportStage.VIDEO, 10)
        meter.advance(ExportStage.CHECKING, 10)
        clock.pass(1.seconds)

        assertTrue(aggregator.sample().shown < 1f)
        meter.finish()
        assertEquals(1f, aggregator.sample().shown)
    }

    @Test
    fun aRestartNeverMovesTheBarBack() {
        meter.advance(ExportStage.VIDEO, 8)
        clock.pass(1.seconds)
        val before = aggregator.sample().shown

        meter.restart(ExportStage.VIDEO, ExportRestartReason.ENCODER, total = 40)
        clock.pass(1.seconds)
        val after = aggregator.sample()

        assertTrue(after.shown >= before)
        assertTrue(after.restarting)
    }

    @Test
    fun workWithoutAdvanceForTenSecondsShowsSlow() {
        meter.advance(ExportStage.VIDEO, 1)
        aggregator.sample()
        clock.pass(10.seconds)

        assertEquals(ExportTimeLeft.Slow, aggregator.sample().timeLeft)
    }
}
