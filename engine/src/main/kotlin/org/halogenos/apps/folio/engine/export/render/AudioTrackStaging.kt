// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.media.MediaFormat
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.engine.audio.ResultAudio
import org.halogenos.apps.folio.engine.audio.ResultAudioOutput
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.aac.AacAudioEncoder
import org.halogenos.apps.folio.media.container.MuxedTrack
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.decode.CodecBudget

internal class AacRates(val source: BitRate?, val requested: BitRate?)

internal class AudioTrackStaging(
    private val audio: ResultAudio,
    private val timeline: ResultTimeline,
    private val graph: AudioGraphSpec,
    private val rates: AacRates,
    private val codecs: CodecBudget,
    private val metadata: MediaFormat?,
    private val spool: PacketSpool,
    private val written: ExportStageSpan,
) {
    suspend fun stage(): StagedTrack.Audio = EncodingOutput().use { output ->
        audio.render(timeline, graph, ResultTime.START, output)
        written.finish()
        output.finish()
    }

    private inner class EncodingOutput : ResultAudioOutput, AutoCloseable {
        private var format: PcmFormat? = null
        private var encoder: AacAudioEncoder? = null

        override fun open(format: PcmFormat) {
            this.format = format
        }

        override suspend fun write(pcm: ResultPcm) {
            val opened = checkNotNull(format) { "The result audio writes after it opened" }
            pcm.clippedAt(opened.frameNearest(timeline.end))?.let { encoder(opened).append(it) }
            written.reach(opened.timeOf(pcm.end).us)
        }

        suspend fun finish(): StagedTrack.Audio {
            val running = checkNotNull(encoder) { "The result audio wrote PCM" }
            val encoded = running.finish()
            val muxed = MuxedTrack.Audio(
                spool,
                format = encoded.format,
                metadata = metadata ?: encoded.format,
                end = encoded.presentedDuration,
                clock = encoded.clock,
            )
            return StagedTrack.Audio(muxed, running.encoderName)
        }

        override fun close() {
            encoder?.close()
        }

        private suspend fun encoder(format: PcmFormat): AacAudioEncoder = encoder
            ?: AacAudioEncoder.open(format, rates.source, rates.requested, codecs) { packet ->
                spool.append(packet.data, packet.timeUs, keyframe = true)
            }.also { encoder = it }
    }
}

private fun ResultPcm.clippedAt(end: FrameCount): ResultPcm? {
    val kept = minOf(frames.toLong(), end.value - start.value)
    return when {
        kept <= 0 -> null
        kept == frames.toLong() -> this
        else -> ResultPcm(start, channels, samples.copyOf(Math.multiplyExact(Math.toIntExact(kept), channels.value)))
    }
}
