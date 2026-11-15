// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.io.ByteArrayInputStream
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.nanoseconds

private const val TRACK_NUMBER_BYTES = 8
private const val XIPH_CONTINUES = 255
private const val BITS_PER_VINT_BYTE = 7

class BlockPadding(val nanoseconds: Long, val declarations: Int)

class MatroskaBlock(val track: Long, val timeUs: Long, val packets: List<ByteArray>, val padding: BlockPadding?) {
    val laced: Boolean get() = packets.size > 1

    companion object {
        fun parse(
            bytes: ByteArray,
            clusterTimestamp: Long,
            timestampScaleNs: Long,
            padding: BlockPadding?,
        ): MatroskaBlock {
            val input = EbmlInput(ByteArrayInputStream(bytes))
            val track = input.readVint(TRACK_NUMBER_BYTES, keepMarker = false)
            val relative = input.readSigned(Short.SIZE_BYTES.toLong())
            val lacing = MatroskaLacing.of(input.readByte())
            val sizes = frameSizes(input, lacing, bytes.size.toLong())
            val packets = sizes.map(input::readBytes)
            require(input.position == bytes.size.toLong()) { "A Matroska block holds bytes beyond its frames" }
            val ticks = Math.addExact(clusterTimestamp, relative)
            val timeNs = Math.multiplyExact(ticks, timestampScaleNs)
            val timeUs = (timeNs.nanoseconds + 0.5.microseconds).inWholeMicroseconds
            return MatroskaBlock(track, timeUs, packets, padding)
        }

        private fun frameSizes(input: EbmlInput, lacing: MatroskaLacing, total: Long): List<Long> {
            val count = if (lacing == MatroskaLacing.NONE) 1 else input.readByte() + 1
            val leading = when (lacing) {
                MatroskaLacing.NONE -> emptyList<Long>()
                MatroskaLacing.XIPH -> List(count - 1) { xiphSize(input) }
                MatroskaLacing.EBML -> ebmlSizes(input, count - 1)
                MatroskaLacing.FIXED -> fixedSizes(total - input.position, count)
            }
            val last = total - input.position - leading.sum()
            require(leading.all { it >= 0 } && last >= 0) { "Matroska lace sizes exceed their block" }
            return leading + last
        }

        private fun fixedSizes(rest: Long, count: Int): List<Long> {
            require(rest % count == 0L) { "Fixed laces split their block evenly" }
            return List(count - 1) { rest / count }
        }

        private fun xiphSize(input: EbmlInput): Long {
            var size = 0L
            do {
                val part = input.readByte()
                size = Math.addExact(size, part.toLong())
            } while (part == XIPH_CONTINUES)
            return size
        }

        private fun ebmlSizes(input: EbmlInput, count: Int): List<Long> {
            if (count == 0) return emptyList()
            val first = input.readVint(TRACK_NUMBER_BYTES, keepMarker = false)
            return (1 until count).runningFold(first) { previous, _ ->
                val start = input.position
                val raw = input.readVint(TRACK_NUMBER_BYTES, keepMarker = false)
                val width = input.position - start
                val bias = (1L shl (BITS_PER_VINT_BYTE * width - 1).toInt()) - 1
                Math.addExact(previous, raw - bias)
            }
        }
    }
}
