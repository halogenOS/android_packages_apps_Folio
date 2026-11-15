// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.nameWithoutExtension

internal class InspectionFixtures(private val tools: MediaTools) {
    fun generate(directory: Path) {
        directory.createDirectories()
        val inspection = directory.resolve(InspectionClips.INSPECTION)
        staged(inspection) { path -> encodeInspection(path, VARIABLE_RATE) }
        staged(directory.resolve(InspectionClips.LARGE)) { path ->
            encodeInspection(path, "$VARIABLE_RATE,$LARGE_SCALE")
        }
        staged(directory.resolve(InspectionClips.LONG_GROUPS)) { path ->
            tools.convert("-f", "lavfi", "-i", LONG_GROUPS_SOURCE, *longGroups, path.toString())
            val frames = tools.probe(path, ProbedFrames.serializer(), *videoFrames).frames
            check(frames.size == LONG_GROUPS_FRAMES) { "${frames.size} frames encoded" }
            check(frames.withIndex().filter { it.value.keyFrame }.map { it.index } == listOf(0, LONG_GROUP)) {
                "Key frames are not at 0 and $LONG_GROUP"
            }
        }
        staged(directory.resolve(InspectionClips.ROTATED)) { path ->
            tools.convert("-display_rotation:v:0", "90", "-i", inspection.toString(), "-c", "copy", path.toString())
            val stream = tools.probe(path, ProbedStreams.serializer(), *videoSideData).streams.single()
            check(stream.sideData.any { it.rotation == 90 }) { "$path carries no rotation of 90 degrees" }
        }
        staged(directory.resolve(InspectionClips.WITH_AUDIO)) { path ->
            tools.convert(
                "-i", inspection.toString(), "-f", "lavfi", "-i", TONE,
                "-c:v", "copy", "-c:a", AUDIO_CODEC, "-shortest", path.toString(),
            )
            val audio = tools.probe(path, ProbedStreams.serializer(), *audioStreams).streams.single()
            check(audio.codecName == AUDIO_CODEC && audio.sampleRate == "$TONE_SAMPLE_RATE") { "$path carries $audio" }
        }
        PlaybackClips.frameCounts.forEach { frames ->
            staged(directory.resolve(PlaybackClips.name(frames))) { path ->
                tools.convert("-f", "lavfi", "-i", PLAYBACK_SOURCE, "-frames:v", "$frames", *playback, path.toString())
                val encoded = tools.probe(path, ProbedFrames.serializer(), *videoFrames).frames
                check(encoded.size == frames) { "${encoded.size} of $frames playback frames encoded" }
            }
        }
    }

    private fun encodeInspection(path: Path, filters: String) {
        tools.encode(*rawFrames, "-i", "pipe:0", "-vf", filters, *timing, *keyframesWithBFrames, path.toString()) {
            repeat(InspectionFrames.COUNT) { index -> it.write(InspectionFrames.render(index)) }
        }
        checkInspection(tools.probe(path, ProbedFrames.serializer(), *videoFrames).frames)
    }

    private fun checkInspection(frames: List<ProbedFrame>) {
        check(frames.size == InspectionFrames.COUNT) { "${frames.size} frames encoded" }
        check(frames.any { it.pictureType == PictureType.BIDIRECTIONAL }) { "No B-frame encoded" }
        check(frames.withIndex().filter { it.value.keyFrame }.map { it.index } == listOf(0, SLOW_FROM)) {
            "Key frames are not at 0 and $SLOW_FROM"
        }
        val bothRates = (1.0 / FAST_RATE + 1.0 / SLOW_RATE) / 2
        check(frames[SLOW_FROM + 1].timeSeconds > SLOW_START_SECONDS + bothRates) {
            "Frames after $SLOW_FROM do not run at $SLOW_RATE fps"
        }
    }

    private fun staged(destination: Path, write: (Path) -> Unit) {
        val path = destination.resolveSibling("${destination.nameWithoutExtension}-staged.mp4")
        try {
            write(path)
            Files.move(path, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            path.deleteIfExists()
        }
    }

    private companion object {
        const val LARGE_SCALE = "scale=1920:1080:flags=neighbor"
        const val LONG_GROUP = 250
        const val LONG_GROUPS_FRAMES = 360
        const val LONG_GROUPS_SIZE = "${InspectionClips.LONG_GROUPS_WIDTH}x${InspectionClips.LONG_GROUPS_HEIGHT}"
        const val LONG_GROUPS_SOURCE = "testsrc2=size=$LONG_GROUPS_SIZE:rate=30,trim=end_frame=$LONG_GROUPS_FRAMES"
        const val PLAYBACK_SIZE = "${PlaybackClips.SIDE}x${PlaybackClips.SIDE}"
        const val PLAYBACK_SOURCE = "color=c=gray:size=$PLAYBACK_SIZE:rate=${PlaybackClips.FRAMES_PER_SECOND}"
        const val FAST_RATE = 30
        const val SLOW_RATE = 15
        const val SLOW_FROM = 60
        const val SLOW_START_SECONDS = SLOW_FROM.toDouble() / FAST_RATE
        const val CLIP_SECONDS = SLOW_START_SECONDS + (InspectionFrames.COUNT - SLOW_FROM).toDouble() / SLOW_RATE
        const val AUDIO_CODEC = "aac"
        const val TONE_FREQUENCY = 440
        const val TONE_SAMPLE_RATE = 48_000
        val TONE = "sine=frequency=$TONE_FREQUENCY:sample_rate=$TONE_SAMPLE_RATE:duration=$CLIP_SECONDS"

        val rawFrames = arrayOf(
            "-f", "rawvideo", "-pixel_format", "rgb24",
            "-video_size", "${InspectionFrames.WIDTH}x${InspectionFrames.HEIGHT}", "-framerate", "$FAST_RATE",
        )
        const val VARIABLE_RATE = "setpts=if(lt(N\\,$SLOW_FROM)\\,N/($FAST_RATE*TB)\\," +
            "$SLOW_FROM/($FAST_RATE*TB)+(N-$SLOW_FROM)/($SLOW_RATE*TB))"
        val timing = arrayOf("-fps_mode", "vfr")
        val keyframesWithBFrames = arrayOf(
            "-c:v", "libx264", "-preset", "medium", "-crf", "12", "-pix_fmt", "yuv420p",
            "-g", "$SLOW_FROM", "-keyint_min", "$SLOW_FROM", "-sc_threshold", "0",
            "-bf", "2", "-x264-params", "b-adapt=0", "-video_track_timescale", "90000",
        )
        val videoFrames = arrayOf(
            "-select_streams", "v:0", "-show_entries", "frame=key_frame,pict_type,best_effort_timestamp_time",
        )
        val videoSideData = arrayOf("-select_streams", "v:0", "-show_entries", "stream_side_data=rotation")
        val audioStreams = arrayOf("-select_streams", "a", "-show_entries", "stream=codec_name,sample_rate")
        val playback = arrayOf(
            "-c:v", "libx264", "-pix_fmt", "yuv420p", "-g", "${PlaybackClips.FRAMES_PER_SECOND}",
            "-sc_threshold", "0", "-bf", "0",
        )
        val longGroups = arrayOf(
            "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p",
            "-g", "$LONG_GROUP", "-keyint_min", "$LONG_GROUP", "-sc_threshold", "0", "-bf", "2",
        )
    }
}
