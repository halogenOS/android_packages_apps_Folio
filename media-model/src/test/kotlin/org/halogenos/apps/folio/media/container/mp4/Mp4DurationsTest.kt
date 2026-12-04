// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Mp4DurationsTest {
    private val aac = AudioPacketClock(SampleRate(48_000), samplesPerPacket = 1024, primingSamples = 2048)
    private val unprimed = aac.copy(primingSamples = 0)
    private val unprimedTrack = Mp4Track.Audio(MediaDuration(4_166_666), packets = 196, unprimed)
    private val ftyp = box("ftyp", byteArrayOf(1, 2, 3, 4))
    private val mdat = box("mdat", ByteArray(257) { it.toByte() })

    @Test
    fun presentationEndsChangeWithoutChangingCodedDurationPrimingOrPayload() {
        for (wide in listOf(false, true)) {
            val before = fixture(wide)
            val expected = before.copyOf()
            putDuration(expected, "mvhd", if (wide) 24 else 16, 41_667, wide)
            putDuration(expected, "tkhd", if (wide) 28 else 20, 41_667, wide)
            putDuration(expected, "elst", 8, 41_667, wide)
            withFile(before) { file ->
                Mp4Durations.write(file, listOf(Mp4Track.Audio(MediaDuration(4_166_666), packets = 198, aac)))
                assertArrayEquals(expected, file.readBytes())
            }
        }
    }

    @Test
    fun shorterAudioDoesNotShortenTheMovieOrChangeVideoTiming() {
        val before = fixture(wide = false, packets = 96, video = true)
        val expected = before.copyOf()
        putDuration(expected, "tkhd", 20, 20_000, wide = false, occurrence = 1)
        putDuration(expected, "elst", 8, 20_000, wide = false)
        withFile(before) { file ->
            Mp4Durations.write(
                file,
                listOf(
                    Mp4Track.Video(MediaDuration(5_800_000)),
                    Mp4Track.Audio(MediaDuration(2_000_000), packets = 96, aac),
                ),
            )
            assertArrayEquals(expected, file.readBytes())
        }
    }

    @Test
    fun anUnexpectedCodedClockOrPrimingFailsBeforeAnyFieldIsWritten() {
        val changedClock = fixture(wide = false).also { ByteBuffer.wrap(it).putInt(body(it, "stts") + 12, 1000) }
        val changedPriming = fixture(wide = false).also { ByteBuffer.wrap(it).putInt(body(it, "elst") + 12, 0) }
        val truncated = fixture(wide = false).also { ByteBuffer.wrap(it).putInt(body(it, "moov") - 8, Int.MAX_VALUE) }
        for (before in listOf(changedClock, changedPriming, truncated)) {
            withFile(before) { file ->
                assertThrows(IllegalStateException::class.java) {
                    Mp4Durations.write(file, listOf(Mp4Track.Audio(MediaDuration(4_166_666), packets = 198, aac)))
                }
                assertArrayEquals(before, file.readBytes())
            }
        }
    }

    @Test
    fun anUnprimedTrackAtTheEndOfTheFileGainsAnEditThatEndsItsPresentation() {
        val before = ftyp + mdat + movie(packets = 196, edit = null)
        withFile(before) { file ->
            Mp4Durations.write(file, listOf(unprimedTrack))
            assertArrayEquals(ftyp + mdat + presentedUnprimedMovie(), file.readBytes())
        }
    }

    @Test
    fun anUnprimedTrackGainsItsEditFromTheFreeSpaceAfterTheMovie() {
        val after = presentedUnprimedMovie()
        val added = after.size - movie(packets = 196, edit = null).size
        for (spare in listOf(added, added + 8, added + 100)) {
            val before = ftyp + movie(packets = 196, edit = null) + box("free", ByteArray(spare - 8)) + mdat
            val remainder = if (spare == added) byteArrayOf() else box("free", ByteArray(spare - added - 8))
            withFile(before) { file ->
                Mp4Durations.write(file, listOf(unprimedTrack))
                assertArrayEquals(ftyp + after + remainder + mdat, file.readBytes())
            }
        }
    }

    @Test
    fun anUnprimedTrackWithoutRoomBeforeTheMediaMovesTheMovieToTheEnd() {
        val after = presentedUnprimedMovie()
        val added = after.size - movie(packets = 196, edit = null).size
        for (spare in listOf(added - 1, added + 7)) {
            val free = box("free", ByteArray(spare - 8))
            val before = ftyp + movie(packets = 196, edit = null) + free + mdat
            withFile(before) { file ->
                Mp4Durations.write(file, listOf(unprimedTrack))
                assertArrayEquals(ftyp + vacatedMovie() + free + mdat + after, file.readBytes())
            }
        }
        withFile(ftyp + movie(packets = 196, edit = null) + mdat) { file ->
            Mp4Durations.write(file, listOf(unprimedTrack))
            assertArrayEquals(ftyp + vacatedMovie() + mdat + after, file.readBytes())
        }
    }

    @Test
    fun aMovieCannotMovePastMediaThatExtendsToTheEndOfTheFile() {
        val openEnded = mdat.copyOf().also { ByteBuffer.wrap(it).putInt(0, 0) }
        val before = ftyp + movie(packets = 196, edit = null) + openEnded
        withFile(before) { file ->
            assertThrows(IllegalStateException::class.java) { Mp4Durations.write(file, listOf(unprimedTrack)) }
            assertArrayEquals(before, file.readBytes())
        }
    }

    @Test
    fun aPrimedTrackWithoutAnEditFailsBeforeAnyFieldIsWritten() {
        val before = ftyp + mdat + movie(packets = 198, edit = null)
        withFile(before) { file ->
            assertThrows(IllegalStateException::class.java) {
                Mp4Durations.write(file, listOf(Mp4Track.Audio(MediaDuration(4_166_666), packets = 198, aac)))
            }
            assertArrayEquals(before, file.readBytes())
        }
    }

    @Test
    fun aTrackWithTwoEditBoxesFailsBeforeAnyFieldIsWritten() {
        val unprimedEdit = Edit(segment = 41_667, priming = 0)
        val primed = ftyp + mdat + movie(packets = 198, primedEdit(packets = 198), editCopies = 2)
        val unprimed = ftyp + mdat + movie(packets = 196, unprimedEdit, editCopies = 2)
        val primedTrack = Mp4Track.Audio(MediaDuration(4_166_666), packets = 198, aac)
        for ((before, track) in listOf(primed to primedTrack, unprimed to unprimedTrack)) {
            withFile(before) { file ->
                assertThrows(IllegalStateException::class.java) { Mp4Durations.write(file, listOf(track)) }
                assertArrayEquals(before, file.readBytes())
            }
        }
    }

    private class Edit(val segment: Long, val priming: Long)

    private fun presentedUnprimedMovie() =
        movie(packets = 196, edit = Edit(segment = 41_667, priming = 0), presentation = 41_667)

    private fun vacatedMovie() = movie(packets = 196, edit = null).also { "free".toByteArray().copyInto(it, 4) }

    private fun primedEdit(packets: Int) = Edit(segment = (packets * 1024L - 2048) * 10_000 / 48_000, priming = 2048)

    private fun fixture(wide: Boolean, packets: Int = 198, video: Boolean = false): ByteArray =
        ftyp + mdat + movie(packets, primedEdit(packets), wide = wide, video = video)

    private fun movie(
        packets: Int,
        edit: Edit?,
        wide: Boolean = false,
        video: Boolean = false,
        presentation: Long? = null,
        editCopies: Int = 1,
    ): ByteArray {
        val samples = packets * 1024L
        val codedTicks = (samples * 10_000 + 24_000) / 48_000
        val movie = box("mvhd", duration(wide, 10_000, if (video) 58_000 else presentation ?: codedTicks))
        val audioHeader = box("tkhd", trackHeader(wide, if (video) 2 else 1, presentation ?: codedTicks))
        val decodingTimes = bytes {
            writeInt(0)
            writeInt(1)
            writeInt(packets)
            writeInt(1024)
        }
        val media = box(
            "mdia",
            box("mdhd", duration(wide, 48_000, samples)) + handler("soun") +
                box("minf", box("stbl", box("stts", decodingTimes))),
        )
        val edits = edit?.let {
            box(
                "edts",
                box(
                    "elst",
                    bytes {
                        writeInt(if (wide) 0x01000000 else 0)
                        writeInt(1)
                        if (wide) {
                            writeLong(edit.segment)
                            writeLong(edit.priming)
                        } else {
                            writeInt(edit.segment.toInt())
                            writeInt(edit.priming.toInt())
                        }
                        writeInt(0x00010000)
                    },
                ),
            )
        } ?: byteArrayOf()
        val videoTrack = if (video) {
            box("trak", box("tkhd", trackHeader(wide, 1, 58_000)) + box("mdia", handler("vide")))
        } else {
            byteArrayOf()
        }
        val trackEdits = List(editCopies) { edits }.fold(byteArrayOf(), ByteArray::plus)
        return box("moov", movie + videoTrack + box("trak", audioHeader + trackEdits + media))
    }

    private fun handler(kind: String) = box(
        "hdlr",
        bytes {
            writeLong(0)
            writeBytes(kind)
        },
    )

    private fun duration(wide: Boolean, scale: Int, ticks: Long): ByteArray = bytes {
        writeVersionAndTimes(wide)
        writeInt(scale)
        if (wide) writeLong(ticks) else writeInt(ticks.toInt())
    }

    private fun trackHeader(wide: Boolean, id: Int, ticks: Long): ByteArray = bytes {
        writeVersionAndTimes(wide)
        writeInt(id)
        writeInt(0)
        if (wide) writeLong(ticks) else writeInt(ticks.toInt())
    }

    private fun DataOutputStream.writeVersionAndTimes(wide: Boolean) {
        writeInt(if (wide) 0x01000000 else 0)
        if (wide) {
            writeLong(0)
            writeLong(0)
        } else {
            writeInt(0)
            writeInt(0)
        }
    }

    private fun body(bytes: ByteArray, type: String, occurrence: Int = 0): Int {
        val marker = type.toByteArray(Charsets.US_ASCII)
        return bytes.indices.filter { start ->
            start + marker.size <= bytes.size && marker.indices.all { bytes[start + it] == marker[it] }
        }[occurrence] + marker.size
    }

    private fun putDuration(
        bytes: ByteArray,
        type: String,
        offset: Int,
        ticks: Long,
        wide: Boolean,
        occurrence: Int = 0,
    ) {
        val position = body(bytes, type, occurrence) + offset
        val buffer = ByteBuffer.wrap(bytes)
        if (wide) buffer.putLong(position, ticks) else buffer.putInt(position, ticks.toInt())
    }

    private fun box(type: String, body: ByteArray): ByteArray = bytes {
        writeInt(body.size + 8)
        writeBytes(type)
        write(body)
    }

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { output -> DataOutputStream(output).use { it.write() } }.toByteArray()

    private fun withFile(bytes: ByteArray, test: (File) -> Unit) {
        val file = File.createTempFile("mp4-durations-", ".mp4")
        try {
            file.writeBytes(bytes)
            test(file)
        } finally {
            file.delete()
        }
    }
}
