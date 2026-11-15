// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer

class ArgbImage(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "An image has positive sides, got $width x $height" }
    }

    internal val bytes: ByteBuffer = ByteBuffer
        .allocateDirect(Math.multiplyExact(Math.multiplyExact(width, height), Int.SIZE_BYTES))
        .order(ByteOrder.nativeOrder())

    val pixels: IntBuffer = bytes.asIntBuffer()
}
