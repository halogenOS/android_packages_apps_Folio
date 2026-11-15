// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

import java.nio.ByteBuffer

enum class ContainerItemKind {
    MOTION_CLIP,
    OTHER,
}

data class ContainerItem(val kind: ContainerItemKind, val length: Long?, val padding: Long?)

data class MotionPhotoLayout(val legacyOffset: Long?, val items: List<ContainerItem>) {
    fun clipOffsetFromEnd(fileSize: Long): Long? {
        if (fileSize < MotionPhotoOffsets.MIN_CLIP_BYTES) return null
        val offset = legacyOffset ?: containerOffset(fileSize) ?: return null
        return offset.takeIf { it >= MotionPhotoOffsets.MIN_CLIP_BYTES && it < fileSize }
    }

    private fun containerOffset(fileSize: Long): Long? {
        val motion = items.indexOfFirst { it.kind == ContainerItemKind.MOTION_CLIP }
        if (motion < 0) return null
        var offset = 0L
        for (item in items.drop(motion)) {
            val length = item.length?.takeIf { it >= 0 && it <= fileSize - offset } ?: return null
            offset += length
            val padding = item.padding ?: 0L
            if (padding < 0 || padding > fileSize - offset) return null
            offset += padding
        }
        return offset
    }
}

object MotionPhotoOffsets {
    const val MIN_CLIP_BYTES = 16L

    fun isMp4Header(bytes: ByteArray, clipLength: Long): Boolean {
        if (bytes.size < MIN_CLIP_BYTES || clipLength < MIN_CLIP_BYTES) return false
        val header = ByteBuffer.wrap(bytes, 0, MIN_CLIP_BYTES.toInt())
        if (header.getInt(BOX_TYPE_OFFSET) != FILE_TYPE_BOX) return false
        val boxSize = header.getInt(0).toUInt().toLong()
        val declared = if (boxSize == EXTENDED_SIZE_MARKER) header.getLong(EXTENDED_SIZE_OFFSET) else boxSize
        return declared in MIN_CLIP_BYTES..clipLength
    }

    private const val BOX_TYPE_OFFSET = 4
    private const val EXTENDED_SIZE_OFFSET = 8
    private const val EXTENDED_SIZE_MARKER = 1L
    private const val FILE_TYPE_BOX = 0x66747970
}
