// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export

import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SampleSizes
import org.halogenos.apps.folio.core.video.SampleTimes
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.BitrateAdvice
import org.halogenos.apps.folio.edit.output.AvailableEncoder
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.output.ResolvedSettings
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.TrimResult
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.export.plan.ExportPlan

const val FRAME_US = 33_333L
const val FRAMES = 60
const val FRAMES_PER_SYNC = 30
const val SAMPLE_BYTES = 50_000
const val ASSET_BYTES = 4_000_000L
val SOURCE_DURATION = MediaDuration(2_000_000)

private val AAC = MimeType("audio/mp4a-latm")

private data object EightBitProfile : EncoderProfile {
    override val depth: ProfileDepth get() = ProfileDepth.EIGHT_BIT_420
    override val value: Int get() = 1
}

fun sourceSamples(frames: Int = FRAMES, framesPerSync: Int = FRAMES_PER_SYNC): TrackSamples {
    val times = LongArray(frames) { it * FRAME_US }
    return TrackSamples(
        SampleTimes.of(times),
        SampleTimes.of(times.filterIndexed { index, _ -> index % framesPerSync == 0 }.toLongArray()),
        bytes = frames * SAMPLE_BYTES.toLong(),
        maxSampleSize = SAMPLE_BYTES,
        encrypted = false,
        sizes = SampleSizes.of(IntArray(frames) { SAMPLE_BYTES }),
    )
}

fun sourceFacts(
    audio: Boolean = true,
    secondVideo: Boolean = false,
    samples: TrackSamples = sourceSamples(),
): SourceFacts {
    val video = TrackFormat.Video(
        VideoCodec.AVC,
        SOURCE_DURATION,
        bitRate = BitRate(12_000_000),
        size = PixelSize(1920, 1080),
        rotation = Rotation.DEGREES_0,
        layout = DecodedLayout.SDR_EIGHT_BIT_420,
    )
    val sound = SourceTrack(TrackFormat.Audio(AAC, SOURCE_DURATION, BitRate(128_000), 48_000, 2), samples)
    val tracks = listOf(SourceTrack(video, samples)) + listOfNotNull(
        sound.takeIf { audio },
        SourceTrack(video, samples).takeIf { secondVideo },
    )
    return SourceFacts(SourceIdentity("source"), assetLength = ASSET_BYTES, tracks)
}

fun originalSettings(facts: SourceFacts) = ResolvedSettings(
    VideoCodec.AVC,
    shortSide = null,
    upscale = UpscaleFilter.STANDARD,
    videoBitrate = BitrateAdvice.original(facts),
    fpsCap = null,
    audioBitrate = null,
)

fun exportPlan(
    facts: SourceFacts,
    cuts: VideoCuts = VideoCuts(facts.duration),
    settings: ResolvedSettings = originalSettings(facts),
): ExportPlan {
    val encoder = AvailableEncoder(
        "encoder",
        VideoCodec.AVC,
        hardware = true,
        alignment = FrameAlignment.EVEN,
        bitrateRange = BitRate(100_000)..BitRate(40_000_000),
        profiles = setOf(EightBitProfile),
        inputs = EncoderInput.entries.toSet(),
    )
    val target = PlanTarget.Export(ResolvedOutput(settings, encoder, alternates = emptyList()))
    return RenderPlanner(VideoDocument(cuts), facts, ModuleRegistry(emptyList())).plan(target, LoudnessLookup.PENDING)
}

fun trimmedCuts(facts: SourceFacts, startUs: Long, endUs: Long): VideoCuts =
    (VideoCuts(facts.duration).trim(SourceTime(startUs), SourceTime(endUs), facts.frames) as TrimResult.Trimmed).cuts
