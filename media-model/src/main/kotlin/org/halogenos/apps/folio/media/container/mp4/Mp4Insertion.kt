// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import java.nio.ByteBuffer

internal class TrackInsertion(val track: Box, val position: Long, val bytes: ByteArray) {
    init {
        require(track.code == BoxType.TRACK.code) { "Boxes are inserted into MP4 tracks, not ${track.code}" }
        require(position in track.body..track.end) { "An inserted box lies inside the body of its track" }
    }
}

internal sealed interface GrownMoviePlace {
    data object LastBox : GrownMoviePlace

    class FollowingFreeSpace(val remainder: ByteArray) : GrownMoviePlace

    data object FileEnd : GrownMoviePlace
}

internal class MovieGrowth(val movie: Box, val bytes: ByteArray, val place: GrownMoviePlace)

internal fun Mp4Reader.planGrowth(movie: Box, insertions: List<TrackInsertion>, length: Long): MovieGrowth? {
    if (insertions.isEmpty()) return null
    val grown = grownMovie(movie, insertions)
    val added = grown.size - movie.size
    val following = boxes(movie.end, length)
    val next = following.firstOrNull()
    val place = when {
        next == null -> GrownMoviePlace.LastBox
        next.code == BoxType.FREE.code && next.absorbs(added) ->
            GrownMoviePlace.FollowingFreeSpace(if (next.size == added) byteArrayOf() else freeHeader(next.size - added))
        else -> {
            check(u32(following.last().start) != 0L) { "The last MP4 box extends to the end of the file" }
            GrownMoviePlace.FileEnd
        }
    }
    return MovieGrowth(movie, grown, place)
}

internal fun Mp4Reader.grow(growth: MovieGrowth, length: Long) {
    val movie = growth.movie
    when (val place = growth.place) {
        GrownMoviePlace.LastBox -> write(movie.start, growth.bytes)
        is GrownMoviePlace.FollowingFreeSpace -> {
            write(movie.start, growth.bytes)
            write(movie.start + growth.bytes.size, place.remainder)
        }
        GrownMoviePlace.FileEnd -> {
            write(length, growth.bytes)
            write(movie.start + Mp4Reader.SIZE_BYTES, BoxType.FREE.bytes)
        }
    }
}

private fun Box.absorbs(added: Long): Boolean = size == added || size - added >= Mp4Reader.COMPACT_HEADER

private fun freeHeader(size: Long): ByteArray {
    check(size <= Mp4Reader.UNSIGNED_INT) { "A free MP4 box of $size bytes overflows its size field" }
    return ByteBuffer.allocate(Mp4Reader.COMPACT_HEADER).putInt(size.toInt()).put(BoxType.FREE.bytes).array()
}

private fun Mp4Reader.grownMovie(movie: Box, insertions: List<TrackInsertion>): ByteArray {
    require(insertions.all { it.track.start >= movie.body && it.track.end <= movie.end }) {
        "Inserted boxes lie inside tracks of the movie"
    }
    val original = read(movie)
    val ordered = insertions.sortedBy(TrackInsertion::position)
    val grown = ByteBuffer.allocate(Math.toIntExact(movie.size + ordered.sumOf { it.bytes.size.toLong() }))
    var copied = 0
    for (insertion in ordered) {
        val position = Math.toIntExact(insertion.position - movie.start)
        grown.put(original, copied, position - copied).put(insertion.bytes)
        copied = position
    }
    grown.put(original, copied, original.size - copied)
    ordered.groupBy(TrackInsertion::track).forEach { (track, inside) ->
        val shift = ordered.filter { it.position <= track.start }.sumOf { it.bytes.size }
        grown.resize(track, offset = Math.toIntExact(track.start - movie.start) + shift, inside.sumOf { it.bytes.size })
    }
    grown.resize(movie, offset = 0, ordered.sumOf { it.bytes.size })
    return grown.array()
}

private fun ByteBuffer.resize(box: Box, offset: Int, added: Int) {
    val size = Math.addExact(box.size, added.toLong())
    if (box.large) {
        putLong(offset + Mp4Reader.COMPACT_HEADER, size)
    } else {
        check(size <= Mp4Reader.UNSIGNED_INT) { "The MP4 box ${box.code} of $size bytes overflows its size field" }
        putInt(offset, size.toInt())
    }
}
