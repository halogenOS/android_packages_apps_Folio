// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.toList
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals

class ImageOutput(maxImages: Int) : AutoCloseable {
    private val thread = HandlerThread("image-output").apply { start() }
    private val handler = Handler(thread.looper)
    private val images =
        ImageReader.newInstance(
            InspectionClips.LONG_GROUPS_WIDTH,
            InspectionClips.LONG_GROUPS_HEIGHT,
            ImageFormat.YUV_420_888,
            maxImages,
        )
    private val arrivals = Channel<Long>(Channel.UNLIMITED)
    private val expected = mutableListOf<Long>()

    val surface: Surface get() = images.surface

    init {
        images.setOnImageAvailableListener(
            { reader ->
                generateSequence { reader.acquireNextImage() }
                    .forEach { image -> image.use { arrivals.trySend(it.timestamp).getOrThrow() } }
            },
            handler,
        )
    }

    fun expect(timestamp: Long) {
        expected += timestamp
    }

    suspend fun checkArrivals() {
        check(handler.post { arrivals.close() }) { "The output thread has quit" }
        assertEquals(expected, arrivals.toList())
    }

    override fun close() {
        images.close()
        check(thread.quitSafely()) { "The output thread has quit already" }
    }
}
