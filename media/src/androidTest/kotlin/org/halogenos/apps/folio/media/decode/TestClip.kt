// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime

val targetContext: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

class TestClip(name: String) : AutoCloseable {
    private val file = File.createTempFile("clip", name, targetContext.cacheDir)

    val uri: Uri = Uri.fromFile(file)

    val frames: FrameIndex

    init {
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { clip ->
            file.outputStream().use { clip.copyTo(it) }
        }
        frames = runBlocking { VideoTrack.open(targetContext, uri).use { it.index(DeviceFrameCodecs) }.frames }
    }

    suspend fun videoTrack(): FileTrack {
        val video = readTrackFormats(targetContext, uri).indexOfFirst { TrackKind.of(it) == TrackKind.VIDEO }
        return readFileTracks(targetContext, uri, listOf(video)).single()
    }

    fun delete() {
        file.delete()
    }

    override fun close() = delete()
}

fun FrameIndex.frame(index: Int): Frame =
    generateSequence(at(SourceTime.START)) { adjacent(it, FrameStep.NEXT) }.elementAt(index)
