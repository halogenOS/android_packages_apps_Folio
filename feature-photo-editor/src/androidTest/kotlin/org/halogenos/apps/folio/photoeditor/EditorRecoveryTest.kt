// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.edit.draft.DraftOrigin
import org.halogenos.apps.folio.edit.history.HistoryStack
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.history.HistoryStep
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.photoeditor.save.PhotoEncoding
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboard
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.store.drafts.PhotoDraftStore
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val PHOTO_COLOR = 0xff408070.toInt()

class EditorRecoveryTest {
    @get:Rule val fixtures = EditorFixtures()

    private val brighter = PhotoRecipe(color = ColorState().with(Adjustment.BRIGHTNESS, 1_000))
    private val brightest = PhotoRecipe(color = ColorState().with(Adjustment.BRIGHTNESS, 2_000))

    @Test
    fun failingDraftStorageKeepsEditingAndSavingUsable() = runBlocking {
        val blocker = fixtures.scratch("draft-blocker").apply { writeText("not a directory") }
        val target = fixtures.target(fixtures.photo(solid(120, 80, PHOTO_COLOR)))
        val session = fixtures.session(target, fixtures.services(PhotoDraftStore(File(blocker, "drafts"))))
        val edit = session.editing()
        withContext(Dispatchers.Main) {
            edit.update { brighter }
            assertTrue(edit.undo())
            assertTrue(edit.redo())
        }
        edit.notices.first { EditNotice.DRAFT_NOT_KEPT in it }
        withContext(Dispatchers.Main) { edit.save() }
        val saved = requireNotNull(session.finished())
        fixtures.keep(saved)
        assertEquals(PhotoEncoding.PNG.type, saved.type)
    }

    @Test
    fun failingClipboardWriteKeepsThePreviousAdjustments() = runBlocking {
        val folder = fixtures.scratch("clipboard").apply { mkdirs() }
        val store = AdjustmentClipboardStore(AtomicFile(File(folder, "adjustments.json")))
        store.copy(brighter)
        val clipboard = AdjustmentClipboard(store, store.read())
        assertEquals(ClipboardState.Holding(brighter), clipboard.state.value)
        assertTrue(folder.setWritable(false))
        try {
            clipboard.copy(brightest)
        } finally {
            folder.setWritable(true)
        }
        val failed = clipboard.state.value as ClipboardState.CopyFailed
        assertEquals(brighter, failed.pastable)
        assertEquals(StoredRead.Read(brighter), store.read())
    }

    @Test
    fun reopeningAPhotoRestoresItsDraft() = runBlocking {
        val target = fixtures.target(fixtures.photo(solid(120, 80, PHOTO_COLOR)))
        val history = HistoryState(brighter, undo = HistoryStack.of(listOf(PhotoRecipe())))
        fixtures.drafts.start(target.source, DraftOrigin.LIBRARY, history)
        fixtures.drafts.append(target.source, HistoryStep.Changed(history.changedTo(brightest)))
        val edit = fixtures.session(target).editing()
        assertEquals(brightest, edit.history.value.current)
        assertEquals(listOf(PhotoRecipe(), brighter), edit.history.value.undo.toList())
    }

    @Test
    fun anUnreadableDraftIsReportedAndKeptAside() = runBlocking {
        val target = fixtures.target(fixtures.photo(solid(120, 80, PHOTO_COLOR)))
        fixtures.drafts.append(target.source, HistoryStep.Changed(HistoryState(brighter)))
        val edit = fixtures.session(target).editing()
        assertEquals(PhotoRecipe(), edit.history.value.current)
        assertEquals(listOf(EditNotice.DRAFT_UNREADABLE), edit.notices.first { it.isNotEmpty() })
        assertEquals(StoredRead.Missing, fixtures.drafts.read(target.source))
    }

    @Test
    fun sweepingRemovesOnlyDraftsOfDeletedPhotos() = runBlocking {
        val kept = fixtures.target(fixtures.photo(solid(16, 16, PHOTO_COLOR)))
        val goneFile = fixtures.photo(solid(16, 16, PHOTO_COLOR))
        val gone = fixtures.target(goneFile)
        listOf(kept, gone).forEach { fixtures.drafts.start(it.source, DraftOrigin.LIBRARY, HistoryState(brighter)) }
        fixtures.delete(goneFile)
        fixtures.drafts.deleteDraftsOfLostPhotos(fixtures.services.resolver)
        assertTrue(fixtures.drafts.read(kept.source) is StoredRead.Read)
        assertEquals(StoredRead.Missing, fixtures.drafts.read(gone.source))
    }
}
