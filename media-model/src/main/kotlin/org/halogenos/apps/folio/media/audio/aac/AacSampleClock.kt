// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.container.mp4.AudioPacketClock

object AacSampleClock {
    const val SAMPLES_PER_PACKET = 1_024L

    fun packetClock(rate: SampleRate, primingSamples: Long) = AudioPacketClock(rate, SAMPLES_PER_PACKET, primingSamples)
}
