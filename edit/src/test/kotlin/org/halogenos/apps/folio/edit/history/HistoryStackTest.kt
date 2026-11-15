// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryStackTest {
    @Test
    fun `a stack keeps its order and a push leaves the earlier stack unchanged`() {
        val base = HistoryStack.of(listOf(1, 2))
        val pushed = base.pushed(3)
        assertEquals(listOf(1, 2, 3), pushed.toList())
        assertEquals(listOf(1, 2), base.toList())
        assertEquals(3, pushed.last)
        assertEquals(2, pushed.dropped().last)
        assertEquals(3, pushed.size)
    }

    @Test
    fun `an empty stack has no last entry`() {
        val empty = HistoryStack.empty<Int>()
        assertNull(empty.last)
        assertFalse(empty.isNotEmpty())
        assertEquals(0, empty.dropped().size)
    }
}
