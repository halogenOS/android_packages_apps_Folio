// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.engine.preview.playback.SteppedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportMeterTest {
    private val clock = SteppedClock()
    private val meter = ExportMeter(mapOf(ExportStage.VIDEO to 10L, ExportStage.AUDIO to 4L), clock)

    @Test
    fun concurrentWorkersLoseNoUnits() = runBlocking(Dispatchers.Default) {
        val workers = 8
        val unitsEach = 1_000
        val all = workers * unitsEach.toLong()
        val counted = ExportMeter(mapOf(ExportStage.VIDEO to all), clock)
        List(workers) { launch { repeat(unitsEach) { counted.advance(ExportStage.VIDEO) } } }.forEach { it.join() }

        assertEquals(ExportStageUnits(done = all, total = all), counted.snapshot().units(ExportStage.VIDEO))
    }

    @Test
    fun aRestartCountsTheStageFromZeroAtItsNewTotalAndKeepsTheProcessedUnits() {
        meter.advance(ExportStage.VIDEO, 4)

        meter.restart(ExportStage.VIDEO, ExportRestartReason.ENCODER, total = 12)
        val snapshot = meter.snapshot()
        assertEquals(ExportStageUnits(done = 0, total = 12), snapshot.units(ExportStage.VIDEO))
        assertEquals(4L, snapshot.work.getValue(ExportStage.VIDEO).processedUnits)
        assertEquals(listOf(ExportRestart(ExportStage.VIDEO, ExportRestartReason.ENCODER, 12)), snapshot.restarts)
    }

    @Test
    fun retriesAreRecordedWithoutRestartingTheStage() {
        meter.advance(ExportStage.VIDEO, 3)
        meter.retried(ExportStage.VIDEO, ExportRetryReason.OPERATING_RATE)

        val snapshot = meter.snapshot()
        assertEquals(listOf(ExportRetry(ExportStage.VIDEO, ExportRetryReason.OPERATING_RATE)), snapshot.retries)
        assertEquals(ExportStageUnits(done = 3, total = 10), snapshot.units(ExportStage.VIDEO))
    }

    @Test
    fun aTotalChangesOnlyBeforeTheFirstUnitOfItsStage() {
        meter.retotal(ExportStage.VIDEO, 20)
        meter.advance(ExportStage.VIDEO)

        assertEquals(20L, meter.snapshot().units(ExportStage.VIDEO).total)
        assertThrows(IllegalStateException::class.java) { meter.retotal(ExportStage.VIDEO, 30) }
    }

    @Test
    fun stagesMeasuredAtOnceShareTheWallTimeTheyOverlap() = runBlocking {
        meter.measure(ExportStage.VIDEO) {
            clock.pass(2.seconds)
            meter.measure(ExportStage.AUDIO) { clock.pass(1.seconds) }
        }

        val work = meter.snapshot().work
        assertEquals(3.seconds, work.getValue(ExportStage.VIDEO).elapsed)
        assertEquals(1.seconds, work.getValue(ExportStage.AUDIO).elapsed)
        assertEquals(2.seconds + 500.milliseconds, work.getValue(ExportStage.VIDEO).wallShare)
        assertEquals(500.milliseconds, work.getValue(ExportStage.AUDIO).wallShare)
    }

    @Test
    fun measuringAStageAnnouncesItsStart() = runBlocking {
        meter.measure(ExportStage.AUDIO) {}

        assertEquals(ExportStage.AUDIO, meter.stageStarts.tryReceive().getOrNull())
    }

    @Test
    fun onlyTheFirstWorkloadNamesTheExport() {
        val first = ExportWorkload.Remuxed(ShortSide(1_080))
        meter.identify(first)
        meter.identify(ExportWorkload.Copied(ShortSide(720)))

        assertEquals(first, meter.snapshot().workload)
    }

    @Test
    fun theMeterIsCompleteOnlyOnceTheExportFinishes() {
        meter.advance(ExportStage.VIDEO, 10)
        meter.advance(ExportStage.AUDIO, 4)
        assertFalse(meter.snapshot().complete)

        meter.finish()
        assertTrue(meter.snapshot().complete)
    }
}
