// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.fade

import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.color.ColorToolKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FadeToolTest {
    @Test
    fun theFadeActionComparesAndWaitsWhileSaving() {
        val tool = FadeTool()
        val facts = twoSecondFacts()
        val contributions = tool.contributions(facts.contextOf())
        val restricted = tool.contributions(facts.contextOf(saveBusy = true))
        assertTrue(contributions.compare)
        assertEquals(Availability.Restricted, restricted.tabActions.getValue(ColorToolKey).single().availability)
    }
}
