// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.run

import org.halogenos.apps.folio.engine.export.progress.ExportProgress

interface ExportRun {
    suspend fun run(report: (ExportProgress) -> Unit): ExportResult

    suspend fun discardResult()
}
