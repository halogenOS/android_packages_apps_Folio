// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.edit.testing.LayerModule
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.trimmed
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDocumentTest {
    private val frames = FrameIndex.of(everySecond(10))
    private val video = VideoDocument(cutsOf(seconds(10)))

    private fun range(start: Long, end: Long) = EditScope.Part(sourceSpan(seconds(start), seconds(end)))

    private fun VideoDocument.split(timeUs: Long) =
        split(cuts.splitAt(frames, source(timeUs)) as SplitResult.Splits)

    private fun VideoDocument.with(scope: EditScope, value: Int, module: EditModule<Level> = LevelModule) =
        with(module, scope, Level(value))

    @Test
    fun `an empty document equals its defaults and is unchanged`() {
        assertFalse(video.changed)
        assertEquals(video, video.with(EditScope.Whole, 2_500))
        assertFalse(video.with(EditScope.Whole, 2_500).changed)
    }

    @Test
    fun `a module state alone changes the document`() {
        val edited = video.with(EditScope.Whole, 0)
        assertTrue(edited.changed)
        assertFalse(edited.cuts.changed)
    }

    @Test
    fun `a split gives both new parts the states of the part it divides`() {
        val edited = video.split(seconds(4))
            .with(range(4, 10), 1)
            .with(range(4, 10), 2, LayerModule)
            .with(range(0, 4), 3)
        val split = edited.split(seconds(7))
        for (part in listOf(range(4, 7), range(7, 10))) {
            assertEquals(Level(1), split.modules[LevelModule, part])
            assertEquals(Level(2), split.modules[LayerModule, part])
        }
        assertNull(split.modules[LevelModule, range(4, 10)])
        assertEquals(Level(3), split.modules[LevelModule, range(0, 4)])
        assertEquals(listOf(source(seconds(4)), source(seconds(7))), split.cuts.splits)
    }

    @Test
    fun `a split of a part without entries leaves the states alone`() {
        val edited = video.split(seconds(4)).with(range(0, 4), 1)
        assertEquals(edited.modules, edited.split(seconds(7)).modules)
    }

    @Test
    fun `part states survive remove restore and a trim that hides their part`() {
        val edited = video.split(seconds(4)).split(seconds(7)).with(range(4, 7), 1).with(range(7, 10), 2)
        val removed = edited.copy(cuts = edited.cuts.removing(range(4, 7).source))
        assertEquals(edited, removed.copy(cuts = removed.cuts.restore(range(4, 7).source)))
        val trimmed = edited.copy(cuts = edited.cuts.trimmed(0, seconds(6)))
        assertEquals(Level(2), trimmed.modules[LevelModule, range(7, 10)])
        assertEquals(edited, trimmed.copy(cuts = trimmed.cuts.trimmed(0, seconds(10))))
    }

    @Test
    fun `a part key that is not a part of the cuts is rejected`() {
        val states = ModuleStates.EMPTY.with(LevelModule, range(2, 4), Level(1))
        assertThrows(IllegalArgumentException::class.java) { VideoDocument(video.cuts, states) }
    }

    @Test
    fun `a forged split at an existing cut or outside the video is rejected`() {
        val cut = video.split(seconds(4)).with(range(4, 10), 1)
        for (timeUs in listOf(seconds(4), seconds(10))) {
            assertThrows(IllegalArgumentException::class.java) { cut.split(SplitResult.Splits(source(timeUs))) }
        }
    }

    @Test
    fun `hiding a module leaves the other modules and the cuts`() {
        val edited = video.split(seconds(4)).with(EditScope.Whole, 1).with(range(0, 4), 2, LayerModule)
        val hidden = edited.withoutModules(listOf(LevelModule))
        assertEquals(edited.cuts, hidden.cuts)
        assertFalse(hidden.modules.has(LevelModule))
        assertEquals(Level(2), hidden.modules[LayerModule, range(0, 4)])
    }
}
