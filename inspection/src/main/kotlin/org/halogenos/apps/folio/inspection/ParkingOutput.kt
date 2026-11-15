// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.graphics.ImageFormat
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.logging.warn

private const val LATEST_IMAGE_READER_MIN_IMAGES = 2

internal class ParkingOutput private constructor(
    private val reader: ImageReader,
    private val onFailure: (ParkingOutput) -> Unit,
) : AutoCloseable {
    private val thread = HandlerThread("video-parking").apply { start() }
    private val drain = Handler(thread.looper)

    val surface: Surface = reader.surface

    init {
        reader.setOnImageAvailableListener(::drainLatest, drain)
    }

    override fun close() {
        check(drain.post(reader::close)) { "The parking thread has quit" }
        check(thread.quitSafely()) { "The parking thread has quit already" }
    }

    private fun drainLatest(source: ImageReader) {
        try {
            source.acquireLatestImage()?.close()
        } catch (failure: IllegalStateException) {
            warn("The parked player output stopped draining", failure)
            source.setOnImageAvailableListener(null, null)
            check(Handler(Looper.getMainLooper()).post { onFailure(this) }) { "The main thread has quit" }
        }
    }

    companion object {
        fun create(size: PixelSize, onFailure: (ParkingOutput) -> Unit): ParkingOutput? =
            try {
                ImageReader.newInstance(
                    size.width,
                    size.height,
                    ImageFormat.PRIVATE,
                    LATEST_IMAGE_READER_MIN_IMAGES,
                    HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
                )
            } catch (refused: IllegalArgumentException) {
                warn("The player cannot be parked at $size", refused)
                null
            }?.let { ParkingOutput(it, onFailure) }
    }
}
