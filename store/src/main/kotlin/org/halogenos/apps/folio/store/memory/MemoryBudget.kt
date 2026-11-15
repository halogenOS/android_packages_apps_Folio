// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.memory

@JvmInline
value class MemoryBudget(val bytes: Int) {
    init {
        require(bytes > 0) { "A memory budget holds at least one byte, not $bytes" }
    }

    fun splitEvenly(parts: Int): MemoryBudget = MemoryBudget(bytes / parts)
}

fun unusedHeapBytes(): Long = Runtime.getRuntime().run { maxMemory() - (totalMemory() - freeMemory()) }
