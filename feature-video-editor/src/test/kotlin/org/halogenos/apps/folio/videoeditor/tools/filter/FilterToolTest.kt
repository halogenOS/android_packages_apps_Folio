// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.filter

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterToolTest {
    private val facts = twoSecondFacts()
    private val plain = facts.wholeDocument()
    private val part = plain.cuts.partAt(SourceTime.START)
    private val partScope = plain.cuts.partScope(part.start)

    @Test
    fun filterBadgesOnlyPartsWithTheirOwnState() {
        val tool = FilterTool()
        val registry = ModuleRegistry(tool.modules)
        val edited = plain.with(FilterModule, partScope, FilterState(FilterStyle.FADED))
        assertFalse(tool.contributions(facts.contextOf(plain, registry)).partBadge(part))
        val contributions = tool.contributions(facts.contextOf(edited, registry))
        assertTrue(contributions.partBadge(part))
        assertTrue(contributions.compare)
    }

    @Test
    fun previewTilesUseTheChosenScope() {
        val whole = filterPreviewDocument(plain, EditScope.Whole, FilterStyle.COOL)
        val scoped = filterPreviewDocument(plain, partScope, FilterStyle.WARM)
        assertEquals(FilterStyle.COOL, whole.modules.effective(FilterModule, EditScope.Whole).style)
        assertEquals(FilterStyle.WARM, scoped.modules[FilterModule, partScope]?.style)
        assertNull(scoped.modules[FilterModule, EditScope.Whole])
    }
}
