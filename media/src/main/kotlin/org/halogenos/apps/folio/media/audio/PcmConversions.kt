// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import kotlin.math.roundToInt

private const val SIGNED_16_FULL_SCALE = -Short.MIN_VALUE.toFloat()

internal fun Float.toPcm16(): Short {
    check(isFinite()) { "A PCM sample is finite" }
    return (coerceIn(-1f, 1f) * SIGNED_16_FULL_SCALE).roundToInt()
        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        .toShort()
}

internal fun FloatArray.toPcm16(): ShortArray = ShortArray(size) { this[it].toPcm16() }
