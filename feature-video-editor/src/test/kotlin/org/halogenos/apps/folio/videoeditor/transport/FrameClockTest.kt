// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameClockTest {
    @Test
    fun playingReadsOncePerFrameAndPausingPublishesTheExactTarget() = runBlocking {
        val frames = Frames()
        val clock = FrameClock(SourceTime(10))
        var playing = true
        var nativePosition = SourceTime(1_000)
        var reads = 0
        val following = launch(frames) {
            clock.follow(playing = { playing }, readPosition = { nativePosition.also { reads++ } })
        }

        frames.next()
        assertEquals(1, reads)
        assertEquals(SourceTime(1_000), clock.position)

        nativePosition = SourceTime(2_000)
        playing = false
        frames.next()
        frames.close()
        following.join()
        assertEquals(1, reads)
        assertEquals(SourceTime(1_000), clock.position)

        clock.showPaused(SourceTime(5_000))
        assertEquals(SourceTime(5_000), clock.position)
        assertEquals(1, reads)
    }

    @Test
    fun assistivePositionMovesInSteppedIntervalsOnlyWhilePlaying() = runBlocking {
        val frames = Frames()
        val clock = FrameClock(SourceTime(0))
        var playing = true
        val following = launch(frames) { clock.follow(playing = { playing }, readPosition = { SourceTime(1_234_567) }) }

        frames.next()
        assertEquals(SourceTime(1_234_567), clock.position)
        assertEquals(SourceTime(1_200_000), clock.semanticPosition)

        playing = false
        frames.next()
        frames.close()
        following.join()
        assertEquals(SourceTime(1_234_567), clock.semanticPosition)
    }

    private class Frames : MonotonicFrameClock {
        private val frames = Channel<Long>(Channel.UNLIMITED)
        private var count = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(frames.receive())

        suspend fun next() {
            frames.send(++count)
            yield()
        }

        fun close() = frames.close()
    }
}
