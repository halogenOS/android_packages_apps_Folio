// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaFormat
import java.nio.ByteBuffer
import org.halogenos.apps.folio.media.codec.ReportedColor
import org.halogenos.apps.folio.media.codec.colorDescription
import org.halogenos.apps.folio.media.codec.completedBy
import org.halogenos.apps.folio.media.codec.writeColor

private const val BEST_EFFORT_PRIORITY = 1
private val hdrMetadataKeys = listOf(MediaFormat.KEY_HDR_STATIC_INFO, MediaFormat.KEY_HDR10_PLUS_INFO)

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

fun MediaFormat.withDecodedContent(decoded: MediaFormat, color: ReportedColor): MediaFormat = MediaFormat(this).apply {
    writeColor(colorDescription completedBy color)
    hdrMetadataKeys.forEach { key ->
        decoded.getByteBuffer(key)?.takeIf(ByteBuffer::hasRemaining)?.let { setByteBuffer(key, it.copied()) }
    }
}

fun MediaFormat.contentDifferenceTo(result: MediaFormat): ContentDifference? =
    videoFormat().differenceTo(result.videoFormat()) ?: hdrStaticInfoDifferenceTo(result)

fun MediaFormat.checkDecodedContent(decoded: MediaFormat, color: ReportedColor) {
    val difference = ContentDifference.SIZE.takeIf { videoFormat().size != decoded.videoFormat().size }
        ?: colorDescription.differenceToDecoded(color)
        ?: hdrStaticInfoDifferenceTo(decoded)
    difference?.let { throw DecodedContentChanged(it) }
}

private fun MediaFormat.hdrStaticInfoDifferenceTo(result: MediaFormat): ContentDifference? =
    ContentDifference.HDR_STATIC_INFO.takeIf { hdrStaticInfo.let { it != null && it != result.hdrStaticInfo } }

private fun ByteBuffer.copied(): ByteBuffer {
    val copy = ByteBuffer.allocate(remaining())
    copy.put(duplicate())
    copy.flip()
    return copy
}
