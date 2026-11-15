// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.nio.ByteBuffer
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.dsp.audio.ChannelLayout
import org.halogenos.apps.folio.dsp.audio.FloatPcm
import org.halogenos.apps.folio.dsp.audio.LoudnessMeter
import org.halogenos.apps.folio.dsp.audio.LoudnessReading
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.androidChannelMask
import org.halogenos.apps.folio.media.audio.graph.blockFrames

class LoudnessAnalysis(private val cache: AnalysisCache) {
    suspend fun measure(
        source: SourceIdentity,
        timeline: ResultTimeline,
        graph: AudioGraphSpec,
        render: suspend (LoudnessMeasurement) -> Unit,
    ): Loudness.Measured {
        val key = LoudnessKey.of(timeline, graph)
        val entry = AnalysisEntry(source, AnalysisKind.LOUDNESS, key.digest)
        val gain = foundValue(withContext(Dispatchers.IO) { cache.readDecoded(entry, ::decodeGain) })
            ?: measured(render).also { withContext(Dispatchers.IO) { cache.write(entry, encodeGain(it)) } }
        return Loudness.Measured(gain)
    }

    private suspend fun measured(render: suspend (LoudnessMeasurement) -> Unit): Decibels =
        LoudnessMeasurement().use { measurement ->
            render(measurement)
            measurement.normalizingGain()
        }

    private companion object {

        fun encodeGain(gain: Decibels): ByteArray = ByteBuffer.allocate(Int.SIZE_BYTES).putInt(gain.milli).array()

        fun decodeGain(bytes: ByteArray): Decibels {
            if (bytes.size != Int.SIZE_BYTES) throw CorruptAnalysis(AnalysisKind.LOUDNESS)
            return Decibels(ByteBuffer.wrap(bytes).getInt())
        }
    }
}

class LoudnessMeasurement internal constructor() : AutoCloseable {
    private var meter: LoudnessMeter? = null
    private var block: FloatPcm? = null

    fun open(format: PcmFormat) {
        check(meter == null) { "A loudness measurement reads one format" }
        meter = LoudnessMeter(format.rate, ChannelLayout.of(format.channels, format.androidChannelMask))
        block = FloatPcm(format.channels, format.rate.blockFrames)
    }

    fun append(pcm: ResultPcm) {
        val meter = checkNotNull(meter) { "Result PCM arrived before its format" }
        val block = checkNotNull(block)
        val channels = pcm.channels.value
        var frame = 0
        while (frame < pcm.frames) {
            val count = minOf(block.capacity, pcm.frames - frame)
            block.samples.duplicate().put(pcm.samples, frame * channels, count * channels)
            block.frames = count
            meter.append(block)
            frame += count
        }
    }

    internal fun normalizingGain(): Decibels =
        when (val reading = checkNotNull(meter) { "The result had no audio format" }.measure()) {
            LoudnessReading.Silent -> Decibels(0)
            is LoudnessReading.Measured -> gainTowardsTarget(reading)
        }

    override fun close() {
        meter?.close()
    }

    private fun gainTowardsTarget(reading: LoudnessReading.Measured): Decibels {
        val target = AudioProcessorSpec.Normalize.TARGET_LOUDNESS.milli / MILLI
        val requested = ((target - reading.integratedLufs) * MILLI).roundToInt()
        if (reading.samplePeak == 0f) return Decibels(requested)
        val headroom = SAMPLE_PEAK_CEILING.milli / MILLI - AMPLITUDE_DECIBELS * log10(reading.samplePeak.toDouble())
        return Decibels(minOf(requested, floor(headroom * MILLI).toInt()))
    }

    private companion object {
        const val MILLI = 1_000.0
        const val AMPLITUDE_DECIBELS = 20.0
        val SAMPLE_PEAK_CEILING = Decibels.of(-1)
    }
}
