// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.ResultContainer
import org.halogenos.apps.folio.engine.export.progress.ExportSizeBucket
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.halogenos.apps.folio.engine.export.trimmedCuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RetainedRenderTest {
    @get:Rule val temporary = TemporaryFolder()

    private val results by lazy { temporary.newFolder("export-results") }
    private val retained by lazy { RetainedRender(results, Dispatchers.Unconfined) }

    @Test
    fun `a kept result is claimed by its own request`() {
        val kept = staged("cut")
        retained.keep(request("cut"), kept)

        assertSame(kept, retained.claim(request("cut")))
        assertEquals(ByteSize.ZERO, retained.keptBytes)
        assertTrue(kept.file.exists())
    }

    @Test
    fun `a claim by another request deletes the kept result and its folder`() = runBlocking {
        val kept = staged("cut")
        retained.keep(request("cut"), kept)

        assertNull(retained.claim(request("other cut")))
        retained.clearAndJoin()

        assertFalse(File(results, "cut").exists())
    }

    @Test
    fun `keeping a new result deletes the one kept before`() = runBlocking {
        val first = staged("first")
        val second = staged("second")
        retained.keep(request("first"), first)
        retained.keep(request("second"), second)
        retained.clearAndJoin()

        assertFalse(first.file.exists())
        assertFalse(second.file.exists())
    }

    @Test
    fun `the kept result counts its bytes and nothing kept counts none`() {
        assertEquals(ByteSize.ZERO, retained.keptBytes)

        val kept = staged("cut")
        retained.keep(request("cut"), kept)

        assertEquals(ByteSize(kept.file.length()), retained.keptBytes)
    }

    private val facts = sourceFacts()

    private fun staged(cut: String): StagedRender {
        val plan = request(cut).plan
        return StagedRender(
            File(File(results, cut).apply { check(mkdirs()) }, "result.mp4").apply { writeText("video") },
            ResultContainer.MP4_VIDEO,
            plan.timeline.duration,
            plan.video.geometry,
            ExportWorkload.Copied(ExportSizeBucket.UP_TO_1080),
            codecs = emptyList(),
        )
    }

    private fun request(cut: String): RenderRequest {
        val end = mapOf("cut" to 1_900_000L, "other cut" to 1_500_000L, "first" to 1_000_000L, "second" to 500_000L)
        val cuts = trimmedCuts(facts, 0, end.getValue(cut))
        return RenderRequest(facts.identity, exportPlan(facts, cuts), RenderedKind.VIDEO)
    }
}
