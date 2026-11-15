// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.dsp.NativeFailure
import org.halogenos.apps.folio.dsp.checkNativeSuccess

sealed interface LoudnessReading {
    data object Silent : LoudnessReading

    data class Measured(val integratedLufs: Double, val samplePeak: Float) : LoudnessReading
}

class LoudnessMeter(sampleRate: SampleRate, private val layout: ChannelLayout) : AutoCloseable {
    private val result = ByteBuffer.allocateDirect(Double.SIZE_BYTES).order(ByteOrder.nativeOrder())
    private val handle = NativeHandle(
        AudioNative.createLoudnessMeter(sampleRate.hertz, layout.nativeSpeakers()),
        AudioNative::releaseLoudnessMeter,
    )

    fun append(block: FloatPcm) {
        require(block.channels == layout.channels) {
            "The meter takes ${layout.channels.value} channels, got ${block.channels.value}"
        }
        handle.withObject { AudioNative.appendLoudness(it, block.bytes, block.frames) }.checkNativeSuccess()
    }

    fun measure(): LoudnessReading =
        handle.withObject { meter ->
            when (val integrated = AudioNative.integratedLoudness(meter, result)) {
                NativeFailure.UNGATED.code -> LoudnessReading.Silent
                else -> {
                    integrated.checkNativeSuccess()
                    val integratedLufs = result.getDouble(0)
                    AudioNative.samplePeak(meter, result).checkNativeSuccess()
                    LoudnessReading.Measured(integratedLufs = integratedLufs, samplePeak = result.getFloat(0))
                }
            }
        }

    override fun close() = handle.close()
}
