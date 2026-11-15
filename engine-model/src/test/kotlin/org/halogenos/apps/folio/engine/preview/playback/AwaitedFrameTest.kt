// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AwaitedFrameTest {
    private val frames = PendingFrames()

    private fun awaited(marker: MonotonicTime, current: () -> Boolean = { true }) =
        AwaitedFrame(marker, current, awaitCommit = false).also(frames::offer)

    @Test
    fun `a frame of the latest request is taken once its buffer is latched`() = withRequest { _, current ->
        val frame = awaited(TARGET, current)
        assertSame(frame, frames.take(TARGET))
    }

    @Test
    fun `a frame is not taken while another buffer is latched`() = withRequest { _, current ->
        awaited(TARGET, current)
        assertNull(frames.take(KEYFRAME))
    }

    @Test
    fun `a frame of a request replaced before the draw is never taken`() = withRequest { queue, current ->
        awaited(TARGET, current)
        queue.request(SourceTime(20))
        assertNull(frames.take(TARGET))
        assertNull(frames.take(null))
    }

    @Test
    fun `a latched marker takes only its own frame and supersedes the earlier ones`() = runBlocking {
        val first = awaited(TARGET)
        val second = awaited(AFTER_TARGET)
        assertSame(second, frames.take(AFTER_TARGET))
        assertEquals(FrameWait.SUPERSEDED, first.awaitShown({ awaitCancellation() }, { awaitCancellation() }))
        assertFalse(frames.pending)
    }

    @Test
    fun `a surface update without a marker shows only the newest frame`() = runBlocking {
        val first = awaited(TARGET)
        val second = awaited(AFTER_TARGET)
        assertSame(second, frames.take(null))
        assertEquals(FrameWait.SUPERSEDED, first.awaitShown({ awaitCancellation() }, { awaitCancellation() }))
        assertFalse(frames.pending)
    }

    @Test
    fun `a shown frame reports itself shown`() = runBlocking {
        val frame = awaited(TARGET)
        frames.take(TARGET)?.markShown()
        assertEquals(FrameWait.SHOWN, frame.awaitShown({ awaitCancellation() }, { awaitCancellation() }))
    }

    private fun withRequest(block: (InspectionQueue, () -> Boolean) -> Unit) = runBlocking {
        val queue = InspectionQueue(this, SourceTime.START) { true }
        val request = queue.request(SourceTime(10))
        block(queue) { queue.isCurrent(request) }
    }

    private companion object {
        val KEYFRAME = MonotonicTime(1_000)
        val TARGET = MonotonicTime(1_001)
        val AFTER_TARGET = MonotonicTime(1_002)
    }
}
