// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.registry.ExportSpec
import org.halogenos.apps.folio.engine.export.registry.ExportStart
import org.halogenos.apps.folio.engine.export.registry.ExportStatus
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.ExportResult
import org.halogenos.apps.folio.engine.export.run.ExportRun
import org.halogenos.apps.folio.engine.export.run.ExportStop
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportServiceTest {
    private val services = application.services

    private class EndlessRun : ExportRun {
        val discarded = CompletableDeferred<Unit>()

        override suspend fun run(report: (ExportProgress) -> Unit): ExportResult = awaitCancellation()

        override suspend fun discardResult() {
            discarded.complete(Unit)
        }
    }

    @Test
    fun aStopFromTheNotificationStopsTheExportAndDiscardsItsResult() = runBlocking {
        val run = EndlessRun()
        val source = ExportSource("content://media/external/video/media/1")
        val spec = ExportSpec(source, SaveKind.Rendered(RenderedKind.VIDEO), run)
        val handle = (services.exports.start(spec) as ExportStart.Started).handle

        ActivityScenario.launch<MainActivity>(launchIntent(Intent.ACTION_MAIN)).use { scenario ->
            scenario.onActivity { activity ->
                ExportService.watch(activity, handle.identity)
                activity.startService(ExportService.stopIntent(activity, handle.identity))
            }

            val finished = handle.status.filterIsInstance<ExportStatus.Finished>().first()
            assertEquals(ExportOutcome.Stopped(ExportStop.DISCARDED), finished.outcome)
            run.discarded.await()
        }
    }
}
