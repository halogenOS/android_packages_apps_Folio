// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.edit.video.Rate

class AudioStage private constructor(val channels: ChannelCount, created: Long) : AutoCloseable {
    private val handle = NativeHandle(created, AudioNative::releaseStage)

    fun process(input: FloatPcm, output: FloatPcm, consume: (FloatPcm) -> Unit) {
        require(input.channels == channels) {
            "The stage takes ${channels.value} channels, got ${input.channels.value}"
        }
        handle.withObject { AudioNative.pushStage(it, input.bytes, input.frames) }.checkNativeSuccess()
        drain(output, consume)
    }

    fun finish(output: FloatPcm, consume: (FloatPcm) -> Unit) {
        handle.withObject { AudioNative.endStage(it) }.checkNativeSuccess()
        drain(output, consume)
    }

    override fun close() = handle.close()

    private fun drain(output: FloatPcm, consume: (FloatPcm) -> Unit) {
        require(output.channels == channels) {
            "The stage writes ${channels.value} channels, got ${output.channels.value}"
        }
        output.fillRepeatedly({ buffer -> handle.withObject { AudioNative.pullStage(it, buffer) } }, consume)
    }

    companion object {
        fun resampler(
            from: SampleRate,
            to: SampleRate,
            channels: ChannelCount,
            startFrame: FrameCount = FrameCount.ZERO,
        ): AudioStage =
            AudioStage(
                channels,
                AudioNative.createResampler(
                    inputRate = from.hertz,
                    outputRate = to.hertz,
                    channels = channels.value,
                    startFrame = startFrame.value,
                ),
            )

        fun speedChange(
            rate: Rate,
            channels: ChannelCount,
            outputFrames: FrameCount,
            startFrame: FrameCount = FrameCount.ZERO,
        ): AudioStage =
            AudioStage(
                channels,
                AudioNative.createSpeedChange(
                    playedPercent = rate.percent,
                    normalPercent = Rate.NORMAL.percent,
                    channels = channels.value,
                    startFrame = startFrame.value,
                    outputFrames = outputFrames.value,
                ),
            )

        fun pitchKeepingStretch(
            sampleRate: SampleRate,
            rate: Rate,
            channels: ChannelCount,
            outputFrames: FrameCount,
        ): AudioStage =
            AudioStage(
                channels,
                AudioNative.createPitchKeepingStretch(
                    sampleRate = sampleRate.hertz,
                    playedPercent = rate.percent,
                    normalPercent = Rate.NORMAL.percent,
                    channels = channels.value,
                    outputFrames = outputFrames.value,
                ),
            )
    }
}
