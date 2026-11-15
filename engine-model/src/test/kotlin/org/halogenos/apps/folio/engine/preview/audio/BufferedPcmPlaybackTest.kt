// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.engine.preview.playback.HeardPosition
import org.halogenos.apps.folio.engine.preview.playback.PlaybackClock
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferedPcmPlaybackTest {
    private val mono = ChannelCount(1)
    private val format = PcmFormat(SampleRate(1_000), mono)
    private val clock = PlaybackClock(ResultTime.START, { MonotonicTime(0) }, waitsForAudio = true)

    private fun playback(sink: Sink) = BufferedPcmPlayback(sink, format, first = FrameCount(100), clock)

    private fun block(start: Long, frames: Int) = ResultPcm(FrameCount(start), mono, FloatArray(frames) { 1f })

    @Test
    fun `contiguous blocks start the output once its buffer is full`() = runBlocking {
        val sink = Sink(bufferFrames = 4)
        val playback = playback(sink)

        playback.write(block(start = 100, frames = 2))
        assertFalse(sink.playing)
        assertEquals(ResultTime(102_000), playback.written)

        playback.write(block(start = 102, frames = 2))
        assertTrue(sink.playing)
        sink.heard = SinkPosition(FrameCount(1), MonotonicTime(5_000))
        assertEquals(HeardPosition(ResultTime(101_000), MonotonicTime(5_000)), playback.heard())

        playback.finish()
        assertTrue(playback.complete)
        assertEquals(1, sink.plays)
    }

    @Test
    fun `frames before the start of the play are left out`() = runBlocking {
        val sink = Sink(bufferFrames = 100)
        val playback = playback(sink)

        playback.write(block(start = 0, frames = 150))

        assertEquals(50, sink.writtenFrames)
        assertEquals(ResultTime(150_000), playback.written)
    }

    @Test
    fun `finishing starts an output whose buffer the result never filled`() = runBlocking {
        val sink = Sink(bufferFrames = 100)
        val playback = playback(sink)
        playback.write(block(start = 100, frames = 10))
        assertFalse(sink.playing)
        playback.finish()
        assertTrue(sink.playing)
    }

    @Test
    fun `a gap in the result PCM is refused`() {
        val playback = playback(Sink(bufferFrames = 100))
        runBlocking { playback.write(block(start = 100, frames = 10)) }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { playback.write(block(start = 120, frames = 10)) }
        }
    }

    private class Sink(bufferFrames: Long) : PcmSink {
        override val bufferFrames = FrameCount(bufferFrames)
        override val underruns = 0
        var writtenFrames = 0
        var playing = false
        var plays = 0
        var heard: SinkPosition? = null

        override fun write(samples: FloatArray, from: Int, until: Int) {
            writtenFrames += until - from
        }

        override fun play() {
            playing = true
            plays++
        }

        override fun pause() = Unit

        override fun heard(): SinkPosition? = heard

        override fun duck(ducked: Boolean) = Unit

        override fun close() = Unit
    }
}
