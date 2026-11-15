// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.engine.export.ASSET_BYTES
import org.halogenos.apps.folio.engine.export.FRAMES
import org.halogenos.apps.folio.engine.export.SOURCE_DURATION
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.originalSettings
import org.halogenos.apps.folio.engine.export.plan.ExportEstimate
import org.halogenos.apps.folio.engine.export.plan.ExportPlan
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportStageTotalsTest {
    private val facts = sourceFacts()
    private val resultUs = SOURCE_DURATION.us

    @Test
    fun aCopyChecksEveryTrackOverTheResultAndWritesTheSourceBytes() {
        val totals = totals(exportPlan(facts))

        assertEquals(1L, totals.units[ExportStage.PREPARING])
        assertEquals(0L, totals.units[ExportStage.VIDEO])
        assertEquals(resultUs * 2, totals.units[ExportStage.CHECKING])
        assertEquals(ASSET_BYTES, totals.units[ExportStage.FINISHING])
        assertEquals(ASSET_BYTES, totals.units[ExportStage.SAVING])
        assertNull(totals.units[ExportStage.ANALYSIS])
    }

    @Test
    fun anEncodeCountsEveryDecodedAndEveryEncodedFrameAndTheDecodedAndWrittenAudio() {
        val plan = exportPlan(facts, settings = originalSettings(facts).copy(videoBitrate = BitRate(3_000_000)))
        val totals = totals(plan)

        assertEquals(FRAMES * 2L, totals.units[ExportStage.VIDEO])
        assertEquals(SOURCE_DURATION.us + resultUs, totals.units[ExportStage.AUDIO])
        assertEquals(resultUs * 2, totals.units[ExportStage.CHECKING])
    }

    @Test
    fun aTimeIsEstimatedOnlyWithACostForEveryStageThatHasWork() {
        val videoCosts = ExportStageCosts(mapOf(ExportStage.VIDEO to 5.0))
        val withoutAudioWork = ExportStageTotals(mapOf(ExportStage.VIDEO to 10L, ExportStage.AUDIO to 0L))

        assertEquals(50L, withoutAudioWork.estimated(videoCosts)?.inWholeNanoseconds)
        assertNull(ExportStageTotals(mapOf(ExportStage.CHECKING to 1L)).estimated(videoCosts))
    }

    private fun totals(plan: ExportPlan): ExportStageTotals {
        val request = RenderRequest(facts.identity, plan, RenderedKind.VIDEO)
        return ExportStageTotals.of(plan, facts, ExportEstimate.of(request, facts, SourceContainer.MP4))
    }
}
