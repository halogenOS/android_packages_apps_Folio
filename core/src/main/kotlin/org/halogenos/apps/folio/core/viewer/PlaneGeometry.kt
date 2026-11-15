// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

data class Point(val x: Float, val y: Float) {
    operator fun plus(other: Point) = Point(x + other.x, y + other.y)

    operator fun minus(other: Point) = Point(x - other.x, y - other.y)

    operator fun unaryMinus() = Point(-x, -y)

    companion object {
        val ORIGIN = Point(0f, 0f)
    }
}

data class Extent(val width: Float, val height: Float)

data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    constructor(topLeft: Point, size: Extent) :
        this(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height)

    val width: Float get() = right - left

    val height: Float get() = bottom - top

    val size: Extent get() = Extent(width, height)

    val topLeft: Point get() = Point(left, top)

    val center: Point get() = Point((left + right) / 2f, (top + bottom) / 2f)

    fun translate(by: Point) = Rect(left + by.x, top + by.y, right + by.x, bottom + by.y)

    fun intersect(other: Rect) =
        Rect(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))

    fun mix(target: Rect, progress: Float) = Rect(
        left + (target.left - left) * progress,
        top + (target.top - top) * progress,
        right + (target.right - right) * progress,
        bottom + (target.bottom - bottom) * progress,
    )
}
