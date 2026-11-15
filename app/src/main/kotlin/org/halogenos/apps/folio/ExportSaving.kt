// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import java.io.File
import org.halogenos.apps.folio.engine.export.measured.MeasuredCostRecorder
import org.halogenos.apps.folio.engine.export.progress.ExportCostRepository
import org.halogenos.apps.folio.engine.export.receipts.TimingReceipts
import org.halogenos.apps.folio.store.documents.PreferencesBuildDocuments

private const val BUILD_DOCUMENTS = "build-documents"
private const val TIMING_RECEIPTS = "export-receipts"

internal class ExportSaving(application: Application) {
    val documents = PreferencesBuildDocuments(
        application.getSharedPreferences(BUILD_DOCUMENTS, Context.MODE_PRIVATE),
        Build.FINGERPRINT,
    )
    val costs = ExportCostRepository(documents)
    private val debuggable = application.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val receipts = TimingReceipts(File(application.filesDir, TIMING_RECEIPTS)).takeIf { debuggable }

    val costRecorder = MeasuredCostRecorder(costs, receipts)
}
