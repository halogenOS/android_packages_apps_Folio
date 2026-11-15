// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.duration
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.trimmed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoCutsTest {
    private val frames = FrameIndex.of(everySecond(48))

    private fun range(start: Long, end: Long) = sourceSpan(seconds(start), seconds(end))

    private fun VideoCuts.splitAt(timeUs: Long) = splitAt(frames, SourceTime(timeUs))

    private val threeParts = cutsOf(seconds(48)).splitting(seconds(16)).splitting(seconds(21))

    @Test
    fun `cuts keep all footage until explicit removal`() {
        val original = cutsOf(seconds(48))
        val first = original.splitting(seconds(16))
        assertEquals(2, first.sections.size)
        assertEquals(3, threeParts.sections.size)
        assertEquals(duration(seconds(48)), first.resultDuration)
        assertEquals(duration(seconds(48)), threeParts.resultDuration)
        assertEquals(CutPlan.from(original), CutPlan.from(threeParts))
        assertEquals(duration(seconds(43)), threeParts.removing(range(16, 21)).resultDuration)
        assertEquals(duration(seconds(5)), threeParts.removing(range(16, 21)).removedDuration)
    }

    @Test
    fun `outer trim preserves hidden removal and split records`() {
        val edited = threeParts.removing(range(16, 21))
        val short = edited.trimmed(seconds(24), seconds(45))
        assertEquals(edited, short.trimmed(0, seconds(48)))
        assertEquals(duration(seconds(48)), edited.restore(range(16, 21)).resultDuration)
    }

    @Test
    fun `combined cuts resolve to thirty three seconds`() {
        val cut = listOf(16L, 21L, 32L, 36L).fold(cutsOf(seconds(48))) { cuts, time -> cuts.splitting(seconds(time)) }
        val edited = cut.removing(range(16, 21)).removing(range(32, 36)).trimmed(seconds(3), seconds(45))
        val plan = CutPlan.from(edited)
        val end = result(seconds(33))
        assertEquals(duration(seconds(33)), plan.duration)
        assertEquals(listOf(range(3, 16), range(21, 32), range(36, 45)), plan.spans)
        assertEquals(source(seconds(21)), plan.sourceAt(result(seconds(13))))
        assertEquals(source(seconds(45)), plan.sourceAt(end))
        assertEquals(result(seconds(13)), plan.resultAt(source(seconds(18))))
        assertEquals(source(seconds(3)), plan.sourceAt(result(0)))
        assertEquals(source(seconds(36)), plan.sourceAt(result(seconds(24))))
        assertEquals(result(0), plan.resultAt(source(seconds(1))))
        assertEquals(result(seconds(13)), plan.resultAt(source(seconds(16))))
        assertEquals(result(seconds(25)), plan.resultAt(source(seconds(37))))
        assertEquals(end, plan.resultAt(source(seconds(46))))
        assertEquals(source(seconds(45) - 1), plan.reviewSourceAt(end))
    }

    @Test
    fun `invalid cuts and empty outputs leave the recipe untouched`() {
        val edited = threeParts.removing(range(16, 21))
        for (time in listOf(0L, 16L, 18L, 21L, 48L)) assertTrue(edited.splitAt(seconds(time)) is SplitResult.Blocked)
        val outsideKept = edited.trim(source(seconds(17)), source(seconds(20)), frames)
        assertEquals(TrimResult.Blocked(TrimBlocker.KEEPS_NO_PART), outsideKept)
        val empty = edited.trim(source(seconds(20)), source(seconds(20)), frames)
        assertEquals(TrimResult.Blocked(TrimBlocker.EMPTY), empty)
        assertEquals(TrimResult.Blocked(TrimBlocker.BEYOND_VIDEO), edited.trim(source(0), source(seconds(49)), frames))
        val last = edited.removing(range(0, 16))
        assertEquals(RemoveResult.Blocked(RemoveBlocker.LAST_KEPT_PART), last.remove(range(21, 48), frames))
        assertEquals(RemoveResult.Blocked(RemoveBlocker.NOT_A_KEPT_PART), last.remove(range(0, 16), frames))
    }

    @Test
    fun `clipped removal uses the identity of the underlying part`() {
        val trimmed = threeParts.trimmed(seconds(18), seconds(45))
        val removed = trimmed.removing(trimmed.sections.first().source)
        assertEquals(setOf(range(16, 21)), removed.removed)
        assertEquals(duration(seconds(43)), removed.trimmed(0, seconds(48)).resultDuration)
    }

    @Test
    fun `microsecond cuts do not round through milliseconds`() {
        val cuts = cutsOf(100_000).splitting(33_367)
        assertEquals(source(33_367), cuts.sections.first().visible.end)
    }

    @Test
    fun `a cancelled trim keeps redo and the committed cuts`() {
        val history = EditHistory(cutsOf(seconds(48)))
        history.change(history.current.splitting(seconds(16)))
        history.undo()
        val before = history.current
        val gesture = history.beginGesture()
        history.change(history.current.trimmed(seconds(3), seconds(45)))
        assertEquals(before, history.state.value.committed)
        gesture.cancel()
        assertEquals(before, history.current)
        assertTrue(history.state.value.canRedo)
        history.redo()
        assertEquals(listOf(source(seconds(16))), history.current.splits)
    }

    @Test
    fun `a completed drag creates one undo step`() {
        val history = EditHistory(cutsOf(seconds(48)))
        val gesture = history.beginGesture()
        for (time in 1L..8L) history.change(history.current.trimmed(seconds(time), seconds(48)))
        gesture.commit()
        assertEquals(1, history.state.value.undo.size)
        history.undo()
        assertEquals(SourceTime.START, history.current.start)
        history.redo()
        assertEquals(source(seconds(8)), history.current.start)
    }

    @Test
    fun `parts are found between adjacent boundaries whether kept removed or trimmed out`() {
        val cuts = threeParts.removing(range(16, 21)).trimmed(seconds(22), seconds(45))
        assertEquals(range(0, 16), cuts.partAt(source(0)))
        assertEquals(range(16, 21), cuts.partAt(source(seconds(16))))
        assertEquals(range(16, 21), cuts.partAt(source(seconds(21) - 1)))
        assertEquals(range(21, 48), cuts.partAt(source(seconds(47))))
        assertTrue(cuts.hasPart(range(0, 16)))
        assertTrue(cuts.hasPart(range(16, 21)))
        assertEquals(false, cuts.hasPart(range(0, 21)))
        assertEquals(false, cuts.hasPart(range(22, 45)))
        assertEquals(false, cuts.hasPart(range(48, 49)))
    }

    @Test
    fun `a split past the cut limit is blocked`() {
        val length = MAX_CUTS + 2L
        val full = (1L..MAX_CUTS).fold(cutsOf(seconds(length))) { cuts, second -> cuts.splitting(seconds(second)) }
        val blocked = full.splitAt(FrameIndex.of(everySecond(length)), SourceTime(seconds(MAX_CUTS + 1L)))
        assertEquals(SplitResult.Blocked(SplitBlocker.TOO_MANY_CUTS), blocked)
    }

    @Test
    fun `a split is blocked outside kept parts and at their bounds`() {
        val cuts = threeParts.removing(range(16, 21)).trimmed(seconds(3), seconds(45))
        fun blocked(blocker: SplitBlocker) = SplitResult.Blocked(blocker)
        assertEquals(SplitResult.Splits(source(seconds(10))), cuts.splitAt(seconds(10)))
        assertEquals(blocked(SplitBlocker.AT_CUT), cuts.splitAt(seconds(16)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), cuts.splitAt(seconds(3)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), cuts.splitAt(seconds(45)))
        assertEquals(blocked(SplitBlocker.IN_REMOVED), cuts.splitAt(seconds(18)))
        assertEquals(blocked(SplitBlocker.OUTSIDE_KEPT), cuts.splitAt(seconds(1)))
        assertEquals(blocked(SplitBlocker.OUTSIDE_KEPT), cuts.splitAt(seconds(46)))
    }

    @Test
    fun `an end inside the final frame interval retains the final frame`() {
        val sparse = FrameIndex.of(longArrayOf(0, 5_000_000, 9_900_000))
        val end = source(10_000_000)
        val boundary = sparse.editBoundary(source(9_950_000), end)
        assertEquals(end, boundary)
        assertEquals(cutsOf(10_000_000), cutsOf(10_000_000).trimmed(0, boundary.us))
        assertEquals(TrimResult.Blocked(TrimBlocker.EMPTY), cutsOf(10_000_000).trim(boundary, end, sparse))
        assertEquals(source(9_900_000), sparse.editBoundary(source(9_900_000), end))
        assertNull(sparse.atOrAfter(source(9_950_000)))
        assertEquals(end, sparse.editBoundary(end, end))
    }

    @Test
    fun `cuts must stay ordered inside the video and keep a part`() {
        val ten = MediaDuration(seconds(10))
        val invalid = listOf(
            { VideoCuts(ten, splits = listOf(source(seconds(5)), source(seconds(3)))) },
            { VideoCuts(ten, splits = listOf(source(seconds(5)), source(seconds(5)))) },
            { VideoCuts(ten, splits = listOf(source(seconds(10)))) },
            { VideoCuts(ten, removed = setOf(range(0, 10))) },
            { VideoCuts(ten, splits = listOf(source(seconds(5))), removed = setOf(range(0, 6))) },
            { VideoCuts(ten, start = source(seconds(5)), end = source(seconds(5))) },
        )
        for (cuts in invalid) assertThrows(IllegalArgumentException::class.java) { cuts() }
    }
}
