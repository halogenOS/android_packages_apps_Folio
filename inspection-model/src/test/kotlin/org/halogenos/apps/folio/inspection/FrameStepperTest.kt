// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import kotlin.time.Duration
import kotlin.time.TestTimeSource
import kotlin.time.TimeMark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameStepperTest {
    private val frames = FrameIndex.of(longArrayOf(0, 40_000, 80_000, 120_000, 186_600, 253_200))

    @Test
    fun `a forward hold shows every next frame after its interval at hold speed, across both frame rates`() {
        val first = frames.at(SourceTime.START)
        assertEquals(paced(first, FrameStep.NEXT), held(FrameStep.NEXT, first))
    }

    @Test
    fun `a backward hold shows every previous frame after its interval at hold speed, across both frame rates`() {
        assertEquals(paced(frames.last, FrameStep.PREVIOUS), held(FrameStep.PREVIOUS, frames.last))
    }

    @Test
    fun `a released hold shows no frame after the release`() {
        val first = frames.at(SourceTime.START)
        assertEquals(paced(first, FrameStep.NEXT).take(2), held(FrameStep.NEXT, first, releasedAfter = 2))
    }

    private fun paced(from: Frame, step: FrameStep): List<Shown> {
        val shown = mutableListOf<Shown>()
        var frame = from
        var at = Duration.ZERO
        while (true) {
            val next = frames.adjacent(frame, step).takeIf { it != frame } ?: return shown
            at += (maxOf(next.time, frame.time) - minOf(next.time, frame.time)).duration / HOLD_SPEED
            shown += Shown(next, at)
            frame = next
        }
    }

    private fun held(step: FrameStep, start: Frame, releasedAfter: Int? = null): List<Shown> = runBlocking {
        val clock = VirtualClock()
        val moves = RecordingMoves(frames, clock, start)
        val stepper = FrameStepper(this, InspectionQueue(this, SourceTime.START) { true }, moves, clock)
        moves.onShown = { count -> if (count == releasedAfter) stepper.endHold() }
        stepper.hold(step)
        stepper.holding.first { it == null }
        moves.shown
    }

    private data class Shown(val frame: Frame, val at: Duration)

    private class VirtualClock : HoldClock {
        private val time = TestTimeSource()
        private val start = time.markNow()

        val elapsed: Duration get() = start.elapsedNow()

        override fun markNow(): TimeMark = time.markNow()

        override suspend fun suspendUntil(deadline: TimeMark) {
            time += (-deadline.elapsedNow()).coerceAtLeast(Duration.ZERO)
        }
    }

    private class RecordingMoves(
        override val frames: FrameIndex,
        private val clock: VirtualClock,
        start: Frame,
    ) : FrameMoves {
        val shown = mutableListOf<Shown>()

        var onShown: (Int) -> Unit = {}

        override var selected: Frame? = start
            private set

        override fun pausePlayer() = Unit

        override suspend fun show(time: SourceTime): Boolean {
            val frame = frames.frameOf(time)
            shown += Shown(frame, clock.elapsed)
            selected = frame
            onShown(shown.size)
            return true
        }

        override fun holdEnded(step: FrameStep) = Unit
    }
}
