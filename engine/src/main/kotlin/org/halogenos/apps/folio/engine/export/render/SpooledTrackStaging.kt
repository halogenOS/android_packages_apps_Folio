// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.media.MediaFormat
import java.nio.ByteBuffer
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.encode.EncodedSample
import org.halogenos.apps.folio.media.encode.EncodedSampleSink
import org.halogenos.apps.folio.media.encode.TrackStaging

internal class SpooledTrackStaging(private val spool: PacketSpool) : TrackStaging, EncodedSampleSink {
    private class PartialFrame(val data: ByteBuffer, val keyframe: Boolean)

    private var partial: PartialFrame? = null

    override fun startOver(): EncodedSampleSink {
        spool.discard()
        partial = null
        return this
    }

    override fun started(format: MediaFormat) = Unit

    override fun write(sample: EncodedSample) {
        val earlier = partial
        val data = if (earlier == null) sample.data else earlier.data.joinedWith(sample.data)
        val keyframe = sample.keyframe || earlier?.keyframe == true
        if (sample.partial) {
            partial = PartialFrame(if (earlier == null) data.copied() else data, keyframe)
        } else {
            partial = null
            spool.append(data, sample.time.us, keyframe)
        }
    }

    private fun ByteBuffer.joinedWith(next: ByteBuffer): ByteBuffer =
        ByteBuffer.allocate(remaining() + next.remaining()).put(duplicate()).put(next.duplicate()).apply { flip() }

    private fun ByteBuffer.copied(): ByteBuffer = ByteBuffer.allocate(remaining()).put(duplicate()).apply { flip() }
}
