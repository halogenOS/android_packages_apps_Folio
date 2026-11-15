// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaFormat
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.media.codec.CodecProfile
import org.halogenos.apps.folio.media.codec.colorDescription
import org.halogenos.apps.folio.media.codec.videoCodecOf

private const val SQUARE_ASPECT = 1

val VideoTrack.video: TrackFormat.Video get() = format.videoFormat()

internal fun MediaFormat.videoFormat(): TrackFormat.Video {
    val color = colorDescription
    return TrackFormat.Video(
        codec = videoCodecOf(getString(MediaFormat.KEY_MIME)),
        duration = longOrNull(MediaFormat.KEY_DURATION)?.takeIf { it > 0 }?.let(::MediaDuration),
        bitRate = intOrNull(MediaFormat.KEY_BIT_RATE)?.takeIf { it > 0 }?.let { BitRate(it.toLong()) },
        size = PixelSize(getInteger(MediaFormat.KEY_WIDTH), getInteger(MediaFormat.KEY_HEIGHT)),
        rotation = Rotation.of(intOrNull(MediaFormat.KEY_ROTATION) ?: 0),
        layout = decodedLayout(hdr = color.transfer.hdr || carriesHdrMetadata),
        color = color,
        pixelAspect = PixelAspect(
            intOrNull(MediaFormat.KEY_PIXEL_ASPECT_RATIO_WIDTH) ?: SQUARE_ASPECT,
            intOrNull(MediaFormat.KEY_PIXEL_ASPECT_RATIO_HEIGHT) ?: SQUARE_ASPECT,
        ),
    )
}

private val MediaFormat.carriesHdrMetadata: Boolean
    get() = listOf(MediaFormat.KEY_HDR_STATIC_INFO, MediaFormat.KEY_HDR10_PLUS_INFO)
        .any { getByteBuffer(it)?.hasRemaining() == true }

private fun MediaFormat.decodedLayout(hdr: Boolean): DecodedLayout? {
    val mime = getString(MediaFormat.KEY_MIME)
    val profile = intOrNull(MediaFormat.KEY_PROFILE)
    val depth = videoCodecOf(mime)?.let { codec -> profile?.let { CodecProfile(codec, it).depth } }
    return when {
        !hdr && (mime == MediaFormat.MIMETYPE_VIDEO_VP8 || depth == ProfileDepth.EIGHT_BIT_420) ->
            DecodedLayout.SDR_EIGHT_BIT_420
        depth == ProfileDepth.TEN_BIT_420 -> DecodedLayout.TEN_BIT_420
        else -> null
    }
}

internal fun MediaFormat.longOrNull(key: String): Long? = if (containsKey(key)) getLong(key) else null

internal fun MediaFormat.intOrNull(key: String): Int? = if (containsKey(key)) getInteger(key) else null
