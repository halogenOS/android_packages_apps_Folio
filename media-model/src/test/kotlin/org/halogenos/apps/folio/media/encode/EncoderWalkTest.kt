// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.media.codec.openWithOperatingRate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EncoderWalkTest {
    private enum class Behaviour { ENCODES, DOES_NOT_START, NO_INPUT_IMAGE, FAILS, CANCELLED }

    private inner class FakeEncoder(private val name: String) : AutoCloseable {
        override fun close() {
            events += "close $name"
        }
    }

    private val events = mutableListOf<String>()
    private val failure = IllegalStateException("profile changed")

    private fun notStarted(name: String) =
        EncoderCandidateFailure.NotStarted(name, IllegalStateException("configure"), unusable = true)

    private fun walk(vararg candidates: Pair<String, Behaviour>): String = runBlocking {
        EncoderWalk(candidates.toList()).encodeWithFirstUsable(
            start = { (name, behaviour) ->
                events += "start $name"
                if (behaviour == Behaviour.DOES_NOT_START) throw notStarted(name)
                FakeEncoder(name)
            },
            restart = { events += "restart" },
        ) { (name, behaviour), _ ->
            events += "encode $name"
            when (behaviour) {
                Behaviour.NO_INPUT_IMAGE -> throw EncoderCandidateFailure.NoInputImage(name)
                Behaviour.FAILS -> throw failure
                Behaviour.CANCELLED -> throw CancellationException("stopped")
                else -> name
            }
        }
    }

    private fun noUsableEncoder(vararg candidates: Pair<String, Behaviour>): NoUsableEncoder =
        assertThrows(NoUsableEncoder::class.java) { walk(*candidates) }

    @Test
    fun candidatesAreTriedInOrderAndTheFirstThatEncodesWins() {
        assertEquals("b", walk("a" to Behaviour.DOES_NOT_START, "b" to Behaviour.ENCODES, "c" to Behaviour.ENCODES))
        assertEquals(listOf("start a", "start b", "encode b", "close b"), events)
    }

    @Test
    fun anEncoderWithoutAnInputImageIsClosedAndTheNextStartedOneRunsTheWorkAgainAfterARestart() {
        assertEquals(
            "c",
            walk("a" to Behaviour.NO_INPUT_IMAGE, "b" to Behaviour.DOES_NOT_START, "c" to Behaviour.ENCODES),
        )
        assertEquals(
            listOf("start a", "encode a", "close a", "start b", "start c", "restart", "encode c", "close c"),
            events,
        )
    }

    @Test
    fun noRestartIsAskedForWhenNoLaterCandidateStarts() {
        val thrown = noUsableEncoder("a" to Behaviour.NO_INPUT_IMAGE, "b" to Behaviour.DOES_NOT_START)

        assertEquals(
            listOf(EncoderCandidateFailure.NoInputImage::class, EncoderCandidateFailure.NotStarted::class),
            thrown.suppressed.map { it::class },
        )
        assertEquals(listOf("start a", "encode a", "close a", "start b"), events)
    }

    @Test
    fun theWalkFailureCarriesTheFailureOfEveryCandidateInOrder() {
        val thrown = noUsableEncoder("a" to Behaviour.DOES_NOT_START, "b" to Behaviour.DOES_NOT_START)

        assertEquals(listOf("Encoder a did not start", "Encoder b did not start"), thrown.suppressed.map { it.message })
        assertTrue(thrown.suppressed.all { it.cause?.message == "configure" })
        assertTrue(noUsableEncoder().suppressed.isEmpty())
    }

    @Test
    fun anyOtherFailureEndsTheWalkUnchangedAfterClosingItsEncoder() {
        val thrown =
            assertThrows(IllegalStateException::class.java) { walk("a" to Behaviour.FAILS, "b" to Behaviour.ENCODES) }

        assertSame(failure, thrown)
        assertEquals(listOf("start a", "encode a", "close a"), events)
    }

    @Test
    fun cancellationClosesTheEncoderAndTriesNoFurtherCandidate() {
        assertThrows(CancellationException::class.java) { walk("a" to Behaviour.CANCELLED, "b" to Behaviour.ENCODES) }
        assertEquals(listOf("start a", "encode a", "close a"), events)
    }

    @Test
    fun aResumedWalkStartsTheCandidateThatWasRunningAgainWithoutARestart() = runBlocking {
        val walk = EncoderWalk(listOf("a", "b", "c"))
        var interrupted = false
        suspend fun encode() =
            walk.encodeWithFirstUsable(
                start = { name ->
                    events += "start $name"
                    FakeEncoder(name)
                },
                restart = { events += "restart" },
            ) { name, _ ->
                events += "encode $name"
                when {
                    name == "a" -> throw EncoderCandidateFailure.NoInputImage(name)
                    !interrupted -> {
                        interrupted = true
                        throw failure
                    }
                    else -> name
                }
            }

        assertSame(failure, runCatching { encode() }.exceptionOrNull())
        assertEquals("b", encode())
        assertEquals(
            listOf("start a", "encode a", "close a", "start b", "restart", "encode b", "close b") +
                listOf("start b", "encode b", "close b"),
            events,
        )
    }

    @Test
    fun failuresReportOnlyTheirOwnCandidateAndAFirstOutputFailureRunsTheWorkAgain() = runBlocking {
        val reported = mutableListOf<Pair<String, EncoderCandidateFailure>>()
        val result = EncoderWalk(listOf("a", "b", "c")) { candidate, failure -> reported += candidate to failure }
            .encodeWithFirstUsable(start = { FakeEncoder(it) }, restart = {}) { candidate, _ ->
                when (candidate) {
                    "a" -> throw EncoderCandidateFailure.FirstOutput(
                        candidate,
                        IllegalStateException("output"),
                        unusable = true,
                    )
                    "b" -> throw EncoderCandidateFailure.NoInputImage(candidate)
                    else -> candidate
                }
            }

        assertEquals("c", result)
        assertEquals(listOf("a", "b"), reported.map { it.first })
        assertTrue(reported[0].second.unusable)
        assertTrue(reported[0].second.rerunsWork)
        assertFalse(reported[1].second.unusable)
    }

    @Test
    fun everyCodecIsReleasedOnceWhenConfigurationsAreRejectedOrRetried() {
        val released = mutableListOf<Int>()
        val retried = mutableListOf<String>()
        var created = 0

        class FakeCodec(val id: Int) : AutoCloseable {
            override fun close() {
                released += id
            }
        }

        fun start(name: String): FakeCodec =
            try {
                val id = openWithOperatingRate(
                    create = { ++created },
                    configure = { operatingRate ->
                        if (operatingRate || name == "a") throw IllegalArgumentException("$name $this rejected")
                    },
                    release = { released += this },
                    retried = { retried += name },
                    rejectsConfiguration = { it is IllegalArgumentException },
                )
                FakeCodec(id)
            } catch (rejection: IllegalArgumentException) {
                throw EncoderCandidateFailure.NotStarted(name, rejection, unusable = true)
            }

        val encoded = runBlocking {
            EncoderWalk(listOf("a", "b")).encodeWithFirstUsable(
                start = ::start,
                restart = { error("Nothing runs again") },
                encode = { _, codec -> codec.id },
            )
        }

        assertEquals(4, encoded)
        assertEquals(listOf(1, 2, 3, 4), released)
        assertEquals(listOf("a", "b"), retried)

        released.clear()
        val thrown = assertThrows(NoUsableEncoder::class.java) {
            runBlocking {
                EncoderWalk(listOf("a")).encodeWithFirstUsable(start = ::start, restart = {}) { _, _ -> }
            }
        }
        val cause = checkNotNull(thrown.suppressed.single().cause)
        assertEquals("a 6 rejected", cause.message)
        assertArrayEquals(arrayOf("a 5 rejected"), cause.suppressed.map { it.message }.toTypedArray())
        assertEquals(listOf(5, 6), released)
    }
}
