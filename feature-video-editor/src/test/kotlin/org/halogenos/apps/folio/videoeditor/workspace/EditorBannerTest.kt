// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import java.io.IOException
import org.halogenos.apps.folio.edit.draft.DraftPart
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.DraftRejection
import org.halogenos.apps.folio.edit.draft.DropReason
import org.halogenos.apps.folio.edit.draft.DroppedPart
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.store.drafts.StoredFailure
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorBannerTest {
    private val draft = VideoDraft(twoSecondFacts().wholeDocument())

    private fun restored(vararg dropped: DroppedPart) = StoredRead.Read(DraftRead.Restored(draft, dropped.toList()))

    @Test
    fun aMissingOrFullyRestoredDraftHasNoProblem() {
        assertNull(RestoreProblem.of(StoredRead.Missing))
        assertNull(RestoreProblem.of(restored()))
    }

    @Test
    fun aDroppedEntryRestoresPartOfTheDraft() {
        val dropped = DroppedPart(DraftPart.Position, DropReason.Missing)
        assertEquals(RestoreProblem.SOME_ENTRIES_DROPPED, RestoreProblem.of(restored(dropped)))
    }

    @Test
    fun anUnreadableOrRejectedDraftStartsFromTheOriginal() {
        val unreadable = StoredRead.Unreadable(StoredFailure.Io(IOException("unreadable")))
        val rejected = StoredRead.Read(DraftRead.Rejected(DraftRejection.OtherSource))
        assertEquals(RestoreProblem.STARTED_FROM_THE_ORIGINAL, RestoreProblem.of(unreadable))
        assertEquals(RestoreProblem.STARTED_FROM_THE_ORIGINAL, RestoreProblem.of(rejected))
    }

    @Test
    fun anotherSaveComesFirstThenUnsupportedContentThenAFailedWriteThenTheRestoreProblem() {
        val subtitles = UnsupportedContent.SUBTITLES
        val failed = RestoreProblem.STARTED_FROM_THE_ORIGINAL
        assertEquals(EditorBanner.OtherSaveRunning(40), EditorBanner.of(40, subtitles, draftWriteFailed = true, failed))
        assertEquals(
            EditorBanner.Unsupported(subtitles),
            EditorBanner.of(null, subtitles, draftWriteFailed = true, failed),
        )
        assertEquals(EditorBanner.DraftWriteFailed, EditorBanner.of(null, null, draftWriteFailed = true, failed))
        assertEquals(EditorBanner.Restore(failed), EditorBanner.of(null, null, draftWriteFailed = false, failed))
        assertNull(EditorBanner.of(null, null, draftWriteFailed = false, restore = null))
    }
}
