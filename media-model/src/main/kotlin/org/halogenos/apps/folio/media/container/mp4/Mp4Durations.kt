// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.core.video.MediaDuration

sealed interface Mp4Track {
    val end: MediaDuration

    data class Video(override val end: MediaDuration) : Mp4Track

    data class Audio(override val end: MediaDuration, val packets: Int, val clock: AudioPacketClock) : Mp4Track
}

private const val TRACK_ID_NARROW = 12
private const val TRACK_ID_WIDE = 20
private const val TRACK_DURATION_NARROW = 20
private const val TRACK_DURATION_WIDE = 28
private const val TIMESCALE_NARROW = 12
private const val TIMESCALE_WIDE = 20
private const val MEDIA_DURATION_NARROW = 16
private const val MEDIA_DURATION_WIDE = 24
private const val EDIT_COUNT = 4
private const val EDIT_FIRST_ENTRY = 8
private const val EDIT_ENTRY_NARROW = 12
private const val EDIT_ENTRY_WIDE = 20
private const val EDIT_MEDIA_TIME_NARROW = 12
private const val EDIT_MEDIA_TIME_WIDE = 16
private const val EDIT_RATE_NARROW = 16
private const val EDIT_RATE_WIDE = 24
private const val EDIT_NORMAL_RATE = 0x00010000L
private const val EDIT_WIDE_VERSION = 0x01000000
private const val EDIT_ENTRIES = 1
private const val EDIT_FIRST_MEDIA_SAMPLE = 0L
private const val TABLE_ENTRY_COUNT = 4
private const val TABLE_FIRST_ENTRY = 8
private const val DECODING_TIME_ENTRY = 8
private const val DECODING_TIME_DELTA = 4
private const val FIELD_BYTES = Versioned.NARROW_BYTES
private const val FIRST_TRACK_ID = 1L

object Mp4Durations {
    fun write(file: File, tracks: List<Mp4Track>) {
        require(tracks.isNotEmpty() && tracks.none { it.end.isZero }) { "Every track presents for a while" }
        RandomAccessFile(file, "rw").use { output ->
            val reader = Mp4Reader(output)
            val planned = reader.planFor(output.length(), tracks)
            val plan = planned.growth?.let { growth ->
                reader.grow(growth, output.length())
                val grown = reader.planFor(output.length(), tracks)
                check(grown.growth == null) { "Every audio track holds its edit once the movie grew" }
                grown
            } ?: planned
            plan.changes.forEach(reader::write)
            output.fd.sync()
        }
    }
}

private class DurationPlan(val changes: List<FieldChange>, val growth: MovieGrowth?)

private class Timescale(val ticksPerSecond: Long, val duration: Field) {
    fun ticks(time: MediaDuration): Long = time.duration.ticksAt(ticksPerSecond, TickRounding.NEAREST)
}

private fun Mp4Reader.timescale(box: Box): Timescale {
    val version = versioned(box)
    val scale = u32(box.at(version.narrowOrWide(TIMESCALE_NARROW, TIMESCALE_WIDE), FIELD_BYTES))
    check(scale > 0) { "An MP4 timescale is positive" }
    return Timescale(scale, version.field(box, MEDIA_DURATION_NARROW, MEDIA_DURATION_WIDE))
}

private fun Mp4Reader.planFor(length: Long, tracks: List<Mp4Track>): DurationPlan {
    val movie = boxes(0, length).single { it.code == BoxType.MOVIE.code }
    val movieScale = timescale(child(movie, BoxType.MOVIE_HEADER))
    val trackBoxes = children(movie).filter { it.code == BoxType.TRACK.code }
    check(trackBoxes.size == tracks.size) { "The MP4 file holds ${trackBoxes.size} tracks, not ${tracks.size}" }
    val changes = mutableListOf(movieScale.duration.change(movieScale.ticks(tracks.maxOf(Mp4Track::end))))
    val insertions = mutableListOf<TrackInsertion>()
    tracks.zip(trackBoxes).forEachIndexed { index, (track, box) ->
        val header = child(box, BoxType.TRACK_HEADER)
        val version = versioned(header)
        val id = u32(header.at(version.narrowOrWide(TRACK_ID_NARROW, TRACK_ID_WIDE), FIELD_BYTES))
        check(id == FIRST_TRACK_ID + index) { "MP4 track $index carries the id $id" }
        val media = child(box, BoxType.MEDIA)
        when (track) {
            is Mp4Track.Video -> check(handler(media) == HandlerKind.VIDEO) { "MP4 track $index is no video track" }
            is Mp4Track.Audio -> {
                checkAudio(media, track, index)
                val presentation = movieScale.ticks(track.end)
                changes += version.field(header, TRACK_DURATION_NARROW, TRACK_DURATION_WIDE).change(presentation)
                val edits = children(box).filter { it.code == BoxType.EDITS.code }
                check(edits.size <= 1) { "MP4 track $index holds ${edits.size} edit boxes" }
                val existing = edits.singleOrNull()
                if (existing == null) {
                    check(track.clock.primingSamples == EDIT_FIRST_MEDIA_SAMPLE) { "The audio priming edit is missing" }
                    insertions += TrackInsertion(box, position = header.end, presentationEdit(presentation))
                } else {
                    changes += primingEdit(existing, track.clock).change(presentation)
                }
            }
        }
    }
    return DurationPlan(changes, planGrowth(movie, insertions, length))
}

private fun Mp4Reader.checkAudio(media: Box, track: Mp4Track.Audio, index: Int) {
    check(handler(media) == HandlerKind.SOUND) { "MP4 track $index is no sound track" }
    track.clock.checkCovers(track.packets, track.end)
    val scale = timescale(child(media, BoxType.MEDIA_HEADER))
    check(scale.ticksPerSecond == track.clock.rate.hertz.toLong()) { "The audio media clock changed its rate" }
    check(value(scale.duration) == track.clock.codedSamples(track.packets)) { "The audio media duration changed" }
    val table = child(child(child(media, BoxType.MEDIA_INFORMATION), BoxType.SAMPLE_TABLE), BoxType.DECODING_TIMES)
    check(versioned(table).version == 0 && u32(table.at(0, FIELD_BYTES)) == 0L) { "Unexpected MP4 sample times" }
    val entries = u32(table.at(TABLE_ENTRY_COUNT, FIELD_BYTES))
    check(Math.multiplyExact(entries, DECODING_TIME_ENTRY.toLong()) == table.end - table.body - TABLE_FIRST_ENTRY) {
        "The MP4 sample time table is truncated"
    }
    val counted = (0 until entries).fold(0L) { total, entry ->
        val offset = table.body + TABLE_FIRST_ENTRY + entry * DECODING_TIME_ENTRY
        check(u32(offset + DECODING_TIME_DELTA) == track.clock.samplesPerPacket) { "The audio sample clock changed" }
        Math.addExact(total, u32(offset))
    }
    check(counted == track.packets.toLong()) { "The audio track holds $counted packets, not ${track.packets}" }
}

private fun Mp4Reader.primingEdit(edits: Box, clock: AudioPacketClock): Field {
    val edit = child(edits, BoxType.EDIT_LIST)
    val version = versioned(edit)
    check(u32(edit.at(EDIT_COUNT, FIELD_BYTES)) == EDIT_ENTRIES.toLong()) { "Unexpected audio edits" }
    val entryBytes = version.narrowOrWide(EDIT_ENTRY_NARROW, EDIT_ENTRY_WIDE)
    check(edit.end == edit.at(EDIT_FIRST_ENTRY, entryBytes) + entryBytes) { "Unexpected audio edit size" }
    val mediaTime = version.field(edit, EDIT_MEDIA_TIME_NARROW, EDIT_MEDIA_TIME_WIDE)
    check(value(mediaTime) == clock.primingSamples) { "The audio priming edit changed" }
    val rate = u32(edit.at(version.narrowOrWide(EDIT_RATE_NARROW, EDIT_RATE_WIDE), FIELD_BYTES))
    check(rate == EDIT_NORMAL_RATE) { "The audio edit changes the playback rate" }
    return version.field(edit, EDIT_FIRST_ENTRY, EDIT_FIRST_ENTRY)
}

private fun presentationEdit(presentation: Long): ByteArray {
    val wide = presentation > Mp4Reader.UNSIGNED_INT
    val listSize = Mp4Reader.COMPACT_HEADER + EDIT_FIRST_ENTRY + if (wide) EDIT_ENTRY_WIDE else EDIT_ENTRY_NARROW
    val editsSize = Mp4Reader.COMPACT_HEADER + listSize
    return ByteBuffer.allocate(editsSize).apply {
        putInt(editsSize).put(BoxType.EDITS.bytes)
        putInt(listSize).put(BoxType.EDIT_LIST.bytes)
        putInt(if (wide) EDIT_WIDE_VERSION else 0).putInt(EDIT_ENTRIES)
        if (wide) {
            putLong(presentation).putLong(EDIT_FIRST_MEDIA_SAMPLE)
        } else {
            putInt(presentation.toInt()).putInt(EDIT_FIRST_MEDIA_SAMPLE.toInt())
        }
        putInt(EDIT_NORMAL_RATE.toInt())
    }.array()
}
