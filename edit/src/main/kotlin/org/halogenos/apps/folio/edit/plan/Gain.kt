// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class Gain(val perMille: Int) : Comparable<Gain> {
    init {
        require(perMille >= 0) { "A gain cannot be negative" }
    }

    val silent: Boolean get() = perMille == 0

    val amplitude: Float get() = perMille.toFloat() / UNITY.perMille

    override fun compareTo(other: Gain): Int = perMille.compareTo(other.perMille)

    companion object {
        val SILENT = Gain(0)
        val UNITY = Gain(1_000)
        val ONE_PERCENT = Gain(UNITY.perMille / 100)

        fun ofAmplitude(amplitude: Float) = Gain((amplitude * UNITY.perMille).roundToInt())
    }
}

@Serializable
@JvmInline
value class Decibels(val milli: Int) : Comparable<Decibels> {
    val powerRatio: Double get() = DECADE.pow(milli.toDouble() / MILLIDECIBELS_PER_BEL)

    val amplitude: Float get() = sqrt(powerRatio).toFloat()

    override fun compareTo(other: Decibels): Int = milli.compareTo(other.milli)

    companion object {
        private const val DECADE = 10.0
        private const val MILLIDECIBELS_PER_DECIBEL = 1_000
        private const val MILLIDECIBELS_PER_BEL = 10_000

        fun of(decibels: Int) = Decibels(Math.multiplyExact(decibels, MILLIDECIBELS_PER_DECIBEL))
    }
}
