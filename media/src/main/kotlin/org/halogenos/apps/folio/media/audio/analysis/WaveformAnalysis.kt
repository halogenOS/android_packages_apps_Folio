// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.microseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.RmsBuilder
import org.halogenos.apps.folio.dsp.audio.WaveformBuilder
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.graph.blockFrames
import org.halogenos.apps.folio.media.audio.source.DecodedAudioOutput

sealed interface AudioAnalysisState {
    data object Loading : AudioAnalysisState

    data class Ready(val analysis: SourceAnalysis) : AudioAnalysisState

    data class Failed(val failure: Exception) : AudioAnalysisState
}

class WaveformAnalysis(private val cache: AnalysisCache) {
    private val decoding = Mutex()

    suspend fun analyze(
        source: SourceIdentity,
        duration: MediaDuration,
        progress: (Float) -> Unit = {},
        decode: suspend (DecodedAudioOutput) -> Unit,
    ): AudioAnalysisState = withContext(Dispatchers.IO) {
        decoding.withLock {
            try {
                AudioAnalysisState.Ready(cached(source) ?: decoded(source, duration, progress, decode))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AudioAnalysisState.Failed(failure)
            }
        }
    }

    private fun cached(source: SourceIdentity): SourceAnalysis? {
        val peaks = foundValue(cache.readDecoded(AnalysisEntry(source, AnalysisKind.WAVEFORM), StoredPeaks::decode))
            ?: return null
        val rms = foundValue(cache.readDecoded(AnalysisEntry(source, AnalysisKind.RMS), StoredRms::decode))
            ?: return null
        return SourceAnalysis(peaks, rms)
    }

    private suspend fun decoded(
        source: SourceIdentity,
        duration: MediaDuration,
        progress: (Float) -> Unit,
        decode: suspend (DecodedAudioOutput) -> Unit,
    ): SourceAnalysis {
        val analysis = AnalysisOutput(duration, progress).use { output ->
            decode(output)
            output.build()
        }
        cache.write(AnalysisEntry(source, AnalysisKind.WAVEFORM), StoredPeaks.encode(analysis.peaks))
        cache.write(AnalysisEntry(source, AnalysisKind.RMS), StoredRms.encode(analysis.rms))
        progress(1f)
        return analysis
    }

    private class Builders(val format: DecodedPcmFormat) : AutoCloseable {
        val waveform = WaveformBuilder(format.pcm.rate, format.pcm.channels)
        val rms = RmsBuilder(format.pcm.rate, format.pcm.channels)
        val block = FloatPcm(format.pcm.channels, format.pcm.rate.blockFrames)

        override fun close() {
            try {
                waveform.close()
            } finally {
                rms.close()
            }
        }
    }

    private class AnalysisOutput(private val duration: MediaDuration, private val progress: (Float) -> Unit) :
        DecodedAudioOutput, AutoCloseable {
        private var builders: Builders? = null

        override fun open(format: DecodedPcmFormat) {
            val current = builders
            if (current == null) {
                builders = Builders(format)
            } else {
                check(current.format == format) { "The audio format changed while decoding" }
            }
        }

        override suspend fun append(buffer: ByteBuffer, window: SourceWindow) {
            val builders = checkNotNull(builders) { "Decoded audio arrived before its format" }
            val rate = builders.format.pcm.rate
            var done = 0
            while (done < window.frames) {
                val count = minOf(builders.block.capacity, window.frames - done)
                val offset = window.offset + done * builders.format.bytesPerFrame
                builders.format.read(buffer, offset, count, builders.block)
                val start = (window.timeUs + rate.framesToUs(done.toLong())).coerceAtLeast(0).microseconds
                builders.waveform.append(builders.block, start)
                builders.rms.append(builders.block, start)
                done += count
            }
            val reached = window.timeUs + rate.framesToUs(window.frames.toLong())
            progress((reached.toDouble() / duration.us).toFloat().coerceIn(0f, 1f))
        }

        fun build(): SourceAnalysis {
            val builders = checkNotNull(builders) { "The audio track decoded to no PCM" }
            return SourceAnalysis(builders.waveform.peaks(duration), builders.rms.covering(duration))
        }

        override fun close() {
            builders?.close()
        }
    }
}
