// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

@JvmInline
value class ChannelCount(val value: Int) {
    init {
        require(value in 1..MAXIMUM) { "A PCM layout has 1 to $MAXIMUM channels, got $value" }
    }

    private companion object {
        const val MAXIMUM = 0xffff
    }
}
