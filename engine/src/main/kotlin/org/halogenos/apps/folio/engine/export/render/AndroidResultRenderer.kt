// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.engine.audio.DecodedResultAudio
import org.halogenos.apps.folio.engine.export.plan.ExpectedTrack
import org.halogenos.apps.folio.engine.export.plan.ExportFailure
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.TrackOrigin
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.engine.export.progress.ExportStageTotals
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.engine.export.staged.ExportInput
import org.halogenos.apps.folio.engine.export.staged.StagedRender
import org.halogenos.apps.folio.engine.export.staged.TrackCodecs
import org.halogenos.apps.folio.engine.export.staged.ResultRenderer
import org.halogenos.apps.folio.engine.export.staged.exportResultsDirectory
import org.halogenos.apps.folio.engine.source.sourceAudioTrack
import org.halogenos.apps.folio.media.audio.analysis.LoudnessAnalysis
import org.halogenos.apps.folio.media.audio.graph.TerminalSilence
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.container.TrackMuxer
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.encode.DeviceEncoders
import org.halogenos.apps.folio.media.transport.GlExport
import org.halogenos.apps.folio.store.library.toUri

private const val RESULT_STEM = "result"

class ResultNotRemoved(directory: File) : IllegalStateException("The incomplete result in $directory stayed")

class AndroidResultRenderer(
    context: Context,
    budget: CodecBudget,
    encoders: DeviceEncoders,
    gl: GlExport,
    private val inputs: AudioInputReader,
    private val loudness: LoudnessAnalysis,
) : ResultRenderer {
    private val context = context.applicationContext
    private val codecs = ExportCodecServices(budget, encoders, gl)
    private val preparation = ExportPreparation(this.context, codecs.budget)

    override suspend fun render(input: ExportInput, request: RenderRequest, meter: ExportMeter): StagedRender {
        val directory = File(context.exportResultsDirectory, UUID.randomUUID().toString())
        try {
            return withContext(Dispatchers.IO) {
                val prepared = meter.measure(ExportStage.PREPARING) { preparation.prepare(input, request, meter) }
                val measured = prepared.rendering(
                    measuredRequest(loudness, prepared.request, meter) { analyzedAudio(prepared) },
                )
                if (!directory.mkdirs()) throw ExportFailure(FailureClass.STORAGE)
                Staging(measured, meter, directory).stage()
            }
        } catch (failure: Throwable) {
            withContext(NonCancellable + Dispatchers.IO) {
                if (directory.exists() && !directory.deleteRecursively()) {
                    failure.addSuppressed(ResultNotRemoved(directory))
                }
            }
            throw failure.withStorageFull()
        }
    }

    private inner class Staging(
        private val prepared: PreparedExport,
        private val meter: ExportMeter,
        private val directory: File,
    ) {
        private val request = prepared.request
        private val plan = request.plan
        private val facts = prepared.source.facts
        private val source = prepared.source.uri.toUri()
        private val side = ShortSide.of(plan.video.geometry.frame)
        private val result = File(directory, "$RESULT_STEM.${request.container.extension}")
        private val validator = ResultValidator(context, codecs.budget, meter, prepared.expected)
        private val trackContext = ExportTrackContext(context, source, codecs, meter)

        suspend fun stage(): StagedRender {
            val trackCodecs = when (prepared.route) {
                ExportRoute.COPY -> copy()
                ExportRoute.REMUX, ExportRoute.ENCODE -> encode()
            }
            meter.addBytes(ExportStage.CHECKING, ByteSize(result.length()))
            return StagedRender(
                result,
                request.container,
                plan.timeline.duration,
                plan.video.geometry,
                checkNotNull(meter.snapshot().workload),
                trackCodecs,
            )
        }

        private suspend fun copy(): List<TrackCodecs> {
            meter.identify(ExportWorkload.Copied(side))
            val total = meter.snapshot().units(ExportStage.FINISHING).total
            meter.measure(ExportStage.FINISHING) {
                copySource(context, source, result, ExportStageSpan(meter, ExportStage.FINISHING, total))
            }
            meter.addBytes(ExportStage.FINISHING, ByteSize(result.length()))
            meter.measure(ExportStage.CHECKING) { validator.checkCopy(result, facts) }
            return emptyList()
        }

        private suspend fun encode(): List<TrackCodecs> {
            val tracks = prepared.expected.tracks
            val spools = tracks.indices.map { PacketSpool(File(directory, "track-$it.samples")) }
            val staged = try {
                val kinds = tracks.map { it.kind }
                runTrackJobs(kinds) { index, kind ->
                    meter.measure(kind.stage) { stageTrack(tracks[index], spools[index]) }
                        .also { meter.addBytes(kind.stage, ByteSize(spools[index].payloadBytes)) }
                }.also { assemble(it) }
            } finally {
                spools.forEach(PacketSpool::close)
            }
            spools.forEach { Files.delete(it.file.toPath()) }
            meter.retotal(ExportStage.CHECKING, validator.stagedUnits(staged))
            meter.measure(ExportStage.CHECKING) { validator.checkStaged(result, staged) }
            return staged.mapIndexedNotNull { index, track -> track.codecs(index) }
        }

        private suspend fun assemble(staged: List<StagedTrack>) {
            val payload = staged.sumOf { it.muxed.spool.payloadBytes }
            meter.retotal(ExportStage.FINISHING, payload)
            meter.measure(ExportStage.FINISHING) {
                val written = ExportStageSpan(meter, ExportStage.FINISHING, payload)
                TrackMuxer.assemble(staged.map { it.muxed }, result, plan.video.geometry.rotationHint, written)
            }
            meter.addBytes(ExportStage.FINISHING, ByteSize(result.length()))
        }

        private suspend fun stageTrack(track: ExpectedTrack, spool: PacketSpool): StagedTrack = when (track) {
            is ExpectedTrack.Video -> {
                val file = prepared.fileTrack(track.origin.index)
                val video = VideoTrackStaging(trackContext, file, facts.video, request, track, spool)
                if (prepared.route == ExportRoute.REMUX) video.remuxOrEncode(::switchToEncoding) else video.encode()
            }
            is ExpectedTrack.Audio -> stageAudio(track, spool)
        }

        private fun switchToEncoding() = meter.switchToEncoding(prepared.encoding())

        private suspend fun stageAudio(track: ExpectedTrack.Audio, spool: PacketSpool): StagedTrack.Audio {
            val origin = track.origin
            val index = (origin as? TrackOrigin.Source)?.index
            val decoded = ExportStageSpan(
                meter,
                ExportStage.AUDIO,
                ExportStageTotals.decodedAudioUnits(facts, origin),
            )
            val written = ExportStageSpan(meter, ExportStage.AUDIO, plan.timeline.duration.us)
            val rates = AacRates(
                source = index?.let { facts.tracks[it].format.bitRate },
                requested = request.output.settings.audioBitrate,
            )
            val staged = AudioTrackStaging(
                resultAudio(prepared, index?.let { audioTrack(prepared, it) }, decoded),
                plan.timeline,
                checkNotNull(plan.audio) { "A result audio track renders the audio of the plan" },
                rates,
                codecs.budget,
                metadata = index?.let(prepared.formats::get),
                spool,
                written,
            ).stage()
            decoded.finish()
            if (!request.container.keepsVideo) {
                meter.identify(ExportWorkload.AudioEncoded(staged.encoder, side))
            }
            return staged
        }
    }

    private suspend fun analyzedAudio(prepared: PreparedExport): DecodedResultAudio {
        val main = prepared.source.facts.tracks.indexOfFirst { it.format is TrackFormat.Audio }.takeIf { it >= 0 }
        return resultAudio(prepared, main?.let { audioTrack(prepared, it) }, decodedSource = null)
    }

    private suspend fun audioTrack(prepared: PreparedExport, index: Int): SourceAudioTrack = sourceAudioTrack(
        context,
        prepared.source.uri.toUri(),
        index,
        prepared.formats[index],
        prepared.source.facts.tracks[index].samples,
        prepared.container,
    )

    private fun resultAudio(prepared: PreparedExport, original: SourceAudioTrack?, decodedSource: ExportStageSpan?) =
        DecodedResultAudio(
            context,
            prepared.source.uri.toUri(),
            original,
            codecs.budget,
            inputs,
            CodecPriority.EXPORT,
            TerminalSilence.THROUGH_RESULT,
            decodedSource,
        )

    private val ExpectedTrack.kind: ExportTrackKind
        get() = when (this) {
            is ExpectedTrack.Video -> ExportTrackKind.VIDEO
            is ExpectedTrack.Audio -> ExportTrackKind.AUDIO
        }
}
