// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.media.decode.DecodeTarget
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.halogenos.apps.folio.media.decode.FrameDecoder
import org.halogenos.apps.folio.media.decode.Rendered

private const val IMAGES_HELD_AT_ONCE = 1
private const val DECODERS_PER_TILE_DECODER = 1

internal class TileShape(val turn: Rotation, val tile: PixelSize, val coded: PixelSize, val colors: YuvToArgb)

internal class TileDecoder private constructor(private val frames: FrameDecoder, private val shape: TileShape) {
    private val thread = HandlerThread(TileDecoder::class.java.simpleName).apply { start() }
    private val images =
        ImageReader.newInstance(shape.coded.width, shape.coded.height, ImageFormat.YUV_420_888, IMAGES_HELD_AT_ONCE)
    private val arrivals = Channel<Image>(Channel.UNLIMITED)

    init {
        images.setOnImageAvailableListener(
            { reader -> reader.acquireNextImage()?.let { arrivals.trySend(it).getOrThrow() } },
            Handler(thread.looper),
        )
    }

    suspend fun decode(keyframe: SourceTime, group: Set<SourceTime>): Map<SourceTime, Bitmap> =
        group.sorted().associateWith { frame -> tileOf(DecodeTarget(frame, keyframe)) }

    private suspend fun tileOf(target: DecodeTarget): Bitmap {
        val marker = target.time.sinceStart.duration.inWholeNanoseconds
        val rendered = frames.render(target, images.surface, marker, valid = { true })
        check(rendered == Rendered.TARGET) { "An exact tile decode rendered $rendered" }
        return arrivals.receive().use { image -> withContext(Dispatchers.Default) { image.toTile() } }
    }

    private fun Image.toTile(): Bitmap {
        val (luma, blue, red) = planes.map { PlaneSamples(it.buffer, it.rowStride, it.pixelStride) }
        val crop = FrameCrop(cropRect.left, cropRect.top, PixelSize(cropRect.width(), cropRect.height()))
        val pixels = YuvFrame(luma, blue, red, crop).scaledTile(shape.turn, shape.tile, shape.colors)
        return Bitmap.createBitmap(pixels, shape.tile.width, shape.tile.height, Bitmap.Config.ARGB_8888)
    }

    private suspend fun close() {
        try {
            frames.close()
        } finally {
            images.close()
            check(thread.quitSafely()) { "The tile image thread has quit already" }
        }
    }

    companion object {
        suspend fun <R> decoding(
            context: Context,
            source: Uri,
            codecs: FrameCodecs,
            shape: TileShape,
            block: suspend (TileDecoder) -> R,
        ): R {
            val frames = FrameDecoder(context, source, maxCodecs = DECODERS_PER_TILE_DECODER, codecs = codecs)
            val decoder = TileDecoder(frames, shape)
            try {
                return block(decoder)
            } finally {
                withContext(NonCancellable) { decoder.close() }
            }
        }
    }
}
