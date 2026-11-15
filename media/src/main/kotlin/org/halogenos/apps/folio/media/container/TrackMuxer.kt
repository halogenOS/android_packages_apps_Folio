// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.container.mp4.AudioPacketClock
import org.halogenos.apps.folio.media.container.mp4.Mp4Durations
import org.halogenos.apps.folio.media.container.mp4.Mp4Track
import org.halogenos.apps.folio.media.container.mp4.MuxerClock

private val carriedStrings = listOf(MediaFormat.KEY_LANGUAGE)
private val carriedFlags =
    listOf(MediaFormat.KEY_IS_DEFAULT, MediaFormat.KEY_IS_AUTOSELECT, MediaFormat.KEY_IS_FORCED_SUBTITLE)
private const val MUXER_TIMESCALE_KEY = "time-scale"

sealed class MuxedTrack(
    val spool: PacketSpool,
    val format: MediaFormat,
    val metadata: MediaFormat,
    val end: MediaDuration,
) {
    init {
        val last = checkNotNull(spool.packets.lastOrNull()) { "A muxed track holds packets" }
        require(end.us > last.timeUs) { "A track ends after its last packet" }
    }

    internal abstract val mp4: Mp4Track

    internal abstract val terminalTimeUs: Long

    internal open fun muxerFormat(): MediaFormat = MediaFormat(format).apply {
        carriedStrings.forEach { key -> metadata.getString(key)?.let { setString(key, it) } }
        carriedFlags.filter(metadata::containsKey).forEach { key -> setInteger(key, metadata.getInteger(key)) }
    }

    class Video(spool: PacketSpool, format: MediaFormat, metadata: MediaFormat, end: MediaDuration) :
        MuxedTrack(spool, format, metadata, end) {
        override val mp4: Mp4Track get() = Mp4Track.Video(end)

        override val terminalTimeUs: Long get() = MuxerClock.terminalTimeUs(end, spool.packets.first().timeUs)

        override fun muxerFormat(): MediaFormat = super.muxerFormat().apply {
            setInteger(MUXER_TIMESCALE_KEY, Math.toIntExact(1.seconds.inWholeMicroseconds))
        }
    }

    class Audio(
        spool: PacketSpool,
        format: MediaFormat,
        metadata: MediaFormat,
        end: MediaDuration,
        val clock: AudioPacketClock,
    ) : MuxedTrack(spool, format, metadata, end) {
        override val mp4: Mp4Track get() = Mp4Track.Audio(end, spool.packets.size, clock)

        override val terminalTimeUs: Long get() = clock.mediaDuration(spool.packets.size).us
    }
}

object TrackMuxer {
    suspend fun assemble(tracks: List<MuxedTrack>, destination: File, rotation: Rotation, written: StageProgress) {
        require(tracks.isNotEmpty()) { "A result holds a track" }
        val muxer = MediaMuxer(destination.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            muxer.setOrientationHint(rotation.degrees)
            val indices = tracks.map { muxer.addTrack(it.muxerFormat()) }
            muxer.start()
            interleave(tracks, muxer, indices, written)
            muxer.stop()
        } finally {
            muxer.release()
        }
        Mp4Durations.write(destination, tracks.map(MuxedTrack::mp4))
    }

    private suspend fun interleave(
        tracks: List<MuxedTrack>,
        muxer: MediaMuxer,
        indices: List<Int>,
        written: StageProgress,
    ) {
        val readers = mutableListOf<RandomAccessFile>()
        try {
            tracks.mapTo(readers) { RandomAccessFile(it.spool.file, "r") }
            val positions = IntArray(tracks.size)
            var buffer = ByteBuffer.allocateDirect(0)
            val info = MediaCodec.BufferInfo()
            var bytes = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val next = tracks.indices.filter { positions[it] < tracks[it].spool.packets.size }
                    .minByOrNull { tracks[it].spool.packets[positions[it]].timeUs } ?: break
                val packet = tracks[next].spool.packets[positions[next]++]
                if (buffer.capacity() < packet.size) buffer = ByteBuffer.allocateDirect(packet.size)
                buffer.clear().limit(packet.size)
                val channel = readers[next].channel.position(packet.offset)
                while (buffer.hasRemaining()) check(channel.read(buffer) > 0) { "A spooled packet is truncated" }
                buffer.flip()
                info.set(0, packet.size, packet.timeUs, if (packet.keyframe) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(indices[next], buffer, info)
                bytes = Math.addExact(bytes, packet.size.toLong())
                written.reach(bytes)
            }
            val empty = ByteBuffer.allocateDirect(0)
            tracks.forEachIndexed { index, track ->
                info.set(0, 0, track.terminalTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                muxer.writeSampleData(indices[index], empty, info)
            }
        } finally {
            readers.forEach(RandomAccessFile::close)
        }
    }
}
