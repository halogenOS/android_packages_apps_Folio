// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import kotlin.math.abs
import kotlin.math.sqrt

private const val LARGEST_RIVAL_SHARE_OF_MATCH = 0.5

data class LagMatch(val lag: Long, val match: Double)

sealed interface DelayedCopy {
    data class Found(val copy: LagMatch, val rival: LagMatch?) : DelayedCopy

    data class Ambiguous(val copy: LagMatch, val rival: LagMatch) : DelayedCopy

    data class Absent(val best: LagMatch?) : DelayedCopy
}

fun findDelayedCopy(source: FloatArray, output: FloatArray): DelayedCopy {
    require(source.isNotEmpty()) { "A delayed copy is searched for a source of at least one sample" }
    val scale = sqrt(source.energy() * output.energy())
    if (scale == 0.0) return DelayedCopy.Absent(best = null)
    val matches = DoubleArray(output.size) { lag -> source.productAt(output, lag) / scale }
    val peak = matches.indices.maxBy { matches[it] }
    val copy = LagMatch(peak.toLong(), matches[peak])
    if (copy.match <= 0.0) return DelayedCopy.Absent(copy)
    var first = peak
    while (first > 0 && matches[first - 1] < matches[first]) first--
    var last = peak
    while (last < matches.lastIndex && matches[last + 1] < matches[last]) last++
    val rival = matches.indices.asSequence()
        .filter { it < first || it > last }
        .maxByOrNull { abs(matches[it]) }
        ?.let { LagMatch(it.toLong(), matches[it]) }
    return if (rival != null && abs(rival.match) >= copy.match * LARGEST_RIVAL_SHARE_OF_MATCH) {
        DelayedCopy.Ambiguous(copy, rival)
    } else {
        DelayedCopy.Found(copy, rival)
    }
}

private fun FloatArray.energy(): Double = sumOf { it.toDouble() * it }

private fun FloatArray.productAt(output: FloatArray, lag: Int): Double {
    var sum = 0.0
    for (index in 0 until minOf(size, output.size - lag)) sum += this[index].toDouble() * output[lag + index]
    return sum
}
