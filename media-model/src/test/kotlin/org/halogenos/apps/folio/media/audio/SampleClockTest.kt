// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertEquals
import org.junit.Test

class SampleClockTest {
    private val rate = SampleRate(48_000)

    @Test
    fun `the end of the presentation cuts PCM on the absolute source clock`() {
        assertEquals(256, rate.framesBefore(SourceTime(6_000_000), timeUs = 5_994_666, frames = 1_024))
        assertEquals(0, rate.framesBefore(SourceTime(6_000_000), timeUs = 6_016_000, frames = 1_024))
        assertEquals(480, rate.framesBefore(SourceTime(110_000), timeUs = 100_000, frames = 1_024))
        assertEquals(1_024, rate.framesBefore(end = null, timeUs = 5_994_666, frames = 1_024))
    }

    @Test
    fun `the first frame at a time rounds up and the nearest frame rounds half up`() {
        assertEquals(0L, rate.firstFrameAt(-5))
        assertEquals(1L, rate.firstFrameAt(1))
        assertEquals(48L, rate.firstFrameAt(1_000))
        assertEquals(0L, rate.nearestFrame(10))
        assertEquals(1L, rate.nearestFrame(11))
        assertEquals(1_000_000L, rate.framesToUs(48_000))
    }

    @Test
    fun `microsecond rounding does not add samples between decoded buffers`() {
        assertEquals(1_024L, rate.nearestFrame(21_333))
        assertEquals(1_024L, rate.firstFrameAt(21_333))
        assertEquals(1_025L, rate.firstFrameAt(21_334))
        assertEquals(0L, rate.firstFrameAt(-21_333))
    }

    @Test
    fun `long audio clocks avoid intermediate multiplication overflow`() {
        val seconds = 60L * 60 * 24 * 365 * 10
        val high = SampleRate(192_000)
        val frames = seconds * high.hertz

        assertEquals(MediaDuration.ofSeconds(seconds).us, high.framesToUs(frames))
        assertEquals(frames, high.firstFrameAt(MediaDuration.ofSeconds(seconds).us))
    }
}
