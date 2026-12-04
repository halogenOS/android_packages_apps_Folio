// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

internal class ColorCodes<T>(private val unspecified: Int, private val stated: Map<Int, T>) {
    init {
        require(unspecified !in stated) { "The unspecified code states no value" }
        require(stated.values.distinct().size == stated.size) { "Each value has one code" }
    }

    fun report(code: Int): ColorReport<T> = when (code) {
        unspecified -> ColorReport.Unstated
        in stated -> ColorReport.Stated(stated.getValue(code))
        else -> ColorReport.Unrecognized
    }

    fun codeOf(value: T): Int? = stated.entries.firstOrNull { it.value == value }?.key
}
