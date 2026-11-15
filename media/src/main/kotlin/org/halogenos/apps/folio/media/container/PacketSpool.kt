// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container

import android.system.Os
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

class SpooledPacket internal constructor(val offset: Long, val size: Int, val timeUs: Long, val keyframe: Boolean)

class PacketSpool(val file: File) : AutoCloseable {
    private val output = RandomAccessFile(file, "rw")
    private val written = mutableListOf<SpooledPacket>()

    val packets: List<SpooledPacket> get() = written

    val payloadBytes: Long get() = written.sumOf { it.size.toLong() }

    fun append(payload: ByteBuffer, timeUs: Long, keyframe: Boolean) {
        val bytes = payload.duplicate()
        val size = bytes.remaining()
        require(size > 0) { "A spooled packet carries bytes" }
        val offset = output.channel.position()
        while (bytes.hasRemaining()) Os.write(output.fd, bytes)
        written += SpooledPacket(offset, size, timeUs, keyframe)
    }

    fun discard() {
        output.setLength(0)
        output.channel.position(0)
        written.clear()
    }

    override fun close() = output.close()
}
