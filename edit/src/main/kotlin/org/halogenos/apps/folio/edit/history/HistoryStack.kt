// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

class HistoryStack<T : Any> private constructor(private val top: Entry<T>?) {
    private class Entry<T : Any>(val value: T, val below: Entry<T>?, val size: Int)

    val size: Int get() = top?.size ?: 0

    val last: T? get() = top?.value

    fun isNotEmpty(): Boolean = top != null

    fun pushed(value: T): HistoryStack<T> = HistoryStack(Entry(value, top, size + 1))

    fun dropped(): HistoryStack<T> = HistoryStack(top?.below)

    fun toList(): List<T> = generateSequence(top) { it.below }.map { it.value }.toList().asReversed()

    companion object {
        fun <T : Any> empty(): HistoryStack<T> = HistoryStack(null)

        fun <T : Any> of(values: List<T>): HistoryStack<T> = values.fold(empty(), HistoryStack<T>::pushed)
    }
}
