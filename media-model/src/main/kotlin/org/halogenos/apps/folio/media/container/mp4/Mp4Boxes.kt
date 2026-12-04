// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import java.io.RandomAccessFile

internal enum class BoxType(val code: String) {
    MOVIE("moov"),
    MOVIE_HEADER("mvhd"),
    TRACK("trak"),
    TRACK_HEADER("tkhd"),
    MEDIA("mdia"),
    HANDLER("hdlr"),
    MEDIA_HEADER("mdhd"),
    MEDIA_INFORMATION("minf"),
    SAMPLE_TABLE("stbl"),
    DECODING_TIMES("stts"),
    EDITS("edts"),
    EDIT_LIST("elst"),
    FREE("free"),
    ;

    val bytes: ByteArray get() = code.toByteArray(Charsets.US_ASCII)
}

internal enum class HandlerKind(val code: String) {
    VIDEO("vide"),
    SOUND("soun"),
}

internal class Box(val code: String, val start: Long, val body: Long, val end: Long) {
    val size: Long get() = end - start

    val large: Boolean get() = body - start == Mp4Reader.LARGE_HEADER.toLong()

    fun at(relative: Int, bytes: Int): Long {
        val offset = Math.addExact(body, relative.toLong())
        check(Math.addExact(offset, bytes.toLong()) <= end) { "Truncated MP4 box $code" }
        return offset
    }
}

internal class Field(val offset: Long, val wide: Boolean) {
    fun change(value: Long): FieldChange {
        check(value >= 0 && (wide || value <= MAX_NARROW)) { "An MP4 duration of $value overflows its field" }
        return FieldChange(this, value)
    }

    private companion object {
        const val MAX_NARROW = 0xffffffffL
    }
}

internal class FieldChange(val field: Field, val value: Long)

internal class Versioned(val version: Int) {
    val wide: Boolean get() = version == 1

    fun narrowOrWide(narrow: Int, wide: Int): Int = if (this.wide) wide else narrow

    fun field(box: Box, narrow: Int, wide: Int): Field =
        Field(box.at(narrowOrWide(narrow, wide), narrowOrWide(NARROW_BYTES, WIDE_BYTES)), this.wide)

    companion object {
        const val NARROW_BYTES = 4
        const val WIDE_BYTES = 8
    }
}

internal class Mp4Reader(private val input: RandomAccessFile) {
    fun boxes(start: Long, end: Long): List<Box> = buildList {
        var position = start
        while (position < end) {
            check(end - position >= COMPACT_HEADER) { "Truncated MP4 box" }
            val size = u32(position)
            val code = code(position + SIZE_BYTES)
            val header = if (size == LARGE_SIZE) LARGE_HEADER else COMPACT_HEADER
            check(end - position >= header) { "Truncated MP4 box header" }
            val length = when (size) {
                TO_END_SIZE -> end - position
                LARGE_SIZE -> long(position + COMPACT_HEADER)
                else -> size
            }
            check(length >= header && length <= end - position) { "Invalid MP4 box size" }
            add(Box(code, position, position + header, position + length))
            position += length
        }
    }

    fun children(box: Box): List<Box> = boxes(box.body, box.end)

    fun child(box: Box, type: BoxType): Box = children(box).single { it.code == type.code }

    fun handler(media: Box): HandlerKind? {
        val code = code(child(media, BoxType.HANDLER).at(HANDLER_TYPE, SIZE_BYTES))
        return HandlerKind.entries.singleOrNull { it.code == code }
    }

    fun code(position: Long): String {
        input.seek(position)
        val bytes = ByteArray(SIZE_BYTES)
        input.readFully(bytes)
        return bytes.toString(Charsets.US_ASCII)
    }

    fun u32(position: Long): Long {
        input.seek(position)
        return input.readInt().toLong() and UNSIGNED_INT
    }

    fun versioned(box: Box): Versioned {
        input.seek(box.at(0, SIZE_BYTES))
        val version = input.readUnsignedByte()
        check(version in 0..1) { "Unsupported MP4 box version $version" }
        return Versioned(version)
    }

    fun value(field: Field): Long =
        if (field.wide) long(field.offset).also { check(it >= 0) { "Negative MP4 duration" } } else u32(field.offset)

    fun write(change: FieldChange) {
        input.seek(change.field.offset)
        if (change.field.wide) input.writeLong(change.value) else input.writeInt(change.value.toInt())
    }

    fun read(box: Box): ByteArray {
        input.seek(box.start)
        return ByteArray(Math.toIntExact(box.size)).also(input::readFully)
    }

    fun write(position: Long, bytes: ByteArray) {
        input.seek(position)
        input.write(bytes)
    }

    private fun long(position: Long): Long {
        input.seek(position)
        return input.readLong()
    }

    companion object {
        const val SIZE_BYTES = 4
        const val COMPACT_HEADER = 8
        const val LARGE_HEADER = 16
        const val UNSIGNED_INT = 0xffffffffL
        private const val TO_END_SIZE = 0L
        private const val LARGE_SIZE = 1L
        private const val HANDLER_TYPE = 8
    }
}
