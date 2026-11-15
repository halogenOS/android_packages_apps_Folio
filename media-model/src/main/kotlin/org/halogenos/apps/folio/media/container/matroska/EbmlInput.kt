// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream

private const val BYTE_MASK = 0xff
private const val MAX_ID_BYTES = 4
private const val MAX_SIZE_BYTES = 8
private const val MAX_INTEGER_BYTES = 8
private const val SIGN_BIT = 0x80
private const val READ_CHUNK = 64 * 1024

class EbmlHeader(val id: Long, val size: Long?, val dataStart: Long) {
    val dataEnd: Long? get() = size?.let { Math.addExact(dataStart, it) }
}

class EbmlInput(input: InputStream) {
    private val stream = BufferedInputStream(input)

    var position = 0L
        private set

    fun atEnd(): Boolean {
        stream.mark(1)
        val next = stream.read()
        stream.reset()
        return next < 0
    }

    fun readHeader(): EbmlHeader {
        val id = readVint(MAX_ID_BYTES, keepMarker = true)
        val width = leadingWidth(peekByte(), MAX_SIZE_BYTES)
        val value = readVint(MAX_SIZE_BYTES, keepMarker = false)
        val unknown = value == (1L shl (Byte.SIZE_BITS - 1) * width) - 1
        require(unknown || value >= 0) { "EBML element size overflows" }
        return EbmlHeader(id, value.takeUnless { unknown }, position)
    }

    fun readUnsigned(size: Long): Long {
        require(size in 0..MAX_INTEGER_BYTES) { "An EBML integer of $size bytes" }
        return (0 until size).fold(0L) { value, _ -> value shl Byte.SIZE_BITS or readByte().toLong() }
    }

    fun readSigned(size: Long): Long {
        require(size in 1..MAX_INTEGER_BYTES) { "An EBML signed integer of $size bytes" }
        val first = readByte()
        val start = if (first and SIGN_BIT != 0) -1L shl Byte.SIZE_BITS or first.toLong() else first.toLong()
        return (1 until size).fold(start) { value, _ -> value shl Byte.SIZE_BITS or readByte().toLong() }
    }

    fun readBytes(size: Long): ByteArray {
        require(size >= 0) { "Cannot read $size bytes" }
        val bytes = ByteArrayOutputStream()
        val chunk = ByteArray(READ_CHUNK)
        var left = size
        while (left > 0) {
            val count = stream.read(chunk, 0, minOf(left, chunk.size.toLong()).toInt())
            if (count < 0) throw EOFException("A Matroska element ends early")
            bytes.write(chunk, 0, count)
            left -= count
        }
        position = Math.addExact(position, size)
        return bytes.toByteArray()
    }

    fun readString(size: Long): String = readBytes(size).toString(Charsets.US_ASCII).trimEnd('\u0000')

    fun skip(size: Long) {
        require(size >= 0) { "Cannot skip $size bytes" }
        var left = size
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (stream.read() < 0) throw EOFException("A Matroska element ends early")
                left--
            }
        }
        position = Math.addExact(position, size)
    }

    fun readByte(): Int {
        val value = stream.read()
        if (value < 0) throw EOFException("A Matroska element ends early")
        position++
        return value and BYTE_MASK
    }

    fun readVint(maxBytes: Int, keepMarker: Boolean): Long {
        val first = readByte()
        val width = leadingWidth(first, maxBytes)
        val head = if (keepMarker) first.toLong() else (first and (BYTE_MASK shr width)).toLong()
        return (1 until width).fold(head) { value, _ -> value shl Byte.SIZE_BITS or readByte().toLong() }
    }

    private fun peekByte(): Int {
        stream.mark(1)
        val next = stream.read()
        stream.reset()
        if (next < 0) throw EOFException("A Matroska element ends early")
        return next
    }

    private fun leadingWidth(first: Int, maxBytes: Int): Int {
        val width = Integer.numberOfLeadingZeros(first) - (Int.SIZE_BITS - Byte.SIZE_BITS) + 1
        require(width <= maxBytes) { "Invalid EBML variable-size integer" }
        return width
    }
}
