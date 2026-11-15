// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MatroskaOpusScanTest {
    private val opusHeader = "OpusHead".toByteArray() + byteArrayOf(1, 2, 0x38, 1)
    private val twentyMilliseconds = 0xFC.toByte()
    private val packets = List(3) { byteArrayOf(twentyMilliseconds, it.toByte(), 7) }

    private fun element(id: Long, body: ByteArray): ByteArray = idBytes(id) + size(body.size.toLong()) + body

    private fun unknownSize(id: Long, body: ByteArray): ByteArray =
        idBytes(id) + byteArrayOf(EIGHT_BYTE_MARKER) + ByteArray(7) { -1 } + body

    private fun idBytes(id: Long): ByteArray {
        val width = (Long.SIZE_BITS - id.countLeadingZeroBits() + 7) / 8
        return ByteArray(width) { (id shr (8 * (width - 1 - it))).toByte() }
    }

    private fun size(value: Long): ByteArray =
        byteArrayOf(EIGHT_BYTE_MARKER) + ByteArray(7) { (value shr (8 * (6 - it))).toByte() }

    private fun unsigned(id: MatroskaElement, value: Long) =
        element(id.id, ByteArray(8) { (value shr (8 * (7 - it))).toByte() })

    private fun signed(id: MatroskaElement, value: Long) = unsigned(id, value)

    private fun text(id: MatroskaElement, value: String) = element(id.id, value.toByteArray())

    private fun master(id: MatroskaElement, vararg children: ByteArray) =
        element(id.id, children.fold(byteArrayOf(), ByteArray::plus))

    private fun block(track: Int, relative: Int, lacing: MatroskaLacing, vararg frames: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        output.write(0x80 or track)
        output.write(relative shr 8)
        output.write(relative)
        output.write(lacing.bits shl 1)
        if (lacing == MatroskaLacing.XIPH) {
            output.write(frames.size - 1)
            frames.dropLast(1).forEach { output.write(it.size) }
        }
        frames.forEach(output::write)
        return output.toByteArray()
    }

    private fun opusTrack(number: Long, delayNs: Long) = master(
        MatroskaElement.TRACK_ENTRY,
        unsigned(MatroskaElement.TRACK_NUMBER, number),
        unsigned(MatroskaElement.TRACK_TYPE, MATROSKA_AUDIO_TRACK),
        text(MatroskaElement.CODEC_ID, MATROSKA_OPUS_CODEC),
        element(MatroskaElement.CODEC_PRIVATE.id, opusHeader),
        unsigned(MatroskaElement.CODEC_DELAY, delayNs),
    )

    private fun file(vararg segment: ByteArray): ByteArray =
        master(MatroskaElement.EBML, text(MatroskaElement.DOC_TYPE, MatroskaDocType.WEBM.text)) +
            unknownSize(MatroskaElement.SEGMENT.id, segment.fold(byteArrayOf(), ByteArray::plus))

    private fun scan(bytes: ByteArray) = runBlocking { MatroskaOpusScan.scan(ByteArrayInputStream(bytes)) }

    private fun identity(vararg timed: Pair<Long, ByteArray>, delayNs: Long = 6_500_000): OpusTrackIdentity {
        val identity = PacketIdentity()
        timed.forEach { (time, packet) -> identity.append(time, packet) }
        return OpusTrackIdentity(opusHeader, delayNs, identity.count, identity.finish())
    }

    private companion object {
        const val EIGHT_BYTE_MARKER: Byte = 0x01
    }

    @Test
    fun theTrackWhosePacketsMatchThePlatformGivesItsPaddedEnd() {
        val bytes = file(
            master(MatroskaElement.INFO, unsigned(MatroskaElement.TIMESTAMP_SCALE, 1_000_000)),
            master(MatroskaElement.TRACKS, opusTrack(1, 6_500_000), opusTrack(2, 6_500_000)),
            unknownSize(
                MatroskaElement.CLUSTER.id,
                unsigned(MatroskaElement.TIMESTAMP, 100) +
                    element(MatroskaElement.SIMPLE_BLOCK.id, block(1, 0, MatroskaLacing.NONE, packets[0])) +
                    element(MatroskaElement.SIMPLE_BLOCK.id, block(2, 0, MatroskaLacing.NONE, packets[2])) +
                    element(MatroskaElement.SIMPLE_BLOCK.id, block(1, 21, MatroskaLacing.NONE, packets[1])),
            ),
            master(
                MatroskaElement.CLUSTER,
                unsigned(MatroskaElement.TIMESTAMP, 141),
                master(
                    MatroskaElement.BLOCK_GROUP,
                    element(MatroskaElement.BLOCK.id, block(1, 0, MatroskaLacing.NONE, packets[2])),
                    signed(MatroskaElement.DISCARD_PADDING, 13_500_000),
                ),
            ),
        )
        val platform = identity(100_000L to packets[0], 121_000L to packets[1], 141_000L to packets[2])

        val end = scan(bytes).endOf(platform)

        assertEquals(MatroskaOpusEnd(140_000, 960, 648, 6_500_000, 140_000), end)
    }

    @Test
    fun platformPacketsMatchingNoTrackFail() {
        val bytes = file(
            master(MatroskaElement.TRACKS, opusTrack(1, 6_500_000)),
            master(
                MatroskaElement.CLUSTER,
                unsigned(MatroskaElement.TIMESTAMP, 0),
                element(MatroskaElement.SIMPLE_BLOCK.id, block(1, 0, MatroskaLacing.NONE, packets[0])),
            ),
        )

        assertThrows(IllegalStateException::class.java) { scan(bytes).endOf(identity(1_000L to packets[0])) }
        assertThrows(IllegalStateException::class.java) {
            scan(bytes).endOf(identity(0L to packets[0], delayNs = 0))
        }
    }

    @Test
    fun lacedPacketsShareTheBlockTimeAndPaddingOnThemIsRejected() {
        val laced = master(
            MatroskaElement.BLOCK_GROUP,
            element(MatroskaElement.BLOCK.id, block(1, 0, MatroskaLacing.XIPH, packets[0], packets[1])),
            signed(MatroskaElement.DISCARD_PADDING, 13_500_000),
        )
        val bytes = file(
            master(MatroskaElement.TRACKS, opusTrack(1, 0)),
            master(MatroskaElement.CLUSTER, unsigned(MatroskaElement.TIMESTAMP, 0), laced),
        )

        val failure = assertThrows(OpusTailFailure::class.java) {
            scan(bytes).endOf(identity(0L to packets[0], 0L to packets[1], delayNs = 0))
        }
        assertEquals(OpusTailProblem.LACED_PADDING, failure.problem)
    }

    @Test
    fun aTimestampScaleAfterTheFirstBlockIsRejected() {
        val bytes = file(
            master(MatroskaElement.TRACKS, opusTrack(1, 0)),
            master(
                MatroskaElement.CLUSTER,
                unsigned(MatroskaElement.TIMESTAMP, 0),
                element(MatroskaElement.SIMPLE_BLOCK.id, block(1, 0, MatroskaLacing.NONE, packets[0])),
            ),
            master(MatroskaElement.INFO, unsigned(MatroskaElement.TIMESTAMP_SCALE, 1_000)),
        )

        assertThrows(IllegalStateException::class.java) { scan(bytes) }
    }

    @Test
    fun aFileOfAnotherDocTypeIsRejected() {
        val bytes = master(MatroskaElement.EBML, text(MatroskaElement.DOC_TYPE, "other")) +
            unknownSize(MatroskaElement.SEGMENT.id, byteArrayOf())

        assertThrows(IllegalArgumentException::class.java) { scan(bytes) }
    }

    @Test
    fun opusPacketsCountTheSamplesOfTheirFrames() {
        assertEquals(960, OpusPacket.frames(byteArrayOf(twentyMilliseconds)))
        assertEquals(1920, OpusPacket.frames(byteArrayOf(0xFD.toByte())))
        assertEquals(1920, OpusPacket.frames(byteArrayOf(0xFE.toByte())))
        assertEquals(2880, OpusPacket.frames(byteArrayOf(0xFF.toByte(), 3)))
        assertEquals(120, OpusPacket.frames(byteArrayOf(0x80.toByte())))
        assertEquals(2880, OpusPacket.frames(byteArrayOf(0x18)))
        assertThrows(IllegalArgumentException::class.java) { OpusPacket.frames(byteArrayOf(0xFF.toByte())) }
        assertThrows(IllegalArgumentException::class.java) { OpusPacket.frames(byteArrayOf(0xFF.toByte(), 0)) }
        assertThrows(IllegalArgumentException::class.java) { OpusPacket.frames(byteArrayOf(0x1B, 3)) }
    }
}
