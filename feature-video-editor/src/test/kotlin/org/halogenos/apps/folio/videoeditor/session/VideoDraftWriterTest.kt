// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.video.TrimResult
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDraftWriterTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val cuts = VideoCuts(MediaDuration(1_000))
    private val drafts = MutableStateFlow(VideoDraft(VideoDocument(cuts)))
    private val written = mutableListOf<VideoDraft>()
    private val failing = ArrayDeque<Boolean>()
    private val pauseEnds = Channel<Unit>()

    private fun writer() = VideoDraftWriter(scope, drafts, playheadPause = { pauseEnds.receive() }) { draft ->
        written += draft
        if (failing.removeFirstOrNull() == true) throw IOException("full")
    }

    private fun move(us: Long) = drafts.update { it.copy(sourcePosition = SourceTime(us)) }

    private fun trim() = drafts.update {
        val frames = FrameIndex.of(longArrayOf(0, 100))
        val trimmed = cuts.trim(SourceTime(100), SourceTime(1_000), frames) as TrimResult.Trimmed
        it.copy(document = VideoDocument(trimmed.cuts))
    }

    private fun endPause(): Boolean = pauseEnds.trySend(Unit).isSuccess

    private val positions: List<Long> get() = written.map { it.sourcePosition.us }

    @After
    fun cancel() = scope.cancel()

    @Test
    fun playheadChangesDuringOnePauseAreWrittenOnceWithTheLatestPosition() {
        writer()
        move(100)
        move(200)
        move(300)
        assertEquals(emptyList<Long>(), positions)
        assertTrue(endPause())
        assertEquals(listOf(300L), positions)
        assertFalse(endPause())
    }

    @Test
    fun aDocumentChangeIsWrittenAtOnceWithTheLatestPosition() {
        writer()
        move(100)
        trim()
        assertEquals(listOf(100L), positions)
        assertEquals(drafts.value.document, written.last().document)
        assertTrue(endPause())
        assertEquals(1, written.size)
    }

    @Test
    fun aFlushWritesAWaitingPlayheadChangeAtOnce() {
        val writer = writer()
        move(500)
        runBlocking { writer.flush() }
        assertEquals(listOf(500L), positions)
        assertTrue(endPause())
        assertEquals(1, written.size)
    }

    @Test
    fun aFailedWriteIsReportedAndWrittenAgainByTheNextFlush() {
        failing += listOf(true, false)
        val writer = writer()
        trim()
        assertEquals(DraftWriteState.FAILED, writer.state.value)
        runBlocking { writer.flush() }
        assertEquals(DraftWriteState.WRITTEN, writer.state.value)
        assertEquals(listOf(drafts.value, drafts.value), written)
    }

    @Test
    fun anUnchangedVideoWritesNoDraft() {
        val writer = writer()
        runBlocking { writer.stop() }
        assertEquals(emptyList<VideoDraft>(), written)
    }

    @Test
    fun stoppingWritesTheLatestDraftAndNothingAfterIt() {
        val writer = writer()
        move(500)
        runBlocking { writer.stop() }
        assertEquals(listOf(500L), positions)
        move(600)
        trim()
        runBlocking { writer.flush() }
        assertFalse(endPause())
        assertEquals(1, written.size)
    }
}
