// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlin.math.abs

data class EdgeScroll(val viewportHeight: Float, val edgeZone: Float, val maximumSpeed: Float) {
    init {
        require(listOf(viewportHeight, edgeZone, maximumSpeed).all { it.isFinite() && it > 0f }) {
            "An edge scroll needs a positive viewport, zone and speed"
        }
    }

    private val zone = minOf(edgeZone, viewportHeight / 2f)

    fun speedAt(y: Float): Float {
        require(y.isFinite()) { "A pointer lies at a finite position" }
        val proximity = when {
            y < zone -> -((zone - y) / zone).coerceIn(0f, 1f)
            y > viewportHeight - zone -> ((y - viewportHeight + zone) / zone).coerceIn(0f, 1f)
            else -> 0f
        }
        return proximity * abs(proximity) * maximumSpeed
    }
}
