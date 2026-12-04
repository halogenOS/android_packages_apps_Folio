// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import android.graphics.Bitmap
import android.media.Image
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.OutputFrameDecoder

internal class TileShape(val turn: Rotation, val tile: PixelSize, val colors: YuvToArgb)

internal class TileDecoder(private val frames: OutputFrameDecoder, private val shape: TileShape) {
    suspend fun decode(keyframe: SourceTime, group: Set<SourceTime>): Map<SourceTime, Bitmap> {
        if (!frames.decodesOnTo(group.min(), keyframe)) frames.seek(keyframe)
        val tiles = mutableMapOf<SourceTime, Bitmap>()
        while (!tiles.keys.containsAll(group)) {
            val frame = frames.next { true } ?: throw DecodeFailure.EndedBeforeFrame()
            if (frame.time in group) {
                tiles[frame.time] = frames.readImage(frame) { it.toTile() }
            } else {
                frames.drop(frame)
            }
        }
        return tiles
    }

    private fun Image.toTile(): Bitmap {
        val (luma, blue, red) = planes.map { PlaneSamples(it.buffer, it.rowStride, it.pixelStride) }
        val crop = FrameCrop(cropRect.left, cropRect.top, PixelSize(cropRect.width(), cropRect.height()))
        val pixels = YuvFrame(luma, blue, red, crop).scaledTile(shape.turn, shape.tile, shape.colors)
        return Bitmap.createBitmap(pixels, shape.tile.width, shape.tile.height, Bitmap.Config.ARGB_8888)
    }
}
