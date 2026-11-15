// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.result

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.video.TrimResult
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.videoeditor.testing.requestsWithHardwareAvc
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ResultRequestsTest {
    private val facts = twoSecondFacts()
    private val requests = facts.requestsWithHardwareAvc()
    private val document = facts.wholeDocument()

    @Test
    fun theRequestNamesTheOpenedSourceAndRendersAnExportOfTheResolvedOutput() {
        val output = writable(document).output
        val request = requests.request(document, output, RenderedKind.VIDEO)

        assertEquals(facts.identity, request.source)
        assertEquals(PlanTarget.Export(output), request.plan.target)
        assertEquals(RenderedKind.VIDEO, request.kind)
    }

    @Test
    fun equalDocumentsGiveEqualRequestsAndChangedCutsDoNot() {
        val output = writable(document).output
        val oneSecondIn = SourceTime.START + MediaDuration.ofSeconds(1)
        val trimmed = (document.cuts.trim(SourceTime(0), oneSecondIn, facts.frames) as TrimResult.Trimmed).cuts

        val request = requests.request(document, output, RenderedKind.VIDEO)

        assertEquals(request, requests.request(document, output, RenderedKind.VIDEO))
        assertNotEquals(request, requests.request(document.copy(cuts = trimmed), output, RenderedKind.VIDEO))
    }

    private fun writable(document: VideoDocument) =
        requests.resolution(document, OutputPreset.Original) as OutputResolution.Writable
}
