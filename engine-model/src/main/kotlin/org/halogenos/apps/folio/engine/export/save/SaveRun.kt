// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.save

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportAggregator
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.exportMeter
import org.halogenos.apps.folio.engine.export.progress.publicationMeter
import org.halogenos.apps.folio.engine.export.registry.exportSource
import org.halogenos.apps.folio.engine.export.registry.ExportSpec
import org.halogenos.apps.folio.engine.export.run.ExportResult
import org.halogenos.apps.folio.engine.export.run.ExportRun
import org.halogenos.apps.folio.engine.export.run.MeasuredExport
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.engine.export.staged.ExportInput
import org.halogenos.apps.folio.engine.export.staged.StagedRender

class SaveRun(
    private val input: ExportInput,
    private val original: MediaFile,
    private val request: RenderRequest,
    private val services: SaveServices,
) : ExportRun {
    fun toSpec() = ExportSpec(input.uri.exportSource, SaveKind.Rendered(request.kind), this)

    override suspend fun run(report: (ExportProgress) -> Unit): ExportResult = coroutineScope {
        val clock = services.clock
        val started = clock.now()
        val costs = services.costs.restore()
        val claimed = services.retained.claim(request)
        val meter = claimed?.let { publicationMeter(ByteSize(it.file.length()), it.workload, clock) }
            ?: exportMeter(request.plan, publishes = true, clock)
        val firstStage = if (claimed == null) ExportStage.PREPARING else ExportStage.SAVING
        val reporting = reportProgress(meter, ExportAggregator(meter, firstStage, clock, costs::costs), report)
        try {
            val staged = claimed ?: render(meter)
            services.retained.keep(request, staged)
            val media = publish(staged, meter)
            meter.finish()
            services.retained.clear()
            ExportResult(media, MeasuredExport(staged.workload, meter.snapshot(), staged.codecs, clock.now() - started))
        } finally {
            reporting.cancel()
        }
    }

    override suspend fun discardResult() = services.retained.clearAndJoin()

    private suspend fun render(meter: ExportMeter): StagedRender =
        services.renderer.render(input, request, meter).also { meter.retotal(ExportStage.SAVING, it.file.length()) }

    private suspend fun publish(video: StagedRender, meter: ExportMeter): SavedMedia =
        meter.measure(ExportStage.SAVING) {
            val copied = { bytes: Long -> meter.advance(ExportStage.SAVING, bytes) }
            services.publisher.publish(original, video, copied)
        }

    private fun CoroutineScope.reportProgress(
        meter: ExportMeter,
        aggregator: ExportAggregator,
        report: (ExportProgress) -> Unit,
    ): Job = launch {
        val hot = services.thermal.hot().stateIn(this, SharingStarted.Eagerly, initialValue = false)
        merge(meter.changes.map { null }, hot.map { null }, meter.stageStarts.receiveAsFlow()).collectLatest { start ->
            report(aggregator.sample(hot.value, start))
            delay(ExportAggregator.SLOW_AFTER)
            report(aggregator.sample(hot.value))
        }
    }
}
