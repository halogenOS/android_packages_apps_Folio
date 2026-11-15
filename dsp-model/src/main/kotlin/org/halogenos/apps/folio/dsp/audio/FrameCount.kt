// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

@JvmInline
value class FrameCount(val value: Long) {
    init {
        require(value >= 0) { "A frame count is never negative, got $value" }
    }

    companion object {
        val ZERO = FrameCount(0)
    }
}
