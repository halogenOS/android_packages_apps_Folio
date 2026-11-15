// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaFormat
import java.nio.ByteBuffer
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

private const val BEST_EFFORT_PRIORITY = 1
private val decodedColorKeys =
    listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)
private val hdrMetadataKeys = listOf(MediaFormat.KEY_HDR_STATIC_INFO, MediaFormat.KEY_HDR10_PLUS_INFO)

class DecodedContentChanged(val difference: ContentDifference) : IllegalStateException(difference.message)

enum class ContentDifference(val message: String) {
    SIZE("The video dimensions changed"),
    COLOR_STANDARD("The video color primaries or matrix changed"),
    COLOR_RANGE("The video color range changed"),
    COLOR_TRANSFER("The video color transfer changed"),
    HDR_STATIC_INFO("The static HDR metadata changed"),
}

internal val MediaFormat.hdrStaticInfo: ByteBuffer?
    get() = getByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO)?.takeIf(ByteBuffer::hasRemaining)?.copied()

val FileTrack.decoderInput: MediaFormat
    get() = MediaFormat(format).apply {
        setInteger(MediaFormat.KEY_ROTATION, 0)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, samples.maxSampleSize)
        setInteger(MediaFormat.KEY_PRIORITY, BEST_EFFORT_PRIORITY)
    }

fun MediaFormat.visible(): MediaFormat = MediaFormat(this).apply {
    intOrNull(MediaFormat.KEY_CROP_RIGHT)?.let { right ->
        setInteger(MediaFormat.KEY_WIDTH, right - getInteger(MediaFormat.KEY_CROP_LEFT, 0) + 1)
    }
    intOrNull(MediaFormat.KEY_CROP_BOTTOM)?.let { bottom ->
        setInteger(MediaFormat.KEY_HEIGHT, bottom - getInteger(MediaFormat.KEY_CROP_TOP, 0) + 1)
    }
}

fun MediaFormat.withDecodedContent(decoded: MediaFormat): MediaFormat = MediaFormat(this).apply {
    decodedColorKeys.forEach { key -> decoded.getInteger(key, 0).takeIf { it != 0 }?.let { setInteger(key, it) } }
    hdrMetadataKeys.forEach { key ->
        decoded.getByteBuffer(key)?.takeIf(ByteBuffer::hasRemaining)?.let { setByteBuffer(key, it.copied()) }
    }
}

fun MediaFormat.contentDifferenceTo(result: MediaFormat): ContentDifference? {
    val before = videoFormat()
    val after = result.videoFormat()
    return when {
        before.size != after.size -> ContentDifference.SIZE
        before.color.standard.let { it != ColorStandard.UNSPECIFIED && it != after.color.standard } ->
            ContentDifference.COLOR_STANDARD
        before.color.range.let { it != ColorRange.UNSPECIFIED && it != after.color.range } ->
            ContentDifference.COLOR_RANGE
        before.color.transfer.let { it != ColorTransfer.UNSPECIFIED && it != after.color.transfer } ->
            ContentDifference.COLOR_TRANSFER
        hdrStaticInfo.let { it != null && it != result.hdrStaticInfo } -> ContentDifference.HDR_STATIC_INFO
        else -> null
    }
}

fun MediaFormat.checkDecodedContent(decoded: MediaFormat) {
    contentDifferenceTo(decoded)?.let { throw DecodedContentChanged(it) }
}

private fun ByteBuffer.copied(): ByteBuffer {
    val copy = ByteBuffer.allocate(remaining())
    copy.put(duplicate())
    copy.flip()
    return copy
}
