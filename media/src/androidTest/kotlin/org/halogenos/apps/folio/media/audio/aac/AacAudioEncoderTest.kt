// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.DelayedCopy
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.encoderDelayFrames
import org.halogenos.apps.folio.media.audio.findDelayedCopy
import org.halogenos.apps.folio.media.audio.joined
import org.halogenos.apps.folio.media.audio.readMono
import org.halogenos.apps.folio.media.audio.source.AudioDecodeOutcome
import org.halogenos.apps.folio.media.audio.source.DecodedAudioOutput
import org.halogenos.apps.folio.media.audio.source.SourceAudioDecoder
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.container.MuxedTrack
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.container.TrackMuxer
import org.halogenos.apps.folio.media.container.mp4.MuxerClock
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.targetContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AacAudioEncoderTest {
    private val stereo = PcmFormat(SampleRate(48_000), ChannelCount(2))
    private val codecs = CodecBudget()
    private val presentedFrames = 100_000L
    private val presented = stereo.timeOf(FrameCount(presentedFrames)).sinceStart
    private val tickFrames = stereo.frameNearest(ResultTime(MuxerClock.MOVIE_TICK_US)).value
    private val pulseSearchFrames = AacSampleClock.SAMPLES_PER_PACKET.toInt()
    private val firstPulse = PULSE_HALF_WIDTH
    private val lastPulse = presentedFrames.toInt() - 1 - tickFrames.toInt() - PULSE_HALF_WIDTH
    private val rising = AacPrimingProbe.signal()
    private val falling = rising.reversedArray()
    private val risingStart = 3_001
    private val fallingStart = lastPulse - pulseSearchFrames - PULSE_HALF_WIDTH - falling.size
    private val input = FloatArray(presentedFrames.toInt()).also { input ->
        val pulse = bandLimitedPulse()
        pulse.copyInto(input, firstPulse - PULSE_HALF_WIDTH)
        rising.copyInto(input, risingStart)
        falling.copyInto(input, fallingStart)
        pulse.copyInto(input, lastPulse - PULSE_HALF_WIDTH)
    }

    @Test
    fun everyInputSampleIsPlayedFromTheMuxedResultAtItsInputTime() = runBlocking {
        val spoolFile = File.createTempFile("aac", ".packets", targetContext.cacheDir)
        val result = File.createTempFile("aac", ".mp4", targetContext.cacheDir)
        try {
            PacketSpool(spoolFile).use { spool ->
                val (name, encoded) = encode { spool.append(it.data, it.timeUs, keyframe = true) }
                val track = MuxedTrack.Audio(
                    spool,
                    format = encoded.format,
                    metadata = encoded.format,
                    end = encoded.presentedDuration,
                    clock = encoded.clock,
                )
                TrackMuxer.assemble(listOf(track), result, Rotation.DEGREES_0, StageProgress {})

                val read = readFileTracks(targetContext, Uri.fromFile(result), listOf(0)).single()
                assertEquals(name, encoded.clock.primingSamples, read.format.encoderDelayFrames)
                assertEquals(name, spool.packets.size, read.samples.times.size)
                val declared = read.format.getLong(MediaFormat.KEY_DURATION)
                assertTrue("$name declares $declared us", abs(declared - presented.us) <= MuxerClock.MOVIE_TICK_US)

                val played = play(result, read.format)
                assertPulsePlayedAt(name, played, firstPulse)
                assertPulsePlayedAt(name, played, lastPulse)
                assertPlayedAt(name, rising, played, risingStart)
                assertPlayedAt(name, falling, played, fallingStart)
                assertTrue("$name plays ${played.size} frames", abs(played.size - presentedFrames) <= tickFrames)
            }
        } finally {
            spoolFile.delete()
            result.delete()
        }
    }

    private fun assertPulsePlayedAt(name: String, played: FloatArray, center: Int) {
        val searched = maxOf(0, center - pulseSearchFrames)..minOf(played.lastIndex, center + pulseSearchFrames)
        val loudest = searched.maxBy { abs(played[it]) }
        assertEquals("$name plays the pulse of input frame $center at frame $loudest", center, loudest)
    }

    private fun assertPlayedAt(name: String, marker: FloatArray, played: FloatArray, start: Int) {
        val found = findDelayedCopy(marker, played)
        assertTrue("$name plays $found", found is DelayedCopy.Found)
        assertEquals(name, start.toLong(), (found as DelayedCopy.Found).copy.lag)
    }

    private data class EncoderRun(val name: String, val encoded: EncodedAac)

    private suspend fun encode(sink: AacPacketSink): EncoderRun =
        AacAudioEncoder.open(stereo, source = null, requested = null, codecs, sink).use { encoder ->
            var start = 0
            while (start < input.size) {
                val frames = minOf(CHUNK_FRAMES, input.size - start)
                encoder.append(stereoOf(start, frames))
                start += frames
            }
            EncoderRun(encoder.encoderName, encoder.finish())
        }

    private fun stereoOf(start: Int, frames: Int): ResultPcm {
        val channels = stereo.channels.value
        val samples = FloatArray(frames * channels) { input[start + it / channels] }
        return ResultPcm(FrameCount(start.toLong()), stereo.channels, samples)
    }

    private suspend fun play(result: File, format: MediaFormat): FloatArray {
        val track = SourceAudioTrack(0, format, maxSampleSize = null, presentationEnd = null, trimmedDelay = null)
        val output = PlayedMono()
        val uri = Uri.fromFile(result)
        val decoder = SourceAudioDecoder(targetContext, uri, track, codecs, CodecPriority.EXPORT)
        assertTrue(decoder.decode(output) is AudioDecodeOutcome.Decoded)
        return output.blocks.joined()
    }

    private class PlayedMono : DecodedAudioOutput {
        private var format: DecodedPcmFormat? = null
        val blocks = mutableListOf<FloatArray>()

        override fun open(format: DecodedPcmFormat) {
            this.format = format
        }

        override suspend fun append(buffer: ByteBuffer, window: SourceWindow) {
            val opened = checkNotNull(format) { "The decoder opened its output before it appended" }
            blocks += opened.readMono(buffer, window.offset, window.frames)
        }
    }

    private companion object {
        const val CHUNK_FRAMES = 4_096
        const val PULSE_HALF_WIDTH = 32
        const val PULSE_LEVEL = 0.8
        const val PULSE_BAND_SHARE_OF_SAMPLE_RATE = 0.25

        fun bandLimitedPulse(): FloatArray = FloatArray(2 * PULSE_HALF_WIDTH + 1) { index ->
            val offset = index - PULSE_HALF_WIDTH
            val phase = PI * 2 * PULSE_BAND_SHARE_OF_SAMPLE_RATE * offset
            val sinc = if (offset == 0) 1.0 else sin(phase) / phase
            val window = cos(PI * offset / (2 * (PULSE_HALF_WIDTH + 1))).pow(2)
            (PULSE_LEVEL * sinc * window).toFloat()
        }
    }
}
