// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.logging.warn

suspend fun ExportRegistry.logDefects() = finished.collect { export ->
    val failed = export.outcome as? ExportOutcome.Failed
    if (failed?.failure == ExportFailureReason.Defect) {
        warn("An export of ${export.identity.kind} failed", failed.cause)
    }
}
