// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import org.halogenos.apps.folio.dsp.checkNativeCount

class FloatPcm(val channels: ChannelCount, val capacity: Int) {
    init {
        require(capacity > 0) { "A PCM block holds at least one frame, got $capacity" }
    }

    internal val bytes: ByteBuffer = ByteBuffer
        .allocateDirect(Math.multiplyExact(Math.multiplyExact(capacity, channels.value), Float.SIZE_BYTES))
        .order(ByteOrder.nativeOrder())

    val samples: FloatBuffer = bytes.asFloatBuffer()

    var frames: Int = 0
        set(value) {
            require(value in 0..capacity) { "A block of $capacity frames cannot hold $value frames" }
            field = value
        }
}

internal inline fun FloatPcm.fillRepeatedly(pull: (ByteBuffer) -> Int, consume: (FloatPcm) -> Unit) {
    while (true) {
        frames = pull(bytes).checkNativeCount()
        if (frames == 0) return
        consume(this)
    }
}
