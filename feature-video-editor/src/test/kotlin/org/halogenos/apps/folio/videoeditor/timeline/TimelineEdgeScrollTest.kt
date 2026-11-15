// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

private const val SETTLING_TURNS = 3

class TimelineEdgeScrollTest {
    @Test
    fun framesAreAwaitedOnlyWhileARequestIsHeld() = runBlocking {
        val frames = Frames()
        val scroll = TimelineEdgeScroll()
        val offsets = mutableListOf<Long>()
        var moves = 0
        val job = launch(frames) {
            scroll.run(speedUsPerSecond = { 1_000_000.0 }) { request, offsetUs ->
                offsets += offsetUs
                request.move()
                true
            }
        }
        settle()
        assertEquals(0, frames.awaiters)
        scroll.request = TimelineEdgeRequest(positionXPx = 0f) { moves++ }
        frames.at(1_000_000_000)
        frames.at(1_016_000_000)
        frames.at(1_032_000_000)
        assertEquals(listOf(16_000L, 16_000L), offsets)
        assertEquals(2, moves)
        scroll.request = null
        frames.at(1_048_000_000)
        val awaited = frames.awaiters
        settle()
        assertEquals(awaited, frames.awaiters)
        assertEquals(2, offsets.size)
        job.cancel()
    }

    @Test
    fun aBlockedPanDropsTheRemainderAndANewHoldStartsWithoutElapsedTime() = runBlocking {
        val frames = Frames()
        val scroll = TimelineEdgeScroll()
        val offsets = mutableListOf<Long>()
        var blocked = true
        val job = launch(frames) {
            scroll.run(speedUsPerSecond = { 100.0 }) { _, offsetUs ->
                offsets += offsetUs
                !blocked
            }
        }
        scroll.request = TimelineEdgeRequest(positionXPx = 0f) {}
        frames.at(0)
        frames.at(15_000_000)
        blocked = false
        frames.at(30_000_000)
        assertEquals(listOf(2L, 2L), offsets)
        scroll.request = null
        frames.at(1_000_000_000)
        scroll.request = TimelineEdgeRequest(positionXPx = 0f) {}
        frames.at(2_000_000_000)
        assertEquals(2, offsets.size)
        job.cancel()
    }

    @Test
    fun aHeldFingerAwayFromTheEdgesAwaitsNoFrame() = runBlocking {
        val frames = Frames()
        val scroll = TimelineEdgeScroll()
        var speed = 0.0
        val offsets = mutableListOf<Long>()
        val job = launch(frames) {
            scroll.run(speedUsPerSecond = { speed }) { _, offsetUs ->
                offsets += offsetUs
                true
            }
        }
        scroll.request = TimelineEdgeRequest(positionXPx = 50f) {}
        settle()
        assertEquals(0, frames.awaiters)
        speed = 1_000_000.0
        scroll.request = TimelineEdgeRequest(positionXPx = 0f) {}
        frames.at(0)
        frames.at(16_000_000)
        assertEquals(listOf(16_000L), offsets)
        speed = 0.0
        frames.at(32_000_000)
        val awaited = frames.awaiters
        settle()
        assertEquals(awaited, frames.awaiters)
        assertEquals(1, offsets.size)
        job.cancel()
    }

    private class Frames : MonotonicFrameClock {
        private val timestamps = Channel<Long>(Channel.UNLIMITED)

        var awaiters = 0
            private set

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            awaiters++
            return onFrame(timestamps.receive())
        }

        suspend fun at(nanoseconds: Long) {
            timestamps.send(nanoseconds)
            settle()
        }
    }
}

private suspend fun settle() = repeat(SETTLING_TURNS) { yield() }
