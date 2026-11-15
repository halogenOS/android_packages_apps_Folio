// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.color

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.AdjustmentSharing
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.PixelEffectBlocker
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorToolTest {
    private val facts = twoSecondFacts()
    private val registry = ModuleRegistry(listOf(ColorModule))
    private val part = facts.wholeDocument().cuts.partAt(SourceTime.START)

    @Test
    fun availabilityNamesRestrictedUnsupportedAndHdrPreviews() {
        val tool = ColorTool(CopiedRecipe(ClipboardState.Empty))
        val hdr = facts.withDecodedVideo(facts.video.copy(color = facts.video.color.copy(transfer = ColorTransfer.HLG)))
        val noPasses = TransportCapabilities(pixelPasses = false, audioGraph = true, rates = true)
        assertEquals(Availability.Restricted, tool.availability(facts.contextOf(saveBusy = true)))
        assertEquals(
            Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses),
            tool.availability(facts.contextOf().copy(transport = noPasses)),
        )
        assertEquals(
            Availability.Unavailable(PixelEffectBlocker.HdrWithoutPreviewPasses),
            tool.availability(hdr.contextOf().copy(transport = noPasses)),
        )
        assertEquals(Availability.Available, tool.availability(facts.contextOf()))
    }

    @Test
    fun contributionsCompareAndBadgeOnlyPartsWithTheirOwnState() {
        val tool = ColorTool(CopiedRecipe(ClipboardState.Empty))
        val plain = facts.wholeDocument()
        val edited = plain.with(
            ColorModule,
            plain.cuts.partScope(part.start),
            ColorState().with(Adjustment.TINT, 100),
        )
        assertFalse(tool.contributions(facts.contextOf(plain, registry), ClipboardState.Empty).partBadge(part))
        val contributions = tool.contributions(facts.contextOf(edited, registry), ClipboardState.Empty)
        assertTrue(contributions.partBadge(part))
        assertTrue(contributions.compare)
        assertEquals(ColorState(), edited.modules.effective(ColorModule, EditScope.Whole))
    }

    @Test
    fun pasteIsAvailableOnlyWithACopiedRecipe() {
        assertEquals(Availability.Available, pasteAvailability(ClipboardState.Holding(PhotoRecipe())))
        assertEquals(
            Availability.Unavailable(PasteBlocker.NOTHING_TO_PASTE),
            pasteAvailability(ClipboardState.Empty),
        )
    }

    private fun pasteAvailability(clipboard: ClipboardState): Availability =
        ColorTool(CopiedRecipe(clipboard)).contributions(facts.contextOf(), clipboard).moreItems
            .single { it.label == R.string.video_color_paste }.availability

    private class CopiedRecipe(state: ClipboardState) : AdjustmentSharing {
        override val clipboard: StateFlow<ClipboardState> = MutableStateFlow(state)

        override suspend fun copy(host: ToolHost) = Unit

        override suspend fun paste(host: ToolHost) = Unit
    }
}
