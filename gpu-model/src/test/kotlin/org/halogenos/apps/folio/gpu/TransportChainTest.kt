// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class TransportChainTest {
    private val planes16f = GlTransports(InputTransport.PLANE, OutputTransport.PLANE, WorkingFormat.RGBA16F)
    private val planes8 = GlTransports(InputTransport.PLANE, OutputTransport.PLANE, WorkingFormat.RGBA8)
    private val events = mutableListOf<String>()

    private val GlTransports.label: String get() = "$input $output $format"

    private fun TransportChain.walk(failing: (GlTransports) -> Throwable?): GlTransports = runBlocking {
        renderWithFirstUsable(
            restart = { events += "restart" },
            attemptFailed = { events += "failed ${it.transports.label}" },
            exhausted = { events += "exhausted ${it.kind}" },
        ) { transports ->
            events += "render ${transports.label}"
            failing(transports)?.let { throw it }
            transports
        }
    }

    @Test
    fun acceptedFastTransportsComeFirstThenPlanesInThePreferredFormatThenInRgba8() {
        val fast = TransportChain(AcceptedTransports(oesInput = true, encoderSurface = true), WorkingFormat.RGBA16F)
        assertEquals(
            listOf(
                GlTransports(InputTransport.OES, OutputTransport.ENCODER_SURFACE, WorkingFormat.RGBA16F),
                planes16f,
                planes8,
            ),
            fast.attempts,
        )
        val output = TransportChain(AcceptedTransports(oesInput = false, encoderSurface = true), WorkingFormat.RGBA8)
        assertEquals(
            listOf(GlTransports(InputTransport.PLANE, OutputTransport.ENCODER_SURFACE, WorkingFormat.RGBA8), planes8),
            output.attempts,
        )
        val planes = TransportChain(AcceptedTransports.NONE, WorkingFormat.RGBA16F)
        assertEquals(listOf(planes16f, planes8), planes.attempts)
        assertEquals(listOf(planes8), TransportChain(AcceptedTransports.NONE, WorkingFormat.RGBA8).attempts)
    }

    @Test
    fun tenBitInputFallsBackOnlyToOtherExternalTextureAttempts() {
        val chain = TransportChain(
            AcceptedTransports(oesInput = true, encoderSurface = true),
            WorkingFormat.RGBA16F,
            requireOesInput = true,
        )
        assertEquals(
            listOf(
                GlTransports(InputTransport.OES, OutputTransport.ENCODER_SURFACE, WorkingFormat.RGBA16F),
                GlTransports(InputTransport.OES, OutputTransport.PLANE, WorkingFormat.RGBA16F),
                GlTransports(InputTransport.OES, OutputTransport.PLANE, WorkingFormat.RGBA8),
            ),
            chain.attempts,
        )
    }

    @Test
    fun eachFailedAttemptRestartsTheWorkWithTheNext() {
        val chain = TransportChain(AcceptedTransports(oesInput = true, encoderSurface = false), WorkingFormat.RGBA16F)
        val compile = GlFailure.Compile("invert", "invert.frag", "syntax error")
        val memory = GlFailure.OutOfMemory.Driver("glTexImage2D")
        val failures = mapOf(chain.attempts[0] to compile, planes16f to memory)
        assertEquals(planes8, chain.walk { failures[it] })
        assertEquals(
            listOf(
                "render OES PLANE RGBA16F",
                "failed OES PLANE RGBA16F",
                "restart",
                "render PLANE PLANE RGBA16F",
                "failed PLANE PLANE RGBA16F",
                "restart",
                "render PLANE PLANE RGBA8",
            ),
            events,
        )
        assertEquals(failures.map { (transports, failure) -> FailedAttempt(transports, failure) }, chain.failures)
    }

    @Test
    fun anExhaustedChainReportsItBeforeFailingWithEveryFailure() {
        val chain = TransportChain(AcceptedTransports.NONE, WorkingFormat.RGBA16F)
        val failures = listOf(GlFailure.Egl("eglCreateContext", EGL_BAD_ALLOC), GlFailure.IncompleteFramebuffer(0))
        val thrown = assertThrows(GlFailure.Exhausted::class.java) { chain.walk { failures[chain.failures.size] } }
        assertEquals(failures, thrown.failures)
        assertEquals(failures, thrown.suppressed.toList())
        assertEquals(
            listOf(
                "render PLANE PLANE RGBA16F",
                "failed PLANE PLANE RGBA16F",
                "restart",
                "render PLANE PLANE RGBA8",
                "failed PLANE PLANE RGBA8",
                "exhausted RUN",
            ),
            events,
        )
    }

    @Test
    fun anotherFailureLeavesTheChainAndALaterCallResumesTheSameAttemptWithoutARestart() {
        val chain = TransportChain(AcceptedTransports.NONE, WorkingFormat.RGBA16F)
        val mismatch = IllegalStateException("The decoder changed the order of the kept frames")
        assertSame(mismatch, assertThrows(IllegalStateException::class.java) { chain.walk { mismatch } })
        assertEquals(planes16f, chain.walk { null })
        assertEquals(listOf("render PLANE PLANE RGBA16F", "render PLANE PLANE RGBA16F"), events)
        assertEquals(emptyList<FailedAttempt>(), chain.failures)
    }

    private companion object {
        const val EGL_BAD_ALLOC = 0x3003
    }
}
