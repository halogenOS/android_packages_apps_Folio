// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.audio

import android.content.Context
import android.net.Uri
import java.nio.ByteBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.engine.source.readAddedAudioTrack
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.graph.AddedLanePcm
import org.halogenos.apps.folio.media.audio.graph.AudioGraph
import org.halogenos.apps.folio.media.audio.graph.CoordinatedAudioGraph
import org.halogenos.apps.folio.media.audio.graph.LaneFormats
import org.halogenos.apps.folio.media.audio.graph.OriginalLanePcm
import org.halogenos.apps.folio.media.audio.graph.TerminalSilence
import org.halogenos.apps.folio.media.audio.source.AudioDecodeOutcome
import org.halogenos.apps.folio.media.audio.source.AudioDecodeRange
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.audio.source.DecodedAudioOutput
import org.halogenos.apps.folio.media.audio.source.SourceAudioDecoder
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.store.library.toUri

class AudioDecoderRevoked :
    Exception("A decoder of the result audio was taken by work of higher priority"),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.INTERRUPTED
}

class AudioLaneSilent :
    Exception("An audio lane decoded no PCM"),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.UNSUPPORTED_CONTENT
}

class DecodedResultAudio(
    private val context: Context,
    private val source: Uri,
    private val original: SourceAudioTrack?,
    private val budget: CodecBudget,
    private val inputs: AudioInputReader,
    private val priority: CodecPriority,
    private val silence: TerminalSilence,
    private val decodedSource: StageProgress?,
) : ResultAudio, LiveResultAudio {
    private class AudioRequest(val timeline: ResultTimeline, val start: ResultTime)

    override suspend fun render(
        timeline: ResultTimeline,
        graph: AudioGraphSpec,
        start: ResultTime,
        output: ResultAudioOutput,
    ) = render(AudioRequest(timeline, start), graph, emptyFlow(), output)

    override suspend fun renderLive(
        timeline: ResultTimeline,
        graph: StateFlow<AudioGraphSpec>,
        start: ResultTime,
        output: ResultAudioOutput,
    ) = render(AudioRequest(timeline, start), graph.value, graph, output)

    private suspend fun render(
        request: AudioRequest,
        spec: AudioGraphSpec,
        updates: Flow<AudioGraphSpec>,
        output: ResultAudioOutput,
    ) = coroutineScope {
        val graph = CompletableDeferred<CoordinatedAudioGraph>()
        val originalLane = spec.original?.let {
            val track = checkNotNull(original) { "The plan mixes source audio that the source lacks" }
            OriginalDecoding(track, request, spec, graph)
        }
        val addedLane = spec.added?.let { AddedDecoding(it, request, graph) }
        val lanes = listOfNotNull(originalLane, addedLane).map { lane -> launch { lane.run() } }
        val formats = LaneFormats(originalLane?.format?.await()?.pcm, addedLane?.format?.await()?.pcm)
        val first = formats.output.frameNearest(request.start)
        CoordinatedAudioGraph(AudioGraph(spec, formats, first), output::write).use { built ->
            try {
                output.open(built.output)
                graph.complete(built)
                mix(built, updates, lanes)
            } finally {
                withContext(NonCancellable) { lanes.joinAll() }
            }
        }
    }

    private suspend fun mix(graph: CoordinatedAudioGraph, updates: Flow<AudioGraphSpec>, lanes: List<Job>) =
        coroutineScope {
            val updating = launch { updates.collect { graph.update(it) } }
            lanes.joinAll()
            graph.finish()
            updating.cancel()
        }

    private abstract class LaneDecoding : DecodedAudioOutput {
        val format = CompletableDeferred<DecodedPcmFormat>()
        protected var opened: DecodedPcmFormat? = null
            private set

        override fun open(format: DecodedPcmFormat) {
            val earlier = opened
            if (earlier != null) {
                check(earlier == format) { "The audio format changed between decodes of a lane" }
            } else {
                opened = format
                this.format.complete(format)
            }
        }

        protected fun requireOpened(): DecodedPcmFormat = opened ?: throw AudioLaneSilent()

        abstract suspend fun run()
    }

    private inner class OriginalDecoding(
        private val track: SourceAudioTrack,
        private val request: AudioRequest,
        private val spec: AudioGraphSpec,
        private val graph: Deferred<CoordinatedAudioGraph>,
    ) : LaneDecoding() {
        private var pcm: OriginalLanePcm? = null

        override suspend fun append(buffer: ByteBuffer, window: SourceWindow) = lane().append(buffer, window)

        override fun decodedThrough(timeUs: Long) {
            decodedSource?.reach(timeUs)
        }

        override suspend fun run() {
            try {
                val start = request.timeline.sourceAt(request.start).takeIf { it > SourceTime.START }
                decoder(source, track, AudioDecodeRange(start, end = null)).decode(this).requireDecoded()
                lane().finish()
            } finally {
                pcm?.close()
            }
        }

        private suspend fun lane(): OriginalLanePcm = pcm
            ?: OriginalLanePcm(request.timeline, requireOpened(), spec, graph.await(), silence).also { pcm = it }
    }

    private inner class AddedDecoding(
        private val lane: AddedLane,
        private val request: AudioRequest,
        private val graph: Deferred<CoordinatedAudioGraph>,
    ) : LaneDecoding() {
        private val loopLength = lane.trimEnd - lane.trimStart
        private val intoLane = if (request.start > lane.offset) request.start - lane.offset else MediaDuration.ZERO
        private val firstLoop = if (lane.loop) intoLane.floorDiv(loopLength) else 0L
        private var loopsBeforeOutput = 0L
        private var pcm: AddedLanePcm? = null

        override val finished: Boolean get() = pcm?.complete == true

        override suspend fun append(buffer: ByteBuffer, window: SourceWindow) = lane().append(buffer, window)

        override suspend fun run() {
            val uri = lane.input.uri.toUri()
            val track = readAddedAudioTrack(context, inputs.read(uri, expected = lane.input))
            val within = minOf(intoLane - loopLength * firstLoop, loopLength)
            for (loop in firstLoop until maxOf(neededLoops(), firstLoop + 1)) {
                if (loop > firstLoop) nextLoop()
                val start = lane.trimStart + if (loop == firstLoop) within else MediaDuration.ZERO
                val range = AudioDecodeRange(SourceTime.START + start, SourceTime.START + lane.trimEnd)
                decoder(uri, track, range).decode(this).requireDecoded()
                if (finished) break
            }
            lane().finish()
        }

        private fun neededLoops(): Long {
            val end = request.timeline.end
            if (!lane.loop || end <= lane.offset) return 1
            val heard = (end - lane.offset).us
            return heard / loopLength.us + if (heard % loopLength.us == 0L) 0 else 1
        }

        private fun nextLoop() {
            val current = pcm
            if (current == null) loopsBeforeOutput++ else current.nextLoop()
        }

        private suspend fun lane(): AddedLanePcm = pcm ?: AddedLanePcm(
            lane,
            requireOpened(),
            request.timeline.duration,
            graph.await(),
            firstLoop = firstLoop + loopsBeforeOutput,
        ).also { pcm = it }
    }

    private fun decoder(uri: Uri, track: SourceAudioTrack, range: AudioDecodeRange) =
        SourceAudioDecoder(context, uri, track, budget, priority, range)
}

internal fun AudioDecodeOutcome.requireDecoded() {
    when (this) {
        is AudioDecodeOutcome.Decoded -> Unit
        AudioDecodeOutcome.LeaseRevoked -> throw AudioDecoderRevoked()
    }
}
