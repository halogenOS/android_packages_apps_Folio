// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolContractTest {
    private val facts = twoSecondFacts()
    private val brighter = ColorState().with(Adjustment.EXPOSURE, Adjustment.EXPOSURE.fixedRange.last / 2)

    @Test
    fun aToolIsEditedOnceItsModuleHoldsAState() {
        val tool = object : VideoTool {
            override val key = object : ToolKey {}
            override val modules = listOf(ColorModule)
        }
        val plain = facts.wholeDocument()
        val adjusted = plain.with(ColorModule, EditScope.Whole, brighter)

        assertFalse(tool.edited(plain))
        assertTrue(tool.edited(adjusted))
    }

    @Test
    fun theResultOfAPlanWithoutPixelPassesIsNoPixelPlan() {
        val context = facts.contextOf(registry = ModuleRegistry(listOf(ColorModule)))

        assertFalse(context.pixelPlan)
        assertEquals(Availability.Available, context.pixelEffectAvailability())
    }

    @Test
    fun aRunningSaveRestrictsPixelEffects() {
        assertEquals(Availability.Restricted, facts.contextOf(saveBusy = true).pixelEffectAvailability())
    }
}
