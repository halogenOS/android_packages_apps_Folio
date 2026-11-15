// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.durationOfTicks
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.dsp.audio.SampleRate

data class PcmFormat(val rate: SampleRate, val channels: ChannelCount, val channelMask: Int? = null) {
    fun timeOf(frame: FrameCount): ResultTime =
        ResultTime(durationOfTicks(frame.value, rate.hertz.toLong()).inWholeMicroseconds)

    fun frameNearest(time: ResultTime): FrameCount =
        FrameCount(time.sinceStart.duration.ticksAt(rate.hertz.toLong(), TickRounding.NEAREST))
}

class ResultPcm(val start: FrameCount, val channels: ChannelCount, val samples: FloatArray) {
    init {
        require(samples.size % channels.value == 0) { "Result PCM holds whole frames of ${channels.value} channels" }
    }

    val frames: Int get() = samples.size / channels.value

    val end: FrameCount get() = FrameCount(start.value + frames)
}
