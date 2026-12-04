// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.net.Uri
import android.view.Surface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.testing.targetContext
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeTarget
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameDecoder
import org.halogenos.apps.folio.media.decode.Rendered
import org.halogenos.apps.folio.media.decode.TrackKind
import org.halogenos.apps.folio.media.decode.VideoTrack
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.whileDecodingImages

class ClipFile(name: String) : AutoCloseable {
    private val file = File.createTempFile("clip", name, targetContext.cacheDir)

    val uri: Uri = Uri.fromFile(file)

    val frames: FrameIndex

    val size: PixelSize

    init {
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { clip ->
            file.outputStream().use { clip.copyTo(it) }
        }
        val indexed = runBlocking { VideoTrack.open(targetContext, uri).use { it.index(DeviceFrameCodecs) } }
        frames = indexed.frames
        size = checkNotNull(indexed.size) { "$name does not report its frame size" }
    }

    val inOrder: Sequence<Frame>
        get() = generateSequence(frames.at(SourceTime.START)) { frames.adjacent(it, FrameStep.NEXT) }.take(frames.count)

    suspend fun decode(count: Int, surface: Surface, shown: suspend (Frame) -> Unit) {
        val decoder = FrameDecoder(targetContext, uri, maxCodecs = 1)
        try {
            for (frame in inOrder.take(count)) {
                val target = DecodeTarget(frame.time, frames.keyframeAtOrBefore(frame.time))
                val rendered = decoder.render(target, surface, frame.time.presentationTimestamp.nanos) { true }
                check(rendered == Rendered.TARGET) { "$frame was not decoded, the decoder rendered $rendered" }
                shown(frame)
            }
        } finally {
            decoder.close()
        }
    }

    suspend fun decodePlanes(count: Int, shown: suspend (Frame, YuvPlanes) -> Unit) {
        val video = readTrackFormats(targetContext, uri).indexOfFirst { TrackKind.of(it) == TrackKind.VIDEO }
        val track = readFileTracks(targetContext, uri, listOf(video)).single()
        val budget = CodecBudget()
        val read = budget.whileDecodingImages(targetContext, uri, track, CodecPriority.EXPORT) { decoder ->
            for (frame in inOrder.take(count)) {
                val decoded = checkNotNull(decoder.next { true }) { "The clip ended before $frame" }
                check(decoded.time == frame.time) { "$frame was expected, ${decoded.time} was decoded" }
                shown(frame, YuvPlanes(size).also { planes -> decoder.readImage(decoded, planes::copyFrom) })
            }
        }
        checkNotNull(read) { "No priority outranks an export, so nothing revokes its lease" }
    }

    override fun close() {
        check(file.delete()) { "$file was not deleted" }
    }
}
