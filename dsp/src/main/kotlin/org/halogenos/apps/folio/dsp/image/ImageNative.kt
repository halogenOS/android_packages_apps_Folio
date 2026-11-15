// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import java.nio.ByteBuffer
import org.halogenos.apps.folio.dsp.NativeLibrary

internal object ImageNative {
    init {
        NativeLibrary.load()
    }

    @JvmStatic
    external fun adjustTone(
        pixels: ByteBuffer,
        width: Int,
        height: Int,
        amounts: ByteBuffer,
        filterStyle: Int,
        filterStrength: Float,
    ): Int

    @JvmStatic
    external fun enhanceDetail(pixels: ByteBuffer, width: Int, height: Int, amounts: ByteBuffer): Int

    @JvmStatic
    external fun estimateColor(pixels: ByteBuffer, width: Int, height: Int, amounts: ByteBuffer): Int

    @JvmStatic
    external fun warp(
        source: ByteBuffer,
        sourceWidth: Int,
        sourceHeight: Int,
        target: ByteBuffer,
        targetWidth: Int,
        targetHeight: Int,
        outputToSource: ByteBuffer,
    ): Int
}
