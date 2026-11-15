// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.history.HistoryStep
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoDraftCodecTest {
    private val header = PhotoDraftHeader("content://media/external/images/media/7", DraftOrigin.LIBRARY)

    private fun brightness(value: Int) = PhotoRecipe(color = ColorState().with(Adjustment.BRIGHTNESS, value))

    private fun HistoryState<PhotoRecipe>.stacks() = Triple(current, undo.toList(), redo.toList())

    private fun PhotoDraftRead<PhotoDraft>.restored(): PhotoDraft = (this as PhotoDraftRead.Read).value

    private fun <T : Any> EditHistory<T>.stepsOf(count: Int, edits: EditHistory<T>.() -> Unit) = runBlocking {
        val collected = async(start = CoroutineStart.UNDISPATCHED) { steps.take(count).toList() }
        edits()
        collected.await()
    }

    @Test
    fun `a journal of steps replays to the history that wrote it`() {
        val history = EditHistory(PhotoRecipe())
        val start = PhotoDraftCodec.start(PhotoDraft(header, history.state.value))
        val steps = history.stepsOf(5) {
            change(brightness(1_000))
            val gesture = beginGesture()
            change(brightness(1_500))
            change(brightness(2_000))
            gesture.commit()
            undo()
            redo()
            undo()
        }
        val journal = start + steps.joinToString("") { PhotoDraftCodec.step(it) }
        val restored = PhotoDraftCodec.read(journal).restored()
        assertEquals(header, restored.header)
        assertEquals(history.state.value.stacks(), restored.history.stacks())
    }

    @Test
    fun `a record cut off by a crash is not part of the draft`() {
        val restored = HistoryState(brightness(1_000))
        val written = PhotoDraftCodec.start(PhotoDraft(header, restored))
        val torn = PhotoDraftCodec.step(HistoryStep.Changed(restored.changedTo(brightness(3_000)))).dropLast(4)
        assertEquals(restored.stacks(), PhotoDraftCodec.read(written + torn).restored().history.stacks())
    }

    @Test
    fun `other versions, unknown keys and impossible steps are told apart from drafts`() {
        val written = PhotoDraftCodec.start(PhotoDraft(header, HistoryState(PhotoRecipe())))
        val newer = written.replaceFirst("\"version\":${PhotoDraftCodec.FORMAT_VERSION}", "\"version\":2")
        assertEquals(PhotoDraftRead.UnknownVersion(2), PhotoDraftCodec.read(newer))
        val extended = written.replaceFirst("{", "{\"extra\":1,")
        assertTrue(PhotoDraftCodec.read(extended) is PhotoDraftRead.Malformed)
        val undone = written + PhotoDraftCodec.step(HistoryStep.Undone(HistoryState(PhotoRecipe())))
        val failure = (PhotoDraftCodec.read(undone) as PhotoDraftRead.Malformed).failure
        assertTrue(failure is DecodeFailure.Invariant)
        assertTrue(PhotoDraftCodec.read("") is PhotoDraftRead.Malformed)
    }

    @Test
    fun `only committed changes, undos and redos are steps`() {
        val steps = EditHistory(PhotoRecipe()).stepsOf(3) {
            beginGesture().commit()
            val gesture = beginGesture()
            change(brightness(500))
            gesture.cancel()
            change(brightness(1_000))
            undo()
            redo()
        }
        assertEquals(
            listOf(HistoryStep.Changed::class, HistoryStep.Undone::class, HistoryStep.Redone::class),
            steps.map { it::class },
        )
        assertEquals(brightness(1_000), steps.last().after.current)
    }
}
