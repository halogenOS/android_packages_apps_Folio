// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPresentationTest {
    @Test
    fun `a delayed latch does not hold back submissions and shown frames stay in order`() = runBlocking {
        val harness = Harness(this)
        val handoffs = (1..FRAMES).map { CompletableDeferred<Unit>() }
        try {
            assertTrue(harness.submit(0))
            val allSubmitted = CompletableDeferred<Unit>()
            val submitting = launch {
                for (frame in 1..FRAMES) {
                    val submitted = harness.submit(frame, handoffs[frame - 1]) {
                        if (frame == FRAMES) allSubmitted.complete(Unit)
                    }
                    assertTrue(submitted)
                }
            }
            allSubmitted.await()
            assertEquals(listOf(0), harness.shown)
            assertTrue(handoffs.none { it.isCompleted })

            repeat(FRAMES) { harness.releaseLatch() }
            submitting.join()
            harness.presentation.finish()

            assertEquals((0..FRAMES).toList(), harness.shown)
            assertTrue(handoffs.all { it.isCompleted })
        } finally {
            harness.presentation.close()
        }
    }

    @Test
    fun `closing completes every pending handoff`() = runBlocking {
        val harness = Harness(this)
        val handoffs = (1..FRAMES).map { CompletableDeferred<Unit>() }
        try {
            assertTrue(harness.submit(0))
            val allSubmitted = CompletableDeferred<Unit>()
            val submitting = launch {
                for (frame in 1..FRAMES) {
                    harness.submit(frame, handoffs[frame - 1]) { if (frame == FRAMES) allSubmitted.complete(Unit) }
                }
            }
            allSubmitted.await()

            harness.presentation.close()
            submitting.join()

            assertTrue(handoffs.all { it.isCompleted })
            assertEquals(listOf(0), harness.shown)
        } finally {
            harness.presentation.close()
        }
    }

    @Test
    fun `a surface change stops the play and completes queued handoffs`() = runBlocking {
        val harness = Harness(this)
        val handoffs = (1..2).map { CompletableDeferred<Unit>() }
        try {
            assertTrue(harness.submit(0))
            for (frame in 1..2) assertTrue(harness.submit(frame, handoffs[frame - 1]))
            harness.releaseLatch(FrameWait.SURFACE_CHANGED)
            harness.presentation.finish()

            assertFalse(harness.presentation.active)
            assertEquals(listOf(0), harness.shown)
            assertTrue(handoffs.all { it.isCompleted })
        } finally {
            harness.presentation.close()
        }
    }

    @Test
    fun `a superseded frame completes its handoff and later frames continue`() = runBlocking {
        val harness = Harness(this)
        val handoffs = (1..2).map { CompletableDeferred<Unit>() }
        try {
            assertTrue(harness.submit(0))
            for (frame in 1..2) assertTrue(harness.submit(frame, handoffs[frame - 1]))

            harness.releaseLatch(FrameWait.SUPERSEDED)
            harness.releaseLatch()
            harness.presentation.finish()

            assertTrue(harness.presentation.active)
            assertEquals(listOf(0, 2), harness.shown)
            assertTrue(handoffs.all { it.isCompleted })
        } finally {
            harness.presentation.close()
        }
    }

    @Test
    fun `a future frame waits for display frames instead of a timer`() = runBlocking {
        val clock = SteppedClock()
        val waiting = CompletableDeferred<Unit>()
        val displayFrame = CompletableDeferred<Unit>()
        val presented = CompletableDeferred<Unit>()
        val presentation = PlaybackPresentation<Int>(
            scope = this,
            startClock = { PlaybackClock(ResultTime.START, clock, waitsForAudio = false) },
            awaitShown = { FrameWait.SHOWN },
            awaitDisplayFrame = {
                waiting.complete(Unit)
                displayFrame.await()
            },
            initialLead = MediaDuration.ZERO,
            clock = clock,
            onShown = {},
        )
        try {
            assertTrue(presentation.submit(0, ResultTime.START, null, { true }) { true })
            val submitting = launch {
                presentation.submit(1, ResultTime(10_000), null, { true }) { true.also { presented.complete(Unit) } }
            }
            waiting.await()
            assertFalse(presented.isCompleted)

            clock.pass(10.milliseconds)
            displayFrame.complete(Unit)
            presented.await()
            submitting.join()
            presentation.finish()
        } finally {
            presentation.close()
        }
    }

    @Test
    fun `a measured latency below the initial lead takes over after the first latch`() {
        val lead = PresentationLead(initial = MediaDuration(54_000))
        lead.record(MediaDuration(20_000))
        assertEquals(ResultTime(30_000), lead.deadline(ResultTime(50_000)))
        assertEquals(ResultTime.START, lead.deadline(ResultTime(10_000)))
    }

    @Test
    fun `a stable latency latches every frame at its result time`() {
        val lead = PresentationLead(initial = MediaDuration(54_000))
        lead.record(LATENCY)
        val results = (8..8 + FRAMES).map { ResultTime(it * FRAME_INTERVAL_US) }
        val deadlines = results.map(lead::deadline)
        assertEquals(results, deadlines.map { it + LATENCY })
        assertTrue(deadlines.zipWithNext().all { (earlier, later) -> earlier < later })
    }

    @Test
    fun `the latency estimate smooths changes without overflowing`() {
        val lead = PresentationLead(initial = MediaDuration.ZERO)
        lead.record(MediaDuration(120))
        lead.record(MediaDuration.ZERO)
        assertEquals(MediaDuration(90), lead.lead)

        val overflow = PresentationLead(initial = MediaDuration.ZERO)
        overflow.record(MediaDuration(Long.MAX_VALUE))
        overflow.record(MediaDuration.ZERO)
        assertTrue(overflow.lead < MediaDuration(Long.MAX_VALUE))
    }

    private class Harness(scope: CoroutineScope) {
        private val clock = SteppedClock(stepPerRead = 1.nanoseconds)
        private var first = true
        private val latches = Channel<CompletableDeferred<FrameWait>>(capacity = Channel.UNLIMITED)
        val shown = mutableListOf<Int>()

        val presentation = PlaybackPresentation<Int>(
            scope = scope,
            startClock = { PlaybackClock(ResultTime.START, clock, waitsForAudio = false) },
            awaitShown = {
                if (first) {
                    first = false
                    FrameWait.SHOWN
                } else {
                    CompletableDeferred<FrameWait>().also { latches.send(it) }.await()
                }
            },
            awaitDisplayFrame = {},
            initialLead = MediaDuration.ZERO,
            clock = clock,
            onShown = shown::add,
        )

        suspend fun submit(frame: Int, handoff: CompletableDeferred<Unit>? = null, presented: () -> Unit = {}) =
            presentation.submit(frame, ResultTime.START, handoff, { true }) { true.also { presented() } }

        suspend fun releaseLatch(result: FrameWait = FrameWait.SHOWN) {
            val latch = latches.receive()
            clock.pass((FRAME_INTERVAL_US * LATCH_FRAMES).microseconds)
            latch.complete(result)
        }
    }

    private companion object {
        const val FRAMES = 8
        const val FRAME_INTERVAL_US = 16_000L
        const val LATCH_FRAMES = 5
        val LATENCY = MediaDuration(120_000)
    }
}
