// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.gpu.sdrYuvEncoding
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.halogenos.apps.folio.media.decode.decoderFor

class FilmstripSource(
    private val context: Context,
    private val uri: Uri,
    private val video: TrackFormat.Video,
    private val budget: CodecBudget,
    private val codecs: FrameCodecs = DeviceFrameCodecs,
) {
    internal val exactTiles: ExactTiles? = video.color.sdrYuvEncoding(video.size)
        ?.takeIf { video.layout == DecodedLayout.SDR_EIGHT_BIT_420 }
        ?.let { ExactTiles(YuvToArgb(it)) }

    internal suspend fun openSyncTiles(): SyncTiles = SyncTiles(withContext(Dispatchers.IO) { openRetriever() })

    internal inner class ExactTiles(private val colors: YuvToArgb) {
        suspend fun <R> whileLeased(tile: PixelSize, block: suspend (TileDecoder) -> R): R? {
            val shape = TileShape(video.rotation, tile, video.size, colors)
            val decoder = codecs.decoderFor(context, uri)
            return budget.whileLeased(CodecPriority.BACKGROUND, decoder) {
                TileDecoder.decoding(context, uri, codecs, shape, block)
            }
        }
    }

    private fun openRetriever(): MediaMetadataRetriever {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return retriever
        } catch (failure: IllegalArgumentException) {
            retriever.release()
            throw DecodeFailure.SourceUnreadable(failure)
        } catch (failure: SecurityException) {
            retriever.release()
            throw DecodeFailure.SourceUnreadable(failure)
        }
    }
}

internal class SyncTiles(private val retriever: MediaMetadataRetriever) {
    suspend fun tileOf(keyframe: SourceTime, tile: PixelSize): Bitmap? = withContext(Dispatchers.IO) {
        retriever.getScaledFrameAtTime(keyframe.us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tile.width, tile.height)
    }

    suspend fun release() = withContext(NonCancellable + Dispatchers.IO) { retriever.release() }
}
