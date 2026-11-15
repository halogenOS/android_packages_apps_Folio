// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RetirementsTest {
    @Test
    fun everyAddedItemIsJoinedOnceInOrder() = runBlocking {
        val joined = mutableListOf<String>()
        val retirements = Retirements<String> { joined += it }
        retirements.add("first")
        retirements.add("second")

        retirements.joinAll()
        retirements.joinAll()

        assertEquals(listOf("first", "second"), joined)
    }

    @Test
    fun anItemWhoseJoinFailedIsJoinedAgain() = runBlocking {
        val joined = mutableListOf<String>()
        var failing = true
        val retirements = Retirements<String> {
            check(!failing) { "interrupted" }
            joined += it
        }
        retirements.add("item")

        assertThrows(IllegalStateException::class.java) { runBlocking { retirements.joinAll() } }
        failing = false
        retirements.joinAll()

        assertEquals(listOf("item"), joined)
    }

    @Test
    fun anItemAddedWhileJoiningWaitsForTheNextJoin() = runBlocking {
        val joined = mutableListOf<String>()
        lateinit var retirements: Retirements<String>
        retirements = Retirements {
            joined += it
            if (it == "first") retirements.add("late")
        }
        retirements.add("first")

        retirements.joinAll()
        assertEquals(listOf("first"), joined)
        retirements.joinAll()
        assertEquals(listOf("first", "late"), joined)
    }
}
