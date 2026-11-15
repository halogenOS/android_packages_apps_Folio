// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertEquals
import org.junit.Test

class CodecDelayTrimTest {
    private val rate = SampleRate(48_000)

    @Test
    fun `the delay is trimmed once and a leading gap stays`() {
        val trim = CodecDelayTrim(6_500_000.nanoseconds, rate)
        assertEquals(CodecDelayTrim.Trimmed(312, 648, 250_000), trim.consume(250_000, 960))
        assertEquals(CodecDelayTrim.Trimmed(0, 960, 264_500), trim.consume(271_000, 960))
        assertEquals(CodecDelayTrim.Trimmed(0, 960, 400_000), trim.consume(406_500, 960))
    }

    @Test
    fun `priming across packets never becomes audible at later times`() {
        val trim = CodecDelayTrim(50_000_000.nanoseconds, rate)
        assertEquals(CodecDelayTrim.Trimmed(960, 0, 70_000), trim.consume(100_000, 960))
        assertEquals(CodecDelayTrim.Trimmed(960, 0, 90_000), trim.consume(120_000, 960))
        assertEquals(CodecDelayTrim.Trimmed(480, 480, 100_000), trim.consume(140_000, 960))
        assertEquals(CodecDelayTrim.Trimmed(0, 960, 110_000), trim.consume(160_000, 960))
    }
}
