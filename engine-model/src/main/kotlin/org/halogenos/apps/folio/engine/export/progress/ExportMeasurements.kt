// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

val ExportMeterSnapshot.measurements: List<ExportStageMeasurement>
    get() = work.mapNotNull { (stage, work) ->
        if (work.processedUnits > 0 && work.wallShare.isPositive()) {
            ExportStageMeasurement(stage, work.processedUnits, work.elapsed, work.wallShare, work.bytes)
        } else {
            null
        }
    }
