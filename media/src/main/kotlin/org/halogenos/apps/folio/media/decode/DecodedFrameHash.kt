// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.graphics.ImageFormat
import android.media.Image
import java.security.MessageDigest
import org.halogenos.apps.folio.core.digest.sha256Digest

private const val YUV_420_PLANES = 3
private const val CHROMA_SUBSAMPLING = 2

@JvmInline
value class FrameDigest(private val bytes: ByteArray) {
    infix fun matches(other: FrameDigest): Boolean = bytes.contentEquals(other.bytes)
}

suspend fun OutputFrameDecoder.digestOf(frame: DecodedFrame): FrameDigest = readImage(frame) { it.visibleDigest() }

private fun Image.visibleDigest(): FrameDigest {
    val digest = sha256Digest()
    if (format == ImageFormat.YUV_420_888) {
        check(planes.size == YUV_420_PLANES) { "A YUV 4:2:0 frame has three planes" }
        planes.forEachIndexed { index, plane ->
            val scale = if (index == 0) 1 else CHROMA_SUBSAMPLING
            digestVisible(plane, scale, digest)
        }
    } else {
        planes.forEach { digest.update(it.buffer.duplicate()) }
    }
    return FrameDigest(digest.digest())
}

private fun Image.digestVisible(plane: Image.Plane, scale: Int, digest: MessageDigest) {
    val width = cropRect.width() / scale
    val left = cropRect.left / scale
    val top = cropRect.top / scale
    repeat(cropRect.height() / scale) { y ->
        val row = plane.buffer.duplicate()
        row.position(row.position() + (top + y) * plane.rowStride + left * plane.pixelStride)
        if (plane.pixelStride == 1) {
            row.limit(row.position() + width)
            digest.update(row)
        } else {
            val bytes = ByteArray((width - 1) * plane.pixelStride + 1)
            row.get(bytes)
            repeat(width) { x -> digest.update(bytes[x * plane.pixelStride]) }
        }
    }
}
