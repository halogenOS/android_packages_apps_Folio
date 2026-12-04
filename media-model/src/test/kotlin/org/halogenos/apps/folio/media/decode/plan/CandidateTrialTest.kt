// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class CandidateTrialTest {
    private class Rejected(name: String) : Exception(name)

    private class Exhausted(val rejections: List<Exception>) : Exception()

    private fun trial() =
        CandidateTrial(listOf("first", "second"), rejects = { it is Rejected }, exhausted = ::Exhausted)

    @Test
    fun aRejectedCandidateLeavesTheNextCandidateToTry() = runBlocking {
        val attempted = mutableListOf<String>()

        val selected = trial().firstUsable { name ->
            attempted += name
            if (name == "first") throw Rejected(name)
            name
        }

        assertEquals(listOf("first", "second"), attempted)
        assertEquals("second", selected)
    }

    @Test
    fun failuresThatRejectNoCandidateEndTheTrialAtOnce() {
        for (failure in listOf(IllegalStateException("validation"), IOException("source"))) {
            var attempts = 0
            val thrown = assertThrows(failure.javaClass) {
                runBlocking {
                    trial().firstUsable<Unit> {
                        attempts++
                        throw failure
                    }
                }
            }

            assertSame(failure, thrown)
            assertEquals(1, attempts)
        }
    }

    @Test
    fun exhaustionCarriesEveryRejectionInTheOrderTried() {
        val failure = assertThrows(Exhausted::class.java) {
            runBlocking { trial().firstUsable<Unit> { name -> throw Rejected(name) } }
        }

        assertEquals(listOf("first", "second"), failure.rejections.map { it.message })
        assertEquals(listOf("first", "second"), failure.suppressed.map { it.message })
    }
}
