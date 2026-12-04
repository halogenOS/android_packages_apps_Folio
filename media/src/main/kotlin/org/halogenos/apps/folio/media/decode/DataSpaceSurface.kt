// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.graphics.ImageFormat
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.CompletableDeferred
import org.halogenos.apps.folio.core.media.PixelSize

internal class DataSpaceSurface private constructor(
    private val reader: ImageReader,
    private val thread: HandlerThread,
) : AutoCloseable {
    private val handler = Handler(thread.looper)

    val output = DecoderOutput.Rendered(reader.surface)

    suspend fun dataSpaceRendered(decoder: DeviceDecoder, queueFrame: suspend () -> Unit): Int {
        val arrived = CompletableDeferred<Int>()
        reader.setOnImageAvailableListener({ source -> arrived.completeFrom(source, decoder) }, handler)
        try {
            queueFrame()
            check(handler.post { arrived.completeExceptionally(DecodeFailure.WithoutImage(decoder)) }) {
                "The data space thread has quit"
            }
            return arrived.await()
        } finally {
            reader.setOnImageAvailableListener(null, null)
        }
    }

    private fun CompletableDeferred<Int>.completeFrom(source: ImageReader, decoder: DeviceDecoder) {
        try {
            source.acquireNextImage()?.use { image -> complete(image.dataSpace) }
        } catch (unreadable: Exception) {
            completeExceptionally(DecodeFailure.WithoutImage(decoder, unreadable))
        }
    }

    override fun close() {
        try {
            reader.close()
        } finally {
            check(thread.quitSafely()) { "The data space thread has quit already" }
        }
    }

    companion object {
        fun open(size: PixelSize): DataSpaceSurface {
            val thread = HandlerThread("rendered-data-space").apply { start() }
            try {
                return DataSpaceSurface(privateReader(size), thread)
            } catch (failure: Throwable) {
                thread.quitSafely()
                throw failure
            }
        }

        private fun privateReader(size: PixelSize): ImageReader = ImageReader.Builder(size.width, size.height)
            .setImageFormat(ImageFormat.PRIVATE)
            .setMaxImages(1)
            .setUsage(HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE)
            .build()
    }
}
