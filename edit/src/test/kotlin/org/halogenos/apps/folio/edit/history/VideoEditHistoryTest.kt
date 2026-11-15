// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.trimmed
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEditHistoryTest {
    private fun part(start: Long, end: Long) = sourceSpan(seconds(start), seconds(end))

    private val uncut = cutsOf(seconds(48))
    private val cut = uncut.splitting(seconds(16)).splitting(seconds(21))

    private fun history(cuts: VideoCuts = uncut) = VideoEditHistory(VideoDocument(cuts))

    private val VideoEditHistory.cuts: VideoCuts get() = document.cuts

    private val VideoEditHistory.now: HistoryState<VideoDocument> get() = state.value

    private fun VideoEditHistory.changeCuts(transform: (VideoCuts) -> VideoCuts) =
        change(document.copy(cuts = transform(cuts)))

    private fun VideoEditHistory.trimStart(start: Long) =
        changeCuts { it.trimmed(seconds(start), it.end.us) }

    private fun VideoDocument.level(value: Int, scope: EditScope = EditScope.Whole) =
        with(LevelModule, scope, Level(value))

    @Test
    fun `undo during a gesture is ignored so the gesture stays one entry`() {
        val history = history()
        val gesture = history.beginGesture()
        history.trimStart(1)
        assertFalse(history.now.canUndo)
        assertFalse(history.undo())
        history.trimStart(2)
        history.trimStart(3)
        gesture.commit()
        assertEquals(1, history.now.undo.size)
        assertEquals(source(seconds(3)), history.cuts.start)
        assertTrue(history.undo())
        assertEquals(uncut, history.cuts)
    }

    @Test
    fun `redo during a gesture is ignored and the gesture replaces it`() {
        val history = history()
        history.changeCuts { cut }
        history.undo()
        val gesture = history.beginGesture()
        assertFalse(history.now.canRedo)
        assertFalse(history.redo())
        history.trimStart(5)
        gesture.commit()
        assertFalse(history.now.canRedo)
        assertEquals(1, history.now.undo.size)
    }

    @Test
    fun `overlapping gestures form one entry that ends with the last of them`() {
        val history = history()
        val start = history.beginGesture()
        val end = history.beginGesture()
        history.trimStart(1)
        start.commit()
        assertFalse(history.now.canUndo)
        history.changeCuts { it.trimmed(seconds(1), seconds(40)) }
        history.trimStart(2)
        start.commit()
        end.commit()
        assertEquals(1, history.now.undo.size)
        assertTrue(history.undo())
        assertEquals(uncut, history.cuts)
    }

    @Test
    fun `cancelling a gesture restores the cuts and the selection`() {
        val history = history(cut)
        history.select(part(0, 16))
        val gesture = history.beginGesture()
        history.trimStart(18)
        assertNull(history.selection.value)
        gesture.cancel()
        assertEquals(cut, history.cuts)
        assertEquals(part(0, 16), history.selection.value)
        assertFalse(history.now.canUndo)
    }

    @Test
    fun `committing all gestures ends them and allows undo`() {
        val history = history()
        history.select(part(0, 48))
        val gesture = history.beginGesture()
        history.trimStart(4)
        history.commitGestures()
        assertTrue(history.now.canUndo)
        gesture.cancel()
        assertEquals(source(seconds(4)), history.cuts.start)
        assertEquals(1, history.now.undo.size)
    }

    @Test
    fun `remove and restore keep the part selected`() {
        val history = history(cut)
        history.select(part(16, 21))
        history.changeCuts { it.removing(part(16, 21)) }
        assertEquals(part(16, 21), history.selection.value)
        history.changeCuts { it.restore(part(16, 21)) }
        assertEquals(part(16, 21), history.selection.value)
        history.undo()
        assertEquals(part(16, 21), history.selection.value)
    }

    @Test
    fun `cutting the selected part selects its first half and merging clears it`() {
        val history = history(cut)
        history.select(part(21, 48))
        history.changeCuts { it.splitting(seconds(30)) }
        assertEquals(part(21, 30), history.selection.value)
        history.undo()
        assertNull(history.selection.value)
    }

    @Test
    fun `only existing parts can be selected`() {
        val history = history(cut)
        history.select(part(10, 16))
        assertNull(history.selection.value)
        history.select(part(0, 16))
        assertEquals(part(0, 16), history.selection.value)
        history.select(null)
        assertNull(history.selection.value)
    }

    @Test
    fun `a module change is one entry that undo removes with the cuts unchanged`() {
        val history = history(cut)
        val scope = EditScope.Part(part(16, 21))
        history.change(history.document.level(4_000, scope))
        assertEquals(1, history.now.undo.size)
        assertEquals(cut, history.cuts)
        assertTrue(history.undo())
        assertEquals(VideoDocument(cut), history.document)
        assertTrue(history.redo())
        assertEquals(Level(4_000), history.document.modules[LevelModule, scope])
    }

    @Test
    fun `a change to the default state is no change`() {
        val history = history()
        history.change(history.document.level(LevelModule.default.value))
        assertFalse(history.now.canUndo)
        assertEquals(VideoDocument(uncut), history.document)
    }

    @Test
    fun `a gesture over module states is one entry and cancelling restores them`() {
        val history = history()
        val gesture = history.beginGesture()
        for (value in 3_000..3_004) history.change(history.document.level(value))
        assertTrue(history.now.gestureActive)
        gesture.cancel()
        assertEquals(VideoDocument(uncut), history.document)
        val next = history.beginGesture()
        for (value in 3_000..3_004) history.change(history.document.level(value))
        next.commit()
        assertEquals(1, history.now.undo.size)
        assertEquals(Level(3_004), history.document.modules[LevelModule, EditScope.Whole])
    }

    @Test
    fun `the committed history leaves out a gesture in progress`() {
        val history = history()
        history.changeCuts { cut }
        val gesture = history.beginGesture()
        history.trimStart(2)
        assertEquals(VideoDocument(cut), history.now.committed)
        assertEquals(listOf(VideoDocument(uncut)), history.now.undo.toList())
        assertEquals(emptyList<VideoDocument>(), history.now.redo.toList())
        gesture.cancel()
        history.undo()
        assertEquals(VideoDocument(uncut), history.now.committed)
        assertEquals(listOf(VideoDocument(cut)), history.now.redo.toList())
    }

    @Test
    fun `restoring replaces the history`() {
        val history = history()
        val document = VideoDocument(cut).level(5_000)
        history.restore(document, undo = listOf(VideoDocument(cut)), redo = emptyList())
        assertEquals(document, history.document)
        assertTrue(history.undo())
        assertEquals(VideoDocument(cut), history.document)
    }
}
