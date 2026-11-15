// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.speed

import java.util.Locale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.tools.speed.SpeedModule
import org.halogenos.apps.folio.edit.tools.speed.SpeedState
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.cut.CutToolKey
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedToolTest {
    private val facts = twoSecondFacts()
    private val oneSecondIn = SourceTime.START + MediaDuration.ofSeconds(1)
    private val split = facts.wholeDocument().let { document ->
        document.split(document.cuts.splitAt(facts.frames, oneSecondIn) as SplitResult.Splits)
    }
    private val secondPart = split.cuts.partScope(oneSecondIn)
    private val tool = SpeedTool()

    private fun contextWith(speed: SpeedState, scope: EditScope, rates: Boolean = true, saveBusy: Boolean = false) =
        facts.contextOf(split.with(SpeedModule, scope, speed), ModuleRegistry(listOf(SpeedModule)), saveBusy).copy(
            selection = secondPart.source,
            transport = TransportCapabilities(pixelPasses = true, audioGraph = true, rates = rates),
        )

    private fun speedAction(context: ToolContext) =
        tool.contributions(context).tabActions.getValue(CutToolKey).single()

    @Test
    fun aSpeedChangeStaysEditableWithoutPreviewRatesAndNotesItForTheSave() {
        val context = contextWith(SpeedState(Rate(200)), EditScope.Whole, rates = false)

        assertEquals(Availability.Available, tool.availability(context))
        assertEquals(listOf(SpeedSaveNote.PREVIEW_UNAVAILABLE), tool.contributions(context).saveNotes)
    }

    @Test
    fun aRunningSaveRestrictsTheSpeedAction() {
        val context = contextWith(SpeedState(Rate(200)), EditScope.Whole, saveBusy = true)

        assertEquals(Availability.Restricted, tool.availability(context))
        assertEquals(Availability.Restricted, speedAction(context).availability)
    }

    @Test
    fun theSpeedActionNeedsASelectedPart() {
        val context = contextWith(SpeedState(), EditScope.Whole).copy(selection = null)

        assertEquals(
            Availability.Unavailable(SpeedBlocker.NEEDS_PART),
            speedAction(context).availability,
        )
    }

    @Test
    fun aPartWithItsOwnRateHasABadgeAndShowsItsRate() {
        val contributions = tool.contributions(contextWith(SpeedState(Rate(150)), secondPart))
        val firstPart = split.cuts.partScope(SourceTime.START).source

        assertEquals(true, contributions.partBadge(secondPart.source))
        assertEquals(false, contributions.partBadge(firstPart))
        assertEquals(SpeedPartLabel(Rate(150)), contributions.partLabel(secondPart.source))
        assertEquals(null, contributions.partLabel(firstPart))
    }

    @Test
    fun theRulerDoublesTheRateEveryTwelveStepsWithinTheRateRange() {
        assertEquals(-24..24, speedRulerScale.range)
        assertEquals(Rate.NORMAL, rateAtRulerStep(0))
        assertEquals(Rate(200), rateAtRulerStep(12))
        assertEquals(Rate(50), rateAtRulerStep(-12))
        assertEquals(Rate(400), rateAtRulerStep(speedRulerScale.range.last))
        assertEquals(Rate(25), rateAtRulerStep(speedRulerScale.range.first))
        assertEquals(7, Rate(150).rulerStep)
    }

    @Test
    fun aRateReadsAsAFactorWithoutTrailingZeros() {
        assertEquals("2", Rate(200).factorText(Locale.US))
        assertEquals("1.5", Rate(150).factorText(Locale.US))
        assertEquals("0.25", Rate(25).factorText(Locale.US))
        assertEquals("1,5", Rate(150).factorText(Locale.GERMANY))
    }
}
