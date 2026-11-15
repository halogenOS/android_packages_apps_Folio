// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.media.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Test

class GlFailureTest {
    private val refused = GlFailure.Egl("eglCreateContext", eglError = 0x3003)
    private val tooLarge = GlFailure.TooLarge(PixelSize(8192, 4320), maxSide = 4096)
    private val compile = GlFailure.Compile("invert", "invert.frag", "syntax error")

    @Test
    fun anExhaustedChainSaysWhatItsMostTellingFailureSays() {
        assertEquals(GlFailureKind.RUN, GlFailure.Exhausted(listOf(refused, refused)).kind)
        assertEquals(GlFailureKind.INPUT, GlFailure.Exhausted(listOf(refused, tooLarge)).kind)
        assertEquals(GlFailureKind.DEVICE, GlFailure.Exhausted(listOf(tooLarge, compile, refused)).kind)
    }

    @Test
    fun onlyAFailedRunCountsForTheProcessAndOnlyTheDeviceTurnsTheBuildOff() {
        assertEquals(GlFailureEffect.PROCESS, refused.kind.effect)
        assertEquals(GlFailureEffect.SOURCE, tooLarge.kind.effect)
        assertEquals(GlFailureEffect.BUILD, compile.kind.effect)
    }
}
