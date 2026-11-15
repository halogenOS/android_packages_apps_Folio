// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.FRAMES
import org.halogenos.apps.folio.engine.export.SOURCE_DURATION
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpectedOutputTest {
    @Test
    fun anEncodeKeepsTheVideoAndAudioTracksWithEveryRetainedFrame() {
        val expected = expected(sourceFacts(), RenderedKind.VIDEO, ExportRoute.ENCODE)

        assertEquals(listOf(TrackOrigin.Source(0), TrackOrigin.Source(1)), expected.tracks.map { it.origin })
        assertEquals(FRAMES, expected.video.single().frames.size)
        assertEquals(SOURCE_DURATION, expected.duration)
    }

    @Test
    fun anAudioResultDropsTheVideo() {
        val expected = expected(sourceFacts(), RenderedKind.AUDIO, ExportRoute.ENCODE)

        assertEquals(listOf(TrackOrigin.Source(1)), expected.tracks.map { it.origin })
    }

    @Test
    fun aCopyKeepsEveryVideoTrackAndOtherRoutesRefuseSeveral() {
        val several = sourceFacts(secondVideo = true)

        assertEquals(3, expected(several, RenderedKind.VIDEO, ExportRoute.COPY).tracks.size)
        val refused =
            assertThrows(ExportFailure::class.java) { expected(several, RenderedKind.VIDEO, ExportRoute.ENCODE) }
        assertEquals(ExportFailureReason.Classified(FailureClass.UNSUPPORTED_CONTENT), refused.reason)
    }

    @Test
    fun anAudioResultOfASilentSourceHasNoTrack() {
        val silent = sourceFacts(audio = false)

        assertThrows(ExportFailure::class.java) { expected(silent, RenderedKind.AUDIO, ExportRoute.ENCODE) }
    }

    private fun expected(facts: SourceFacts, kind: RenderedKind, route: ExportRoute): ExpectedOutput =
        ExpectedOutput.of(RenderRequest(facts.identity, exportPlan(facts), kind), facts, route)
}
