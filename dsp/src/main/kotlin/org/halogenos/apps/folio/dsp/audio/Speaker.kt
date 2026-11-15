// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import android.media.AudioFormat

internal enum class Speaker(val maskBit: Int) {
    FRONT_LEFT(AudioFormat.CHANNEL_OUT_FRONT_LEFT),
    FRONT_RIGHT(AudioFormat.CHANNEL_OUT_FRONT_RIGHT),
    FRONT_CENTER(AudioFormat.CHANNEL_OUT_FRONT_CENTER),
    LOW_FREQUENCY(AudioFormat.CHANNEL_OUT_LOW_FREQUENCY),
    BACK_LEFT(AudioFormat.CHANNEL_OUT_BACK_LEFT),
    BACK_RIGHT(AudioFormat.CHANNEL_OUT_BACK_RIGHT),
    FRONT_LEFT_OF_CENTER(AudioFormat.CHANNEL_OUT_FRONT_LEFT_OF_CENTER),
    FRONT_RIGHT_OF_CENTER(AudioFormat.CHANNEL_OUT_FRONT_RIGHT_OF_CENTER),
    BACK_CENTER(AudioFormat.CHANNEL_OUT_BACK_CENTER),
    SIDE_LEFT(AudioFormat.CHANNEL_OUT_SIDE_LEFT),
    SIDE_RIGHT(AudioFormat.CHANNEL_OUT_SIDE_RIGHT),
}
