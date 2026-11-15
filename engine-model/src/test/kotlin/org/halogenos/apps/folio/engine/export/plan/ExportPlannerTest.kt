// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.export.FRAMES_PER_SYNC
import org.halogenos.apps.folio.engine.export.FRAME_US
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.originalSettings
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.halogenos.apps.folio.engine.export.trimmedCuts
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportPlannerTest {
    private val facts = sourceFacts()
    private val secondSync = FRAMES_PER_SYNC * FRAME_US

    @Test
    fun onlyTheWholeUnchangedSourceInAnMp4FileIsCopied() {
        assertEquals(ExportRoute.COPY, route(facts))
        assertEquals(ExportRoute.REMUX, route(facts, container = SourceContainer.MATROSKA))
    }

    @Test
    fun aCutAtASyncSampleIsRemuxedAndACutBetweenSyncSamplesIsEncoded() {
        assertEquals(ExportRoute.REMUX, route(facts, trimmedCuts(facts, secondSync, facts.duration.us)))
        assertEquals(ExportRoute.ENCODE, route(facts, trimmedCuts(facts, secondSync + FRAME_US, facts.duration.us)))
    }

    @Test
    fun aChangedVideoBitrateIsEncoded() {
        val lower = originalSettings(facts).copy(videoBitrate = BitRate(2_000_000))
        val request = RenderRequest(facts.identity, exportPlan(facts, settings = lower), RenderedKind.VIDEO)

        assertEquals(ExportRoute.ENCODE, ExportPlanner.route(request, facts, SourceContainer.MP4))
    }

    @Test
    fun audioResultsAreAlwaysEncoded() {
        val audio = RenderRequest(facts.identity, exportPlan(facts), RenderedKind.AUDIO)

        assertEquals(ExportRoute.ENCODE, ExportPlanner.route(audio, facts, SourceContainer.MP4))
    }

    @Test
    fun aSecondVideoTrackPreventsARemux() {
        val several = sourceFacts(secondVideo = true)

        assertEquals(ExportRoute.ENCODE, route(several, trimmedCuts(several, secondSync, several.duration.us)))
    }

    @Test
    fun unchangedSdrPixelsAreEncodedFromDecodedPlanes() {
        assertEquals(EncodeTransport.PLANE, ExportPlanner.transport(exportPlan(facts), facts.video))
    }

    private fun route(
        facts: SourceFacts,
        cuts: VideoCuts = VideoCuts(facts.duration),
        container: SourceContainer = SourceContainer.MP4,
    ): ExportRoute {
        val request = RenderRequest(facts.identity, exportPlan(facts, cuts), RenderedKind.VIDEO)
        return ExportPlanner.route(request, facts, container)
    }
}
