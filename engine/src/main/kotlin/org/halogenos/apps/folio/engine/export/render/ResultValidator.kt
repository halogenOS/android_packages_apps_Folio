// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.ExpectedOutput
import org.halogenos.apps.folio.engine.export.plan.ExpectedTrack
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.media.audio.encoderDelayFrames
import org.halogenos.apps.folio.media.container.mp4.MuxerClock
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.Hdr10PlusCheck
import org.halogenos.apps.folio.media.decode.TrackKind
import org.halogenos.apps.folio.media.decode.checkDecodedResult
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.trackFormat
import org.halogenos.apps.folio.media.remux.RemuxValidation
import org.halogenos.apps.folio.media.remux.timing.RemuxProofPlan

enum class ResultDeviation(val message: String) {
    COPY_CHANGED("The copied result differs from its source"),
    TRACK_COUNT("The result holds another count of tracks than planned"),
    TRACK_KIND("A result track holds another kind of media than planned"),
    ROTATION("The result declares another rotation than planned"),
    FRAME_COUNT("The result holds another count of video frames than planned"),
    FRAME_TIMES("The result moved video frames from their planned times"),
    DURATION("The result declares another track duration than planned"),
    AUDIO_FORMAT("The result holds audio of another rate or channel count than encoded"),
    AUDIO_PRIMING("The result skips another count of leading audio samples than the encoder primed"),
}

class ResultMismatch(val deviation: ResultDeviation) : IllegalStateException(deviation.message)

internal class ResultValidator(
    private val context: Context,
    private val budget: CodecBudget,
    private val meter: ExportMeter,
    private val expected: ExpectedOutput,
) {
    private val duration = expected.duration

    suspend fun checkCopy(result: File, facts: SourceFacts) {
        val tracks = readResult(result)
        val length = withContext(Dispatchers.IO) { result.length() }
        val unchanged = facts.matches(length, tracks.map { it.format.trackFormat() }) &&
            tracks.map { it.samples.times to it.samples.syncTimes } ==
            facts.tracks.map { it.samples.times to it.samples.syncTimes }
        if (!unchanged) throw ResultMismatch(ResultDeviation.COPY_CHANGED)
    }

    fun stagedUnits(staged: List<StagedTrack>): Long =
        staged.sumOf { track ->
            duration.us + when (track) {
                is StagedTrack.Encoded -> if (track.run.hdr10Plus.isEmpty()) 0L else duration.us
                is StagedTrack.Remuxed -> track.check.units
                is StagedTrack.Audio -> 0L
            }
        }

    suspend fun checkStaged(result: File, staged: List<StagedTrack>) {
        require(staged.size == expected.tracks.size) { "Every planned track was staged" }
        val tracks = readResult(result)
        if (tracks.size != expected.tracks.size) throw ResultMismatch(ResultDeviation.TRACK_COUNT)
        for ((index, track) in tracks.withIndex()) {
            when (val stage = staged[index]) {
                is StagedTrack.Audio -> checkAudio(track, stage)
                is StagedTrack.Encoded -> {
                    checkVideo(track, expected.tracks[index])
                    val run = stage.run
                    val hdr10Plus = run.hdr10Plus.takeIf { it.isNotEmpty() }?.let { forwarded ->
                        Hdr10PlusCheck(forwarded.entries.associate { it.key.us to it.value.toByteArray() }, checked())
                    }
                    budget.checkDecodedResult(
                        context,
                        Uri.fromFile(result),
                        track,
                        expected = run.encoded.format,
                        encodedFrom = run.input,
                        hdr10Plus,
                    )
                }
                is StagedTrack.Remuxed -> {
                    checkVideo(track, expected.tracks[index])
                    stage.check.check(Uri.fromFile(result), track)
                }
            }
        }
    }

    private fun checkVideo(track: FileTrack, planned: ExpectedTrack) {
        if (track.kind != TrackKind.VIDEO || planned !is ExpectedTrack.Video) {
            throw ResultMismatch(ResultDeviation.TRACK_KIND)
        }
        if (track.format.getInteger(MediaFormat.KEY_ROTATION, 0) != planned.geometry.rotationHint.degrees) {
            throw ResultMismatch(ResultDeviation.ROTATION)
        }
        checkDuration(track.format, duration)
        val declared = track.format.getLong(MediaFormat.KEY_DURATION)
        val stored = track.samples.times.filter { it in 0 until declared }.sorted()
        val nominal = planned.frames.map { it.us }
        if (stored.size != nominal.size) throw ResultMismatch(ResultDeviation.FRAME_COUNT)
        val modelled = MuxerClock.sampleTimes(nominal)
        if (stored.indices.any { !MuxerClock.stores(stored[it], nominal[it], modelled[it]) }) {
            throw ResultMismatch(ResultDeviation.FRAME_TIMES)
        }
    }

    private fun checkAudio(track: FileTrack, staged: StagedTrack.Audio) {
        if (track.kind != TrackKind.AUDIO) throw ResultMismatch(ResultDeviation.TRACK_KIND)
        val encoded = staged.muxed.format
        val sameFormat = listOf(MediaFormat.KEY_SAMPLE_RATE, MediaFormat.KEY_CHANNEL_COUNT)
            .all { track.format.getInteger(it) == encoded.getInteger(it) }
        if (!sameFormat) throw ResultMismatch(ResultDeviation.AUDIO_FORMAT)
        if (track.format.encoderDelayFrames != staged.muxed.clock.primingSamples) {
            throw ResultMismatch(ResultDeviation.AUDIO_PRIMING)
        }
        checkDuration(track.format, staged.muxed.end)
    }

    private fun checkDuration(format: MediaFormat, planned: MediaDuration) {
        val declared = format.getLong(MediaFormat.KEY_DURATION)
        if (abs(declared - planned.us) > MuxerClock.MOVIE_TICK_US) throw ResultMismatch(ResultDeviation.DURATION)
    }

    private suspend fun readResult(result: File): List<FileTrack> {
        val uri = Uri.fromFile(result)
        val formats = readTrackFormats(context, uri)
        val read = formats.indices.map { checked() }
        return readFileTracks(context, uri, formats.indices.toList()) { track, timeUs -> read[track].reach(timeUs) }
            .also { read.forEach(ExportStageSpan::finish) }
    }

    private fun checked() = ExportStageSpan(meter, ExportStage.CHECKING, duration.us)
}

internal class RemuxCheck(
    private val export: ExportTrackContext,
    private val sourceVideo: FileTrack,
    private val timeline: ResultTimeline,
) {
    val units: Long get() = RemuxProofPlan.validationUnits(timeline, sourceVideo.samples)

    suspend fun check(result: Uri, resultVideo: FileTrack) {
        val validation = with(export) {
            RemuxValidation(context, source, sourceVideo, result, resultVideo, timeline, codecs.budget)
        }
        validation.validate(
            hashes = ExportStageSpan(export.meter, ExportStage.CHECKING, validation.hashUnits),
            proof = ExportStageSpan(export.meter, ExportStage.CHECKING, validation.proofUnits),
        )
    }
}
