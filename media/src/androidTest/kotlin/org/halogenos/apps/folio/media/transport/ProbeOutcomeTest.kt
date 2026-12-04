// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.NoUsableDecoder
import org.halogenos.apps.folio.media.encode.EncoderCandidateFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProbeOutcomeTest {
    private val encoder = "c2.android.avc.encoder"

    @Test
    fun failuresThatALaterProbeRepeatsRejectAndFailuresOfResourcesDecideNothing() {
        val rejecting = listOf(
            GlFailure.UnexpectedFrame(expectedNs = 0, latchedNs = 33_333_000),
            GlFailure.Compile("oes_to_rgb", "oes_to_rgb.frag", "syntax error"),
            EncoderCandidateFailure.NoInputImage(encoder),
            EncoderCandidateFailure.FirstOutput(encoder, IllegalStateException("output"), unusable = true),
        )
        val undecided = listOf(
            GlFailure.Egl("eglCreateContext", eglError = 0x3003),
            GlFailure.OutOfMemory.Driver("glTexImage2D"),
            EncoderCandidateFailure.NotStarted(encoder, IllegalStateException("busy"), unusable = false),
        )

        rejecting.forEach { assertEquals("$it", ProbeOutcome.REJECTED, it.probeOutcome) }
        undecided.forEach { assertEquals("$it", ProbeOutcome.UNDECIDED, it.probeOutcome) }
        assertNull(IllegalStateException("the decoder changed the frame order").probeOutcome)
    }

    @Test
    fun aProbeEncodeThatNoDecoderGivesImagesOfDecidesNothing() {
        val withoutImages = DecodeFailure.WithoutImage(DeviceDecoder("c2.android.avc.decoder", instances = 1))

        assertEquals(ProbeOutcome.UNDECIDED, NoUsableDecoder(listOf(withoutImages)).probeOutcome)
    }
}
