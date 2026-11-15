// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.save

import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.engine.export.power.ThermalStatus
import org.halogenos.apps.folio.engine.export.progress.ExportCostRepository
import org.halogenos.apps.folio.engine.export.publish.StagedRenderPublisher
import org.halogenos.apps.folio.engine.export.staged.ResultRenderer
import org.halogenos.apps.folio.engine.export.staged.RetainedRender

class SaveServices(
    val renderer: ResultRenderer,
    val publisher: StagedRenderPublisher,
    val retained: RetainedRender,
    val costs: ExportCostRepository,
    val thermal: ThermalStatus,
    val clock: MonotonicClock,
)
