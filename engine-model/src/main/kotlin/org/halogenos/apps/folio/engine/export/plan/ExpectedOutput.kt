// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.edit.output.AacBitrate
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.render.frameRateCap
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.audio.aac.wanted

sealed interface TrackOrigin {
    data class Source(val index: Int) : TrackOrigin {
        init {
            require(index >= 0) { "A source track index is never negative" }
        }
    }

    data object Added : TrackOrigin
}

sealed interface ExpectedTrack {
    val origin: TrackOrigin

    data class Video(
        override val origin: TrackOrigin.Source,
        val geometry: OutputGeometry,
        val frames: List<ResultTime>,
        val codec: VideoCodec?,
    ) : ExpectedTrack {
        init {
            require(frames.isNotEmpty()) { "A video track keeps at least one frame" }
        }
    }

    data class Audio(override val origin: TrackOrigin, val rate: BitRate) : ExpectedTrack
}

private val ADDED_AUDIO_RATE = BitRate.ofKbps(128)

data class ExpectedOutput(val tracks: List<ExpectedTrack>, val duration: MediaDuration) {
    init {
        require(tracks.isNotEmpty()) { "A result holds a track" }
    }

    val video: List<ExpectedTrack.Video> get() = tracks.filterIsInstance<ExpectedTrack.Video>()

    companion object {
        fun of(request: RenderRequest, facts: SourceFacts, route: ExportRoute): ExpectedOutput {
            val plan = request.plan
            val keepsVideo = request.container.keepsVideo
            val settings = request.output.settings
            if (keepsVideo && route != ExportRoute.COPY && facts.tracks.count { it.format is TrackFormat.Video } > 1) {
                throw ExportRefusal.SeveralVideoTracks.failure()
            }
            val source = facts.tracks.withIndex().mapNotNull { (index, track) ->
                val origin = TrackOrigin.Source(index)
                when (val format = track.format) {
                    is TrackFormat.Video -> if (keepsVideo) {
                        val main = index == facts.videoIndex
                        val frames = if (main) facts.frames else track.frameIndex(facts)
                        ExpectedTrack.Video(
                            origin,
                            geometry = if (main) plan.video.geometry else OutputGeometry.of(format),
                            frames = plan.timeline.expectedFrames(frames, plan.target.frameRateCap),
                            codec = if (route == ExportRoute.ENCODE) settings.codec else format.codec,
                        )
                    } else {
                        null
                    }
                    is TrackFormat.Audio -> plan.audio?.let {
                        val channels = ChannelCount(format.channelCount)
                        ExpectedTrack.Audio(origin, AacBitrate.wanted(format.bitRate, channels, settings.audioBitrate))
                    }
                    is TrackFormat.Other -> null
                }
            }
            val added = ExpectedTrack.Audio(TrackOrigin.Added, settings.audioBitrate ?: ADDED_AUDIO_RATE)
                .takeIf { !facts.hasAudio && plan.audio?.added != null }
            val tracks = source + listOfNotNull(added)
            if (tracks.isEmpty()) throw ExportRefusal.NoResultTrack.failure()
            return ExpectedOutput(tracks, plan.timeline.duration)
        }

        private fun SourceTrack.frameIndex(facts: SourceFacts): FrameIndex = FrameIndex.of(
            samples.times.toLongArray(),
            presentationEnd = facts.end,
            syncTimes = samples.syncTimes.toLongArray(),
        )
    }
}
