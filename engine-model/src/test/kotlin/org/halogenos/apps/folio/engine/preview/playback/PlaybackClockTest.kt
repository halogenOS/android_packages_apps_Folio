// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClockTest {
    private val clock = SteppedClock(MonotonicTime(5.seconds.inWholeNanoseconds))
    private val audio = Audio()

    private fun pass(ms: Long) = clock.pass(ms.milliseconds)

    private fun at(ms: Long) = START + MediaDuration.ofMilliseconds(ms)

    @Test
    fun `without audio the clock runs on the system clock from its first reading`() {
        val playback = playback(waitsForAudio = false)
        pass(ms = 30)
        assertEquals(START, playback.read())
        pass(ms = 40)
        assertEquals(at(40), playback.read())
    }

    @Test
    fun `the clock holds until audio is heard and then follows what is heard`() {
        val playback = playback()
        playback.follow(audio)
        pass(ms = 150)
        assertEquals(START, playback.read())
        audio.latest = HeardPosition(at(20), clock.time + (-5).milliseconds)
        assertEquals(at(25), playback.read())
        pass(ms = 10)
        assertEquals(at(35), playback.read())
    }

    @Test
    fun `audio not heard within the limit leaves the clock on the system clock until audio catches up`() {
        val playback = playback()
        playback.follow(audio)
        pass(ms = 199)
        assertEquals(START, playback.read())
        pass(ms = 1)
        assertEquals(at(1), playback.read())
        pass(ms = 50)
        assertEquals(at(51), playback.read())
        audio.latest = HeardPosition(at(10), clock.time)
        assertEquals(at(51), playback.read())
        pass(ms = 30)
        audio.latest = HeardPosition(at(60), clock.time)
        assertEquals(at(60), playback.read())
    }

    @Test
    fun `an underrun holds the clock until the output plays on`() {
        val playback = following()
        pass(ms = 20)
        audio.underruns = 1
        assertEquals(START, playback.read())
        pass(ms = 100)
        assertEquals(START, playback.read())
        audio.latest = HeardPosition(at(5), clock.time)
        assertEquals(at(5), playback.read())
        pass(ms = 10)
        assertEquals(at(15), playback.read())
    }

    @Test
    fun `an underrun never moves the clock backwards`() {
        val playback = following()
        pass(ms = 30)
        assertEquals(at(30), playback.read())
        audio.underruns = 1
        audio.latest = HeardPosition(at(10), clock.time)
        assertEquals(at(30), playback.read())
    }

    @Test
    fun `the clock never runs past the written audio`() {
        val playback = following()
        audio.written = at(25)
        pass(ms = 40)
        assertEquals(at(25), playback.read())
    }

    @Test
    fun `the output running dry after the last audio was written does not hold the clock`() {
        val playback = following()
        audio.written = at(30)
        audio.complete = true
        pass(ms = 10)
        audio.underruns = 1
        pass(ms = 30)
        assertEquals(at(30), playback.read())
    }

    @Test
    fun `a heard time that does not move within the limit leaves the clock on the system clock`() {
        val playback = following()
        audio.written = at(150)
        pass(ms = 199)
        assertEquals(at(150), playback.read())
        pass(ms = 1)
        assertEquals(at(151), playback.read())
        pass(ms = 100)
        assertEquals(at(251), playback.read())
    }

    @Test
    fun `dropped audio leaves the clock on the system clock from the time reached`() {
        val playback = following()
        pass(ms = 10)
        assertEquals(at(10), playback.read())
        playback.dropAudio()
        pass(ms = 10)
        assertEquals(at(20), playback.read())
    }

    private fun playback(waitsForAudio: Boolean = true) = PlaybackClock(START, clock, waitsForAudio)

    private fun following(): PlaybackClock = playback().also {
        it.follow(audio)
        audio.latest = HeardPosition(START, clock.time)
        assertEquals(START, it.read())
    }

    private class Audio : HeardAudio {
        var latest: HeardPosition? = null
        override var underruns = 0
        override var written = ResultTime(Long.MAX_VALUE)
        override var complete = false

        override fun heard() = latest
    }

    private companion object {
        val START = ResultTime(2_000_000)
    }
}
