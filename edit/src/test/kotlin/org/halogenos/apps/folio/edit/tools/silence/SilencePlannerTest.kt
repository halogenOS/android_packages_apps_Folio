// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.silence

import org.halogenos.apps.folio.core.time.durationOfTicks
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.analysis.RmsWindows
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.history.VideoEditHistory
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.trimmed
import org.halogenos.apps.folio.edit.video.SplitBlocker
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SilencePlannerTest {
    private val durationUs = 6_000_000L
    private val frames = FrameIndex.of(LongArray(120) { it * 50_000L })
    private val cuts = cutsOf(durationUs)
    private val gaps = RmsWindows(List(120) { if (it in 20 until 40 || it in 60 until 80) 0.0 else 0.25 })
    private val silent = RmsWindows(List(120) { 0.0 })
    private val twoGaps = listOf(sourceSpan(1_000_000, 2_000_000), sourceSpan(3_000_000, 4_000_000))

    private fun proposed(cuts: VideoCuts, settings: SilenceSettings = SilenceSettings()) =
        SilencePlanner.propose(gaps, cuts, frames, settings) as SilencePlan.Proposed

    private fun applied(document: VideoDocument, plan: SilencePlan.Proposed): VideoDocument =
        (SilencePlanner.apply(document, plan, frames) as SilenceApplyResult.Applied).document

    @Test
    fun `two gaps become two frame bound removals in one undo entry`() {
        val plan = proposed(cuts)
        assertEquals(twoGaps, plan.proposals)
        val original = VideoDocument(cuts)
        val next = applied(original, plan)
        assertEquals(listOf(1_000_000L, 2_000_000L, 3_000_000L, 4_000_000L).map(::source), next.cuts.splits)
        assertEquals(twoGaps.toSet(), next.cuts.removed)
        val history = VideoEditHistory(original)
        history.change(next)
        assertTrue(history.state.value.canUndo)
        history.undo()
        assertEquals(original, history.document)
        assertTrue(history.state.value.canRedo)
    }

    @Test
    fun `proposals follow trimmed kept ranges and existing cuts`() {
        val withCut = cuts.trimmed(500_000, 5_500_000).splitting(2_000_000)
        val next = applied(VideoDocument(withCut), proposed(withCut))
        assertEquals(twoGaps, next.cuts.sections.filter { it.removed }.map { it.visible })
        assertEquals(2, next.cuts.removed.size)
        assertEquals(source(500_000), next.cuts.start)
        assertEquals(source(5_500_000), next.cuts.end)
    }

    @Test
    fun `all silent input is blocked`() {
        val plan = SilencePlanner.propose(silent, cuts, frames, SilenceSettings())
        assertEquals(SilencePlan.Blocked(SilenceBlocker.NO_SOUND_IN_KEPT_PARTS), plan)
    }

    @Test
    fun `a proposal that no longer fits the cuts is refused with the cut that failed`() {
        val plan = proposed(cuts)
        val onlyGap = VideoDocument(cuts.splitting(1_000_000).splitting(2_000_000))
        val trimmedAway = onlyGap.copy(cuts = onlyGap.cuts.trimmed(1_000_000, 2_000_000))
        assertEquals(
            SilenceApplyResult.Blocked(SilenceApplyBlocker.SplitRefused(SplitBlocker.OUTSIDE_KEPT)),
            SilencePlanner.apply(trimmedAway, plan, frames),
        )
    }

    @Test
    fun `all silent thirty fps input covers the whole kept range`() {
        val thirty = FrameIndex.of(LongArray(180) { durationOfTicks(it.toLong(), 30).inWholeMicroseconds })
        val plan = SilencePlanner.propose(silent, cuts, thirty, SilenceSettings())
        assertEquals(SilencePlan.Blocked(SilenceBlocker.NO_SOUND_IN_KEPT_PARTS), plan)
    }

    @Test
    fun `empty pcm is also all silent`() {
        assertEquals(
            SilencePlan.Blocked(SilenceBlocker.NO_SOUND_IN_KEPT_PARTS),
            SilencePlanner.propose(RmsWindows(emptyList()), cuts, frames, SilenceSettings()),
        )
    }

    @Test
    fun `a gap shorter than the minimum length is kept`() {
        val settings = SilenceSettings(minimumLength = MediaDuration.ofMilliseconds(1_500))
        val plan = SilencePlanner.propose(gaps, cuts, frames, settings)
        assertEquals(SilencePlan.Blocked(SilenceBlocker.NO_SILENT_PARTS), plan)
    }
}
