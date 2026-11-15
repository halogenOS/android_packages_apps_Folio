// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.media.MediaFormat
import org.halogenos.apps.folio.core.video.ResultTime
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

internal class AacRates(val source: BitRate?, val requested: BitRate?)

internal class AudioTrackStaging(
    private val audio: ResultAudio,
    private val timeline: ResultTimeline,
    private val graph: AudioGraphSpec,
    private val rates: AacRates,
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
            encoder(opened).append(pcm)
            written.reach(opened.timeOf(pcm.end).us)
        }

        suspend fun finish(): StagedTrack.Audio {
            val running = checkNotNull(encoder) { "The result audio wrote PCM" }
            val encoded = running.finish(timeline.duration)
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
            ?: AacAudioEncoder.open(format, rates.source, rates.requested) { packet ->
                spool.append(packet.data, packet.timeUs, keyframe = true)
            }.also { encoder = it }
    }
}
