// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SampleSizes
import org.halogenos.apps.folio.core.video.SampleTimes
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.RemoveResult
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.TrimResult
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.VideoCuts

fun seconds(value: Long): Long = MediaDuration.ofSeconds(value).us

fun duration(us: Long) = MediaDuration(us)

fun source(us: Long) = SourceTime(us)

fun result(us: Long) = ResultTime(us)

fun sourceSpan(startUs: Long, endUs: Long) = SourceInterval(SourceTime(startUs), SourceTime(endUs))

fun resultSpan(startUs: Long, endUs: Long) = ResultInterval(ResultTime(startUs), ResultTime(endUs))

val AAC = MimeType("audio/mp4a-latm")

fun samples(times: LongArray, syncTimes: LongArray = LongArray(0), size: Int = 0, encrypted: Boolean = false) =
    TrackSamples(
        SampleTimes.of(times),
        SampleTimes.of(syncTimes),
        bytes = times.size * size.toLong(),
        maxSampleSize = if (times.isEmpty()) 0 else size,
        encrypted = encrypted,
        sizes = SampleSizes.of(IntArray(times.size) { size }),
    )

fun videoFormat(durationUs: Long?) =
    TrackFormat.Video(
        VideoCodec.AVC,
        durationUs?.let(::MediaDuration),
        bitRate = null,
        size = PixelSize(640, 360),
        rotation = Rotation.DEGREES_0,
        layout = DecodedLayout.SDR_EIGHT_BIT_420,
    )

fun videoTrack(durationUs: Long, samples: TrackSamples) = SourceTrack(videoFormat(durationUs), samples)

fun audioTrack(sampleRate: Int = 48_000, channels: Int = 2) =
    SourceTrack(TrackFormat.Audio(AAC, null, null, sampleRate, channels), samples(LongArray(0)))

fun videoFacts(frameTimes: LongArray, durationUs: Long, identity: String = "source", audio: Boolean = false) =
    SourceFacts(
        SourceIdentity(identity),
        assetLength = null,
        listOf(videoTrack(durationUs, samples(frameTimes))) + listOfNotNull(audioTrack().takeIf { audio }),
    )

fun everySecond(durationSeconds: Long): LongArray = LongArray(durationSeconds.toInt()) { seconds(it.toLong()) }

fun SourceFacts.withVideo(change: TrackFormat.Video.() -> TrackFormat.Video): SourceFacts {
    val changed = SourceTrack(video.change(), tracks[videoIndex].samples)
    return copy(tracks = tracks.mapIndexed { index, track -> if (index == videoIndex) changed else track })
}

fun cutsOf(durationUs: Long) = VideoCuts(MediaDuration(durationUs))

fun VideoCuts.splitting(timeUs: Long) = split(SplitResult.Splits(SourceTime(timeUs)))

fun VideoCuts.removing(part: SourceInterval): VideoCuts =
    (remove(part, framesAtEdges(start)) as RemoveResult.Removed).cuts

fun VideoCuts.trimmed(startUs: Long, endUs: Long): VideoCuts =
    (trim(SourceTime(startUs), SourceTime(endUs), framesAtEdges(SourceTime(startUs))) as TrimResult.Trimmed).cuts

private fun VideoCuts.framesAtEdges(trimStart: SourceTime): FrameIndex {
    val times = (boundaries + start + trimStart).filter { it < sourceEnd }.map { it.us }
    return FrameIndex.of(times.distinct().sorted().toLongArray())
}
