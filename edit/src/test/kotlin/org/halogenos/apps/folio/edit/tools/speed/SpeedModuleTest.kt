// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.speed

import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.duration
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.reread
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.resultSpan
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SpeedModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10), audio = true)
    private val part = EditScope.Part(sourceSpan(seconds(4), seconds(10)))
    private val split = VideoDocument(cutsOf(seconds(10))).splitAt(4)

    private fun VideoDocument.splitAt(atSeconds: Long): VideoDocument =
        split(cuts.splitAt(facts.frames, source(seconds(atSeconds))) as SplitResult.Splits)

    private fun planned(document: VideoDocument) = facts.plan(document, SpeedModule)

    @Test
    fun `a state round trips and the normal rate always keeps the pitch`() {
        val state = SpeedState(Rate(200), keepsPitch = false)
        assertEquals(state, SpeedModule.roundTripped(state))
        assertEquals(SpeedState(), SpeedState.of(Rate.NORMAL, keepsPitch = false))
        assertThrows(IllegalArgumentException::class.java) { SpeedState(Rate.NORMAL, keepsPitch = false) }
    }

    @Test
    fun `a part rate changes its exact result range and stretches its audio`() {
        val plan = planned(split.with(SpeedModule, part, SpeedState(Rate(200), keepsPitch = false)))
        assertEquals(duration(seconds(7)), plan.timeline.duration)
        assertEquals(listOf(duration(seconds(4)), duration(seconds(3))), plan.timeline.spans.map { it.resultDuration })
        assertEquals(
            listOf(AudioProcessorSpec.Stretch(Rate(200), keepsPitch = false, resultSpan(seconds(4), seconds(7)))),
            plan.audio?.original?.processors,
        )
        assertEquals(listOf(result(seconds(7))), plan.video.segments.map { it.span.end })
    }

    @Test
    fun `a whole rate keeps part audio independent when only pitch changes`() {
        val document = split
            .with(SpeedModule, EditScope.Whole, SpeedState(Rate(200)))
            .with(SpeedModule, part, SpeedState(Rate(200), keepsPitch = false))
        val plan = planned(document)
        assertEquals(duration(seconds(5)), plan.timeline.duration)
        assertEquals(
            listOf(
                AudioProcessorSpec.Stretch(Rate(200), keepsPitch = true, resultSpan(0, seconds(2))),
                AudioProcessorSpec.Stretch(Rate(200), keepsPitch = false, resultSpan(seconds(2), seconds(5))),
            ),
            plan.audio?.original?.processors,
        )
    }

    @Test
    fun `whole and part rates round trip through the draft`() {
        val document = split
            .with(SpeedModule, EditScope.Whole, SpeedState(Rate(50)))
            .with(SpeedModule, part, SpeedState(Rate(400), keepsPitch = false))
        val draft = VideoDraft(document)
        assertEquals(DraftRead.Restored(draft), facts.reread(draft, SpeedModule))
    }

    @Test
    fun `splitting propagates rate and pitch to both parts`() {
        val divided = split.with(SpeedModule, part, SpeedState(Rate(200))).splitAt(6)
        for (half in listOf(sourceSpan(seconds(4), seconds(6)), sourceSpan(seconds(6), seconds(10)))) {
            assertEquals(SpeedState(Rate(200)), divided.modules[SpeedModule, EditScope.Part(half)])
        }
    }
}
