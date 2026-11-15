// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.container.matroska.MatroskaOpusClock
import org.halogenos.apps.folio.media.container.matroska.MatroskaOpusEnd
import org.halogenos.apps.folio.media.container.matroska.OpusPacket

class MatroskaOpusPacketTimes(timestampScaleNs: Long) : PacketTimes {
    private val clock = MatroskaOpusClock(timestampScaleNs)

    override fun timeUsOf(containerTimeUs: Long, packet: ByteBuffer): Long =
        clock.packet(containerTimeUs, OpusPacket.frames(packet))
}

fun MatroskaOpusEnd.containerFacts(): AudioContainerFacts = AudioContainerFacts(
    presentationEnd = SourceTime(presentationEndUs),
    trimmedDelay = TrimmedCodecDelay(codecDelayNs.nanoseconds, MatroskaOpusPacketTimes(timestampScaleNs)),
)
