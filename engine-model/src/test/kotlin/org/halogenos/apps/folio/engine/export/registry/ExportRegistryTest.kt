// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportSizeBucket
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.ExportResult
import org.halogenos.apps.folio.engine.export.run.ExportRun
import org.halogenos.apps.folio.engine.export.run.ExportStop
import org.halogenos.apps.folio.engine.export.run.MeasuredExport
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportRegistryTest {
    private val markers = MemoryMarkers()
    private val registry = ExportRegistry(
        markers,
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        Clock.fixed(Instant.ofEpochMilli(10), ZoneOffset.UTC),
    )
    private val source = ExportSource("content://media/external/video/media/1")
    private val staged = ExportResult(
        SavedMedia("content://media/external/video/media/3", MimeType("video/mp4")),
        MeasuredExport(
            ExportWorkload.Copied(ExportSizeBucket.UP_TO_1080),
            ExportMeter(mapOf(ExportStage.SAVING to 0L)).snapshot(),
            codecs = emptyList(),
            elapsed = Duration.ZERO,
        ),
    )

    @Test
    fun `a second export waits for the first and the same source attaches to its progress`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val first = started(
            exportRun { report ->
                report(ExportProgress.STARTING.copy(stage = ExportStage.VIDEO, shown = 0.4f))
                release.await()
                staged
            },
        )

        assertSame(first, registry.attach(source))
        assertNull(registry.attach(ExportSource("content://media/external/video/media/2")))
        assertEquals(40, (first.status.value as ExportStatus.Running).progress.percent)
        assertSame(first, (registry.start(spec(exportRun { staged })) as ExportStart.Busy).running)
        assertEquals(1, markers.stored.size)

        release.complete(Unit)
        assertEquals(ExportOutcome.Completed(staged), first.outcome())
        assertTrue(markers.stored.isEmpty())
        assertNull(registry.attach(source))

        val second = started(exportRun { staged })
        assertEquals(ExportOutcome.Completed(staged), second.outcome())
        assertSame(second, registry.latest.value)
    }

    @Test
    fun `a requested stop ends the export as stopped, keeps the result and clears its marker`() = runBlocking {
        val run = exportRun { awaitCancellation() }
        val export = started(run)

        export.stop(ExportStop.REQUESTED)

        assertEquals(ExportOutcome.Stopped(ExportStop.REQUESTED), export.outcome())
        assertEquals(0, run.discarded)
        assertTrue(markers.stored.isEmpty())
        assertTrue(registry.start(spec(exportRun { staged })) is ExportStart.Started)
    }

    @Test
    fun `a discarding stop discards the result of the run`() = runBlocking {
        val run = exportRun { awaitCancellation() }
        val export = started(run)

        export.stop(ExportStop.DISCARDED)

        assertEquals(ExportOutcome.Stopped(ExportStop.DISCARDED), export.outcome())
        assertEquals(1, run.discarded)
    }

    @Test
    fun `a detach without an attach fails`() = runBlocking<Unit> {
        val release = CompletableDeferred<Unit>()
        val export = started(
            exportRun {
                release.await()
                staged
            },
        )
        export.detach()

        assertThrows(IllegalStateException::class.java) { export.detach() }
        release.complete(Unit)
    }

    @Test
    fun `cancelling the starting scope leaves the export running`() = runBlocking {
        val caller = CoroutineScope(Dispatchers.Unconfined + Job())
        val release = CompletableDeferred<Unit>()
        val export = withContext(caller.coroutineContext) {
            started(
                exportRun {
                    release.await()
                    staged
                },
            )
        }

        caller.cancel()
        release.complete(Unit)

        assertEquals(ExportOutcome.Completed(staged), export.outcome())
    }

    @Test
    fun `a time limit fails the export with its failure class`() = runBlocking {
        val export = started(exportRun { awaitCancellation() })

        export.stop(ExportStop.TIME_LIMIT)

        val outcome = export.outcome() as ExportOutcome.Failed
        assertEquals(ExportFailureReason.Classified(FailureClass.TIME_LIMIT), outcome.failure)
        assertTrue(markers.stored.isEmpty())
    }

    @Test
    fun `a time limit decides the outcome when the run fails while it stops`() = runBlocking {
        val export = started(
            exportRun {
                try {
                    awaitCancellation()
                } catch (stopped: CancellationException) {
                    throw IOException("The write was interrupted", stopped)
                }
            },
        )
        export.stop(ExportStop.TIME_LIMIT)

        assertEquals(
            ExportFailureReason.Classified(FailureClass.TIME_LIMIT),
            (export.outcome() as ExportOutcome.Failed).failure,
        )
    }

    @Test
    fun `a failure of an unclassified type is a defect`() = runBlocking {
        val failure = IOException("encoder")
        val export = started(exportRun { throw failure })

        assertEquals(ExportOutcome.Failed(ExportFailureReason.Defect, failure), export.outcome())
    }

    @Test
    fun `a failure keeps the class its type states`() = runBlocking {
        val failure = ClassifiedIOException(FailureClass.SOURCE_CHANGED)
        val export = started(exportRun { throw failure })

        val outcome = export.outcome() as ExportOutcome.Failed
        assertEquals(ExportFailureReason.Classified(FailureClass.SOURCE_CHANGED), outcome.failure)
    }

    @Test
    fun `a failure nobody watched attaches once after reopening`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val export = started(
            exportRun {
                release.await()
                throw IOException("encoder")
            },
        )
        export.detach()
        release.complete(Unit)
        export.outcome()

        assertSame(export, registry.attach(source))
        assertNull(registry.attach(source))
    }

    @Test
    fun `a failure the starter watched does not attach again`() = runBlocking {
        val export = started(exportRun { throw IOException("encoder") })
        export.outcome()

        assertNull(registry.attach(source))
    }

    @Test
    fun `an interrupted export is taken once and never while its source exports`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val export = started(
            exportRun {
                release.await()
                staged
            },
        )
        assertNull(registry.interrupted(source))
        release.complete(Unit)
        export.outcome()
        markers.write(ActiveExport(source, Instant.ofEpochMilli(5), SaveKind.Rendered(RenderedKind.AUDIO)))

        assertEquals(SaveKind.Rendered(RenderedKind.AUDIO), registry.interrupted(source)?.kind)
        assertNull(registry.interrupted(source))
    }

    private suspend fun started(run: ExportRun, kind: SaveKind = SaveKind.Rendered(RenderedKind.VIDEO)): ExportHandle =
        (registry.start(spec(run, kind)) as ExportStart.Started).handle

    private fun spec(run: ExportRun, kind: SaveKind = SaveKind.Rendered(RenderedKind.VIDEO)) =
        ExportSpec(source, kind, run)

    private class RecordedRun(private val body: suspend ((ExportProgress) -> Unit) -> ExportResult) : ExportRun {
        var discarded = 0

        override suspend fun run(report: (ExportProgress) -> Unit) = body(report)

        override suspend fun discardResult() {
            discarded++
        }
    }

    private fun exportRun(body: suspend ((ExportProgress) -> Unit) -> ExportResult) = RecordedRun(body)

    private class ClassifiedIOException(override val failureClass: FailureClass) :
        IOException("classified"),
        ClassifiedFailure

    private suspend fun ExportHandle.outcome(): ExportOutcome =
        status.filterIsInstance<ExportStatus.Finished>().first().outcome

    private class MemoryMarkers : ActiveExportMarkers {
        val stored = mutableMapOf<ExportSource, ActiveExport>()

        override suspend fun write(export: ActiveExport) {
            stored[export.source] = export
        }

        override suspend fun take(source: ExportSource): ActiveExport? = stored.remove(source)

        override suspend fun clear(source: ExportSource) {
            stored.remove(source)
        }
    }
}
