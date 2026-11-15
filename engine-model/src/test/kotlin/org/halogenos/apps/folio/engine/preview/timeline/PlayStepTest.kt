// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayStepTest {
    private val cut = cut(span(100, 300), span(300, 400), span(600, 800))

    @Test
    fun `a removed part leads to the next kept span and touching spans play on`() {
        assertEquals(PlayStep.Jump(SourceTime(100)), PlayStep.of(cut, SourceTime(0)))
        assertEquals(PlayStep.Until(SourceTime(300)), PlayStep.of(cut, SourceTime(100)))
        assertEquals(PlayStep.Until(SourceTime(400)), PlayStep.of(cut, SourceTime(300)))
        assertEquals(PlayStep.Jump(SourceTime(600)), PlayStep.of(cut, SourceTime(400)))
        assertEquals(PlayStep.Until(SourceTime(800)), PlayStep.of(cut, SourceTime(799)))
        assertEquals(PlayStep.End, PlayStep.of(cut, SourceTime(800)))
    }

    @Test
    fun `play starts at the next kept span and over from the first at the last frame`() {
        val last = SourceTime(750)
        assertNull(PlayStep.playStart(cut, SourceTime(200), lastFrame = last))
        assertEquals(SourceTime(600), PlayStep.playStart(cut, SourceTime(500), lastFrame = last))
        assertEquals(SourceTime(100), PlayStep.playStart(cut, SourceTime(750), lastFrame = last))
        assertNull(PlayStep.playStart(cut, SourceTime(750), lastFrame = null))
        assertEquals(SourceTime(100), PlayStep.playStart(cut, SourceTime(900), lastFrame = null))
    }
}
