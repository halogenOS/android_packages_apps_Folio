// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.graphics.ImageFormat
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.testing.targetContext
import org.halogenos.apps.folio.media.decode.DecodeTarget
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameDecoder
import org.halogenos.apps.folio.media.decode.Rendered
import org.halogenos.apps.folio.media.decode.VideoTrack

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

    override fun close() {
        check(file.delete()) { "$file was not deleted" }
    }
}

class ImageFrames(size: PixelSize) : AutoCloseable {
    private val thread = HandlerThread("image-frames").apply { start() }
    private val images = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, MAX_IMAGES)
    private val arrived = Channel<YuvPlanes>(Channel.UNLIMITED)

    val surface: Surface get() = images.surface

    init {
        images.setOnImageAvailableListener(
            { reader ->
                generateSequence { reader.acquireNextImage() }.forEach { image ->
                    image.use { arrived.trySend(YuvPlanes(size).apply { copyFrom(it) }).getOrThrow() }
                }
            },
            Handler(thread.looper),
        )
    }

    suspend fun next(): YuvPlanes = arrived.receive()

    override fun close() {
        images.close()
        check(thread.quitSafely()) { "The image thread has quit already" }
    }

    private companion object {
        const val MAX_IMAGES = 2
    }
}
