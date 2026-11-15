// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.content.Context
import android.media.MediaFormat
import android.os.storage.StorageManager
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.engine.export.plan.ExpectedOutput
import org.halogenos.apps.folio.engine.export.plan.ExportEstimate
import org.halogenos.apps.folio.engine.export.plan.ExportFailure
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.ExportPlanner
import org.halogenos.apps.folio.engine.export.plan.ExportRefusal
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.engine.export.plan.StoragePreflight
import org.halogenos.apps.folio.engine.export.plan.failure
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportRestartReason
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.engine.export.progress.ExportStageTotals
import org.halogenos.apps.folio.engine.export.staged.ExportInput
import org.halogenos.apps.folio.engine.source.readAssetLength
import org.halogenos.apps.folio.engine.source.readSourceContainer
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.trackFormat
import org.halogenos.apps.folio.media.remux.RemuxFailure
import org.halogenos.apps.folio.media.remux.RemuxSpanProof
import org.halogenos.apps.folio.media.remux.timing.RemuxProofPlan
import org.halogenos.apps.folio.media.remux.timing.decodedFrames
import org.halogenos.apps.folio.store.library.toUri

private val REROUTED_STAGES = setOf(ExportStage.FINISHING, ExportStage.CHECKING, ExportStage.SAVING)

internal data class PreparedExport(
    val source: ExportInput,
    val request: RenderRequest,
    val container: SourceContainer,
    val formats: List<MediaFormat>,
    val estimate: ExportEstimate,
) {
    val route: ExportRoute get() = estimate.route

    val expected: ExpectedOutput get() = estimate.expected

    val totals: ExportStageTotals get() = ExportStageTotals.of(request.plan, source.facts, estimate)

    fun fileTrack(index: Int): FileTrack = FileTrack(index, formats[index], source.facts.tracks[index].samples)

    fun rendering(request: RenderRequest): PreparedExport = copy(request = request)

    fun encoding(): PreparedExport =
        copy(estimate = ExportEstimate.of(request, source.facts, container, ExportRoute.ENCODE))
}

internal fun ExportMeter.switchToEncoding(encoding: PreparedExport) {
    val units = encoding.totals.units
    restart(ExportStage.VIDEO, ExportRestartReason.REMUX_PROOF, units.getValue(ExportStage.VIDEO))
    retotal(ExportStageTotals(units.filterKeys { it in REROUTED_STAGES }))
}

private fun Context.allocateCacheSpace(estimatedResult: ByteSize) {
    val storage = checkNotNull(getSystemService(StorageManager::class.java))
    val volume = storage.getUuidForPath(cacheDir)
    val preflight = StoragePreflight.check(ByteSize(storage.getAllocatableBytes(volume)), estimatedResult)
    if (!preflight.allowed) throw ExportFailure(ExportFailureReason.StorageShortage(preflight.required))
    storage.allocateBytes(volume, preflight.required.bytes)
}

internal class ExportPreparation(private val context: Context, private val budget: CodecBudget) {
    suspend fun prepare(source: ExportInput, request: RenderRequest, meter: ExportMeter): PreparedExport {
        val facts = source.facts
        require(request.source == facts.identity) { "The request renders the source it was planned for" }
        facts.saveBlocker?.let { throw ExportRefusal.Content(it).failure() }
        val container = readSourceContainer(context, source.uri.toUri())
        val formats = readTrackFormats(context, source.uri.toUri())
        val assetLength = readAssetLength(context, source.uri.toUri())
        val unchanged = facts.matches(assetLength, formats.map { it.trackFormat() })
        if (!unchanged) throw ExportFailure(FailureClass.SOURCE_CHANGED)
        val prepared = PreparedExport(source, request, container, formats, ExportEstimate.of(request, facts, container))
        val refusal = ExportPlanner.renderingRefusal(request.plan, facts.video)
        if (prepared.route == ExportRoute.ENCODE && request.container.keepsVideo && refusal != null) {
            throw ExportRefusal.Rendering(refusal).failure()
        }
        meter.retotal(prepared.totals)
        context.allocateCacheSpace(prepared.estimate.size)
        val proved = if (prepared.route == ExportRoute.REMUX) proveRemux(prepared, meter) else prepared
        meter.advance(ExportStage.PREPARING)
        return proved
    }

    private suspend fun proveRemux(prepared: PreparedExport, meter: ExportMeter): PreparedExport {
        val track = prepared.fileTrack(prepared.source.facts.videoIndex)
        val spans = RemuxProofPlan.source(prepared.request.plan.timeline, track.samples)
        val proved = ExportStageSpan(meter, ExportStage.PREPARING, spans.decodedFrames)
        return try {
            RemuxSpanProof(context, prepared.source.uri.toUri(), track, budget).prove(spans, proved)
            prepared
        } catch (_: RemuxFailure) {
            proved.skipRemaining()
            prepared.encoding().also(meter::switchToEncoding)
        }
    }
}
