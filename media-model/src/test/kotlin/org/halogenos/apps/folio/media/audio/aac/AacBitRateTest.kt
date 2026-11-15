// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.edit.output.AacBitrate
import org.halogenos.apps.folio.edit.video.BitRate
import org.junit.Assert.assertEquals
import org.junit.Test

class AacBitRateTest {
    private val mono = ChannelCount(1)
    private val stereo = ChannelCount(2)
    @Test
    fun `an output choice overrides the source`() {
        val requested = BitRate.ofKbps(128)
        assertEquals(requested, AacBitrate.wanted(BitRate.ofKbps(192), stereo, requested))
    }

    @Test
    fun `without a choice the source rate or its channel equivalent is kept`() {
        assertEquals(BitRate.ofKbps(192), AacBitrate.wanted(BitRate.ofKbps(192), stereo, requested = null))
        assertEquals(BitRate.ofKbps(128), AacBitrate.wanted(source = null, stereo, requested = null))
    }

    @Test
    fun `only an output choice is capped by the channel layout`() {
        assertEquals(BitRate.ofKbps(128), AacBitrate.wanted(BitRate.ofKbps(192), mono, requested = BitRate.ofKbps(192)))
        assertEquals(BitRate.ofKbps(192), AacBitrate.wanted(BitRate.ofKbps(192), mono, requested = null))
    }
}
