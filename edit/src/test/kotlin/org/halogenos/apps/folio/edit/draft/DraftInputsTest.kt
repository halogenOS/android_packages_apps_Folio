// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import java.io.ByteArrayOutputStream
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicModule
import org.halogenos.apps.folio.edit.tools.music.MusicState
import org.halogenos.apps.folio.edit.video.InputRef
import org.junit.Assert.assertEquals
import org.junit.Test

class DraftInputsTest {
    private val facts = videoFacts(everySecond(10), seconds(10), audio = true)
    private val registry = ModuleRegistry(listOf(MusicModule))
    private val plain = VideoDocument(cutsOf(seconds(10)))

    private fun withMusic(uri: String) = plain.with(
        MusicModule,
        EditScope.Whole,
        MusicState(AddedAudio(InputRef(ContentUri(uri), 1, null, "Tone", null), LENGTH, trimEnd = LENGTH)),
    )

    private fun stored(document: VideoDocument, undo: List<VideoDocument>): ByteArray =
        ByteArrayOutputStream().also {
            VideoDraftCodec.write(VideoDraft(document, undo, sourcePosition = source(0)), facts.identity, it)
        }.toByteArray()

    @Test
    fun `the inputs of the document and of its history are read without the source`() {
        val stored = stored(withMusic("content://audio/now"), undo = listOf(withMusic("content://audio/before")))

        val inputs = VideoDraftCodec.readInputs(stored.inputStream(), registry)

        assertEquals(setOf(ContentUri("content://audio/now"), ContentUri("content://audio/before")), inputs)
    }

    @Test
    fun `a draft that cannot be read references no input`() {
        assertEquals(emptySet<ContentUri>(), VideoDraftCodec.readInputs("{".byteInputStream(), registry))
    }

    private companion object {
        val LENGTH = MediaDuration.ofMilliseconds(3_000)
    }
}
