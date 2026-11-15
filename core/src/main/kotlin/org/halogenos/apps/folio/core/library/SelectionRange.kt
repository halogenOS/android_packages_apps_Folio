// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

class SelectionRange<K>(private val keys: List<K>, selected: Set<K>, private val anchor: Int) {
    private val baseline = selected.toSet()
    private val adding = keys[anchor] !in baseline

    fun extendTo(index: Int): Set<K> {
        val covered = keys.subList(minOf(anchor, index), maxOf(anchor, index) + 1)
        return if (adding) baseline + covered else baseline - covered.toSet()
    }
}
