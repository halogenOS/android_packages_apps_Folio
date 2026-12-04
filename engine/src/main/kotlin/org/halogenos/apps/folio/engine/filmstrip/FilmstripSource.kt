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
import org.halogenos.apps.folio.engine.source.VideoSource
import org.halogenos.apps.folio.gpu.sdrYuvEncoding
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.whileDecodingImages

class FilmstripSource(private val context: Context, private val source: VideoSource, private val budget: CodecBudget) {
    private val uri: Uri = source.uri
    private val video: TrackFormat.Video = source.facts.video

    internal val exactTiles: ExactTiles? = video.color.sdrYuvEncoding(video.size)
        ?.takeIf { video.layout == DecodedLayout.SDR_EIGHT_BIT_420 }
        ?.let { ExactTiles(YuvToArgb(it)) }

    internal suspend fun openSyncTiles(): SyncTiles = SyncTiles(withContext(Dispatchers.IO) { openRetriever() })

    internal inner class ExactTiles(private val colors: YuvToArgb) {
        @Volatile
        private var decoderGivingImages: DeviceDecoder? = null

        suspend fun <R> whileLeased(tile: PixelSize, block: suspend (TileDecoder) -> R): R? =
            budget.whileDecodingImages(context, uri, source.videoTrack, CodecPriority.BACKGROUND, decoderGivingImages) {
                decoderGivingImages = it.decoder
                block(TileDecoder(it, TileShape(video.rotation, tile, colors)))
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
