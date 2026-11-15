// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.snapshot

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotToolTest {
    private val facts = twoSecondFacts()

    private fun saveFrameAction(running: SaveKind?, shownFrame: SourceTime?) =
        SnapshotTool().contributions(facts.contextOf(running = running, shownFrame = shownFrame)).saveActions.single()

    @Test
    fun aPlayingPreviewAsksForAPauseBeforeAFrameIsSaved() {
        assertEquals(
            Availability.Unavailable(SnapshotBlocker.NO_SHOWN_FRAME),
            saveFrameAction(running = null, shownFrame = null).availability,
        )
    }

    @Test
    fun aRunningFrameSaveRenamesTheActionAndKeepsItUnavailable() {
        val action = saveFrameAction(SaveKind.Frame, SourceTime.START)

        assertEquals(R.string.video_editor_saving_photo, action.label)
        assertEquals(Availability.Unavailable(SnapshotBlocker.SAVING_FRAME), action.availability)
    }

    @Test
    fun aRunningVideoSaveRestrictsTheFrameSave() {
        val action = saveFrameAction(SaveKind.Rendered(RenderedKind.VIDEO), SourceTime.START)

        assertEquals(Availability.Restricted, action.availability)
    }

    @Test
    fun aPausedFrameCanBeSaved() {
        val action = saveFrameAction(running = null, SourceTime.START)

        assertEquals(R.string.video_editor_save_frame, action.label)
        assertEquals(Availability.Available, action.availability)
    }
}
