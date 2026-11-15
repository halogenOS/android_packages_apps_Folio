// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal const val MIN_LABEL_SCALE = 0.8f
private const val LABEL_SCALE_STEP = 0.01f

private val labelScales = List(((1f - MIN_LABEL_SCALE) / LABEL_SCALE_STEP).roundToInt() + 1) {
    (1f - it * LABEL_SCALE_STEP).coerceAtLeast(MIN_LABEL_SCALE)
}

internal fun largestFittingScale(room: IntSize, size: (scale: Float) -> IntSize): Float? {
    fun fits(index: Int) = size(labelScales[index]).let { it.width <= room.width && it.height <= room.height }
    if (!fits(labelScales.lastIndex)) return null
    var low = 0
    var high = labelScales.lastIndex
    while (low < high) {
        val middle = (low + high) / 2
        if (fits(middle)) high = middle else low = middle + 1
    }
    return labelScales[high]
}

internal data class ReadoutFit(val showsLabel: Boolean, val scale: Float)

internal fun fitReadout(
    room: IntSize,
    withLabel: (scale: Float) -> IntSize,
    withoutLabel: (scale: Float) -> IntSize,
): ReadoutFit {
    largestFittingScale(room, withLabel)?.let { return ReadoutFit(showsLabel = true, scale = it) }
    largestFittingScale(room, withoutLabel)?.let { return ReadoutFit(showsLabel = false, scale = it) }
    val labelledOverflow = overflow(room, withLabel(MIN_LABEL_SCALE))
    return ReadoutFit(
        showsLabel = labelledOverflow <= overflow(room, withoutLabel(MIN_LABEL_SCALE)),
        scale = MIN_LABEL_SCALE,
    )
}

private fun overflow(room: IntSize, size: IntSize): Float = maxOf(
    size.width / room.width.coerceAtLeast(1).toFloat(),
    size.height / room.height.coerceAtLeast(1).toFloat(),
)
