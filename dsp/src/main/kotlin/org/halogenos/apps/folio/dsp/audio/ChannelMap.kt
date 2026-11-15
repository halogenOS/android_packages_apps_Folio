// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import org.halogenos.apps.folio.dsp.checkNativeSuccess

class ChannelMap(private val inputs: ChannelLayout, private val outputs: ChannelLayout) : AutoCloseable {
    private val handle = NativeHandle(
        AudioNative.createChannelMap(inputs = inputs.nativeSpeakers(), outputs = outputs.nativeSpeakers()),
        AudioNative::releaseChannelMap,
    )

    fun apply(source: FloatPcm, target: FloatPcm) {
        require(source.channels == inputs.channels) {
            "The map reads ${inputs.channels.value} channels, got ${source.channels.value}"
        }
        require(target.channels == outputs.channels) {
            "The map writes ${outputs.channels.value} channels, got ${target.channels.value}"
        }
        require(source.frames <= target.capacity) { "${source.frames} frames do not fit ${target.capacity}" }
        handle.withObject { AudioNative.mapChannels(it, source.bytes, target.bytes, source.frames) }
            .checkNativeSuccess()
        target.frames = source.frames
    }

    override fun close() = handle.close()
}
