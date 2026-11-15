// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.StoragePreflight
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.videoeditor.output.OutputSummary
import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.testing.originalOutput
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.PixelEffectBlocker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveSheetModelTest {
    private val loading = Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses)
    private val summary = OutputSummary(ShortSide(1_080), FrameRate(30), VideoCodec.AVC)

    @Test
    fun blockersNameTheSourceTheOtherExportAndTheToolReasonsInOrder() {
        val other = ExportProgress.STARTING.copy(shown = 0.42f)

        assertEquals(
            SaveAvailability.Blocked(
                listOf(
                    SaveBlocker.Source(UnsupportedContent.SUBTITLES),
                    SaveBlocker.AnotherExport(other),
                    SaveBlocker.Tool(loading),
                ),
            ),
            SaveAvailability.of(UnsupportedContent.SUBTITLES, other, listOf(loading)),
        )
        assertEquals(SaveAvailability.Allowed, SaveAvailability.of(null, null, emptyList()))
    }

    @Test
    fun theStorageShareIsTheEstimatedPartOfTheFreeStorage() {
        assertEquals(0.25f, writable(free = 1_000.mebibytes, size = 250.mebibytes).storageShare, 0.0001f)
        assertEquals(1f, writable(free = 1_000.mebibytes, size = 2_000.mebibytes).storageShare, 0f)
        assertEquals(1f, writable(free = ByteSize.ZERO, size = 250.mebibytes).storageShare, 0f)
        assertEquals(0f, writable(free = 1_000.mebibytes, size = ByteSize.ZERO).storageShare, 0f)
    }

    @Test
    fun theNeededStorageIsNamedOnlyWhileItIsMoreThanWhatIsFree() {
        val short = writable(free = 1.mebibytes, size = 120.mebibytes)

        assertNull(writable(free = 1_000.mebibytes, size = 120.mebibytes).needed)
        assertEquals(short.preflight.required, short.needed)
    }

    @Test
    fun saveIsBlockedByTheFirstReasonInTheOrderOfTheSheet() {
        val roomy = model(writable(free = 1_000.mebibytes, size = 120.mebibytes))

        assertNull(roomy.block)
        assertTrue(roomy.canSave)
        assertEquals(SaveBlock.STORAGE_SHORT, model(writable(free = 1.mebibytes, size = 120.mebibytes)).block)
        val held = roomy.copy(availability = SaveAvailability.Blocked(listOf(SaveBlocker.Tool(loading))))
        assertEquals(SaveBlock.HELD, held.block)
        assertEquals(SaveBlock.RESOLVING, model(SheetOutput.Resolving(previous = null)).block)
        assertEquals(
            SaveBlock.UNSUPPORTED_OUTPUT,
            model(SheetOutput.Unwritable(OutputPreset.Custom(), summary, remedies = emptyList())).block,
        )
        assertFalse(model(SheetOutput.Resolving(previous = null)).canSave)
    }

    @Test
    fun theFooterStatesNoReasonThatTheSheetShowsAboveIt() {
        assertFalse(SaveBlock.STORAGE_SHORT.inFooter)
        assertFalse(SaveBlock.UNSUPPORTED_OUTPUT.inFooter)
        assertTrue(SaveBlock.HELD.inFooter)
        assertTrue(SaveBlock.RESOLVING.inFooter)
    }

    @Test
    fun aPlanWithoutPixelWorkNeedsNoEffectsWarningAndBadgesAppearOnce() {
        val facts = twoSecondFacts()
        val planner = RenderPlanner(facts.wholeDocument(), facts, ModuleRegistry(emptyList()))
        val plan = planner.plan(PlanTarget.Preview, LoudnessLookup.PENDING)
        val tools = listOf(EditorSaveBadge.HDR_CONVERSION)

        assertEquals(tools, saveBadges(tools, pixelPasses = false, plan))
        assertEquals(tools, saveBadges(tools + tools, pixelPasses = true, plan))
    }

    private fun writable(free: ByteSize, size: ByteSize) = SheetOutput.Writable(
        summary,
        size = size,
        free = free,
        preflight = StoragePreflight.check(free, size),
        timeNeeded = null,
        route = ExportRoute.ENCODE,
        resolution = twoSecondFacts().originalOutput(),
        custom = OutputPreset.Custom(),
    )

    private fun model(output: SheetOutput) = SaveSheetModel(
        output,
        OutputPreset.Original,
        SaveAvailability.Allowed,
        rows = emptyList(),
        notes = emptyList(),
        badges = emptyList(),
    )
}
