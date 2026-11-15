// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.export.plan.measuresLoudness

fun exportMeter(plan: RenderPlan<*>, publishes: Boolean, clock: MonotonicClock = SystemMonotonicClock): ExportMeter {
    val stages = ExportStage.entries.filter { stage ->
        when (stage) {
            ExportStage.ANALYSIS -> plan.measuresLoudness
            ExportStage.SAVING -> publishes
            ExportStage.PREPARING, ExportStage.VIDEO, ExportStage.AUDIO, ExportStage.FINISHING, ExportStage.CHECKING ->
                true
        }
    }
    return ExportMeter(stages.associateWith { 0L }, clock)
}

fun publicationMeter(
    result: ByteSize,
    workload: ExportWorkload,
    clock: MonotonicClock = SystemMonotonicClock,
): ExportMeter = ExportMeter(mapOf(ExportStage.SAVING to result.bytes), clock).apply { identify(workload) }
