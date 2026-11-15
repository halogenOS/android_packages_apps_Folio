// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.markup

import org.halogenos.apps.folio.core.media.PixelSize

fun simplifyFreehand(points: List<MarkupPoint>, frame: PixelSize): List<MarkupPoint> {
    require(points.isNotEmpty()) { "A stroke has a point" }
    if (points.size <= 2) return points
    val shortSide = frame.shortSide.toDouble()
    val scaled = points.map { ScaledPoint(it.x * (frame.width / shortSide), it.y * (frame.height / shortSide)) }
    val kept = BooleanArray(points.size)
    kept[0] = true
    kept[points.lastIndex] = true
    val ranges = ArrayDeque(listOf(0 to points.lastIndex))
    while (ranges.isNotEmpty()) {
        val (first, last) = ranges.removeLast()
        val farthest = (first + 1 until last).maxByOrNull { distanceSquared(scaled[it], scaled[first], scaled[last]) }
        if (farthest != null && distanceSquared(scaled[farthest], scaled[first], scaled[last]) > STORED_PRECISION) {
            kept[farthest] = true
            ranges.add(first to farthest)
            ranges.add(farthest to last)
        }
    }
    return kept.indices.filter(kept::get).map(points::get)
}

private const val STORED_PRECISION = 1.0

private data class ScaledPoint(val x: Double, val y: Double)

private fun distanceSquared(point: ScaledPoint, start: ScaledPoint, end: ScaledPoint): Double {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    val along = if (lengthSquared == 0.0) {
        0.0
    } else {
        (((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
    }
    val x = point.x - start.x - along * dx
    val y = point.y - start.y - along * dy
    return x * x + y * y
}
