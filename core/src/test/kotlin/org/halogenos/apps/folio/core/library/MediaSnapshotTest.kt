// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.halogenos.apps.folio.core.media.CaptureDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MediaSnapshotTest {
    @Test
    fun `a snapshot orders the newest capture first and breaks ties by key`() {
        val snapshot = MediaSnapshot.of(listOf(testItem(1, takenSecond = 5), testItem(2, takenSecond = 9),
            testItem(3, takenSecond = 5)))
        assertEquals(listOf(2, 1, 3).map { testItem(it).key }, snapshot.items.map { it.key })
    }

    @Test
    fun `an update replaces, inserts and removes items in order without touching the rest`() {
        val snapshot = MediaSnapshot.of((1..6).map { testItem(it, takenSecond = it * 10L) })
        val moved = testItem(2, takenSecond = 45, favorite = true)
        val inserted = testItem(7, takenSecond = 15)
        val updated = snapshot.updated(listOf(moved, inserted), removed = setOf(testItem(5).key.row))
        assertEquals(listOf(6, 2, 4, 3, 7, 1).map { testItem(it).key }, updated.items.map { it.key })
        assertEquals(moved, updated[moved.key])
        assertNull(updated[testItem(5).key])
        assertFalse(testItem(5).key in updated)
        assertEquals(6, snapshot.items.size)
    }

    @Test
    fun `undated items come after every dated one`() {
        val undated = testItem(1).copy(dates = CaptureDates(taken = null, added = null, modified = null))
        val snapshot = MediaSnapshot.of(listOf(undated, testItem(2, takenSecond = 0)))
        assertEquals(listOf(testItem(2).key, undated.key), snapshot.items.map { it.key })
    }

    @Test
    fun `an item that is changed and removed in one update stays in`() {
        val snapshot = MediaSnapshot.of(listOf(testItem(1)))
        val restored = testItem(1, favorite = true)
        assertEquals(listOf(restored), snapshot.updated(listOf(restored), setOf(restored.key.row)).items)
    }
}
