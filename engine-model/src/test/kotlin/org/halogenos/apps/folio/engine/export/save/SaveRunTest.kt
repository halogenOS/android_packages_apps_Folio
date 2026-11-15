// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.save

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.OpenedContent
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.engine.export.StoredDocuments
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.progress.ExportCostRepository
import org.halogenos.apps.folio.engine.export.progress.ExportSizeBucket
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.engine.export.publish.StagedRenderPublisher
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.halogenos.apps.folio.engine.export.staged.ExportInput
import org.halogenos.apps.folio.engine.export.staged.ResultRenderer
import org.halogenos.apps.folio.engine.export.staged.RetainedRender
import org.halogenos.apps.folio.engine.export.staged.StagedRender
import org.halogenos.apps.folio.engine.export.trimmedCuts
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SaveRunTest {
    @get:Rule val temporary = TemporaryFolder()

    private val facts = sourceFacts()
    private val input = ExportInput(ContentUri("content://media/external/video/media/1"), facts)
    private val original = OpenedContent("content://media/external/video/media/1", "clip", VIDEO, bytes = null)
    private val saved = SavedMedia("content://media/external/video/media/2", VIDEO)
    private val results by lazy { temporary.newFolder("export-results") }
    private var renders = 0
    private var publishFails = true

    private val renderer = ResultRenderer { _, request, _ ->
        renders++
        val file = File(File(results, "render-$renders").apply { check(mkdirs()) }, "result.mp4")
        file.writeText("video")
        StagedRender(
            file,
            request.container,
            request.plan.timeline.duration,
            request.plan.video.geometry,
            ExportWorkload.Copied(ExportSizeBucket.UP_TO_1080),
            codecs = emptyList(),
        )
    }

    private val publisher = StagedRenderPublisher { _, staged, copied ->
        if (publishFails) throw IOException("The media store refused the row")
        copied(staged.file.length())
        saved
    }

    private val services by lazy {
        SaveServices(
            renderer,
            publisher,
            RetainedRender(results, Dispatchers.Unconfined),
            ExportCostRepository(StoredDocuments()),
            thermal = { flowOf(false) },
            clock = MonotonicClock { MonotonicTime(0) },
        )
    }

    @Test
    fun `a save retried after its publishing failed publishes the kept render without rendering again`() =
        runBlocking {
            runCatching { SaveRun(input, original, request(), services).run {} }
            publishFails = false

            val result = SaveRun(input, original, request(), services).run {}

            assertEquals(saved, result.media)
            assertEquals(1, renders)
        }

    @Test
    fun `a save of another cut renders again`() = runBlocking {
        runCatching { SaveRun(input, original, request(endUs = 1_900_000), services).run {} }
        publishFails = false

        SaveRun(input, original, request(endUs = 1_500_000), services).run {}

        assertEquals(2, renders)
    }

    private fun request(endUs: Long = 1_900_000) =
        RenderRequest(facts.identity, exportPlan(facts, trimmedCuts(facts, 0, endUs)), RenderedKind.VIDEO)

    private companion object {
        val VIDEO = MimeType("video/mp4")
    }
}
