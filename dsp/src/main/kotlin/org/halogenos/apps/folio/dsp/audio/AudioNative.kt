// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.nio.ByteBuffer
import org.halogenos.apps.folio.dsp.NativeLibrary

internal object AudioNative {
    init {
        NativeLibrary.load()
    }

    @JvmStatic
    external fun createResampler(inputRate: Int, outputRate: Int, channels: Int, startFrame: Long): Long

    @JvmStatic
    external fun createSpeedChange(
        playedPercent: Int,
        normalPercent: Int,
        channels: Int,
        startFrame: Long,
        outputFrames: Long,
    ): Long

    @JvmStatic
    external fun createPitchKeepingStretch(
        sampleRate: Int,
        playedPercent: Int,
        normalPercent: Int,
        channels: Int,
        outputFrames: Long,
    ): Long

    @JvmStatic
    external fun pushStage(handle: Long, samples: ByteBuffer, frames: Int): Int

    @JvmStatic
    external fun endStage(handle: Long): Int

    @JvmStatic
    external fun pullStage(handle: Long, samples: ByteBuffer): Int

    @JvmStatic
    external fun releaseStage(handle: Long)

    @JvmStatic
    external fun createMixer(lanes: Int, originalLane: Int, sampleRate: Int, channels: Int): Long

    @JvmStatic
    external fun duckLane(handle: Long, lane: Int, strengthPerMille: Int): Int

    @JvmStatic
    external fun stopDucking(handle: Long, lane: Int): Int

    @JvmStatic
    external fun pushLane(handle: Long, lane: Int, samples: ByteBuffer, frames: Int): Int

    @JvmStatic
    external fun endLane(handle: Long, lane: Int): Int

    @JvmStatic
    external fun endMixer(handle: Long): Int

    @JvmStatic
    external fun pullMixer(handle: Long, samples: ByteBuffer): Int

    @JvmStatic
    external fun releaseMixer(handle: Long)

    @JvmStatic
    external fun createChannelMap(inputs: ByteBuffer, outputs: ByteBuffer): Long

    @JvmStatic
    external fun mapChannels(handle: Long, input: ByteBuffer, output: ByteBuffer, frames: Int): Int

    @JvmStatic
    external fun releaseChannelMap(handle: Long)

    @JvmStatic
    external fun createLoudnessMeter(sampleRate: Int, speakers: ByteBuffer): Long

    @JvmStatic
    external fun appendLoudness(handle: Long, samples: ByteBuffer, frames: Int): Int

    @JvmStatic
    external fun integratedLoudness(handle: Long, lufs: ByteBuffer): Int

    @JvmStatic
    external fun samplePeak(handle: Long, peak: ByteBuffer): Int

    @JvmStatic
    external fun releaseLoudnessMeter(handle: Long)

    @JvmStatic
    external fun createWaveform(sampleRate: Int, channels: Int, windowUs: Long): Long

    @JvmStatic
    external fun appendWaveform(handle: Long, samples: ByteBuffer, frames: Int, startUs: Long): Int

    @JvmStatic
    external fun readWaveform(handle: Long, firstWindow: Int, peaks: ByteBuffer): Int

    @JvmStatic
    external fun releaseWaveform(handle: Long)

    @JvmStatic
    external fun createRms(sampleRate: Int, channels: Int, windowUs: Long): Long

    @JvmStatic
    external fun appendRms(handle: Long, samples: ByteBuffer, frames: Int, startUs: Long): Int

    @JvmStatic
    external fun readRms(handle: Long, firstWindow: Int, means: ByteBuffer): Int

    @JvmStatic
    external fun releaseRms(handle: Long)
}
