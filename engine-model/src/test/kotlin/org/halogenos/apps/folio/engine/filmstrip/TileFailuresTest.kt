// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.NoUsableDecoder
import org.junit.Assert.assertEquals
import org.junit.Test

class TileFailuresTest {
    private val decoder = DeviceDecoder("decoder", instances = 1)

    @Test
    fun noDecoderGivingImagesForGoodStopsExactTiles() {
        val exhausted = NoUsableDecoder(listOf(DecodeFailure.WithoutImage(decoder)))

        assertEquals(AfterTileFailure.NEVER, exhausted.afterTileFailure)
    }

    @Test
    fun decodersRefusingToStartOnlyForNowLeaveExactTilesToTheNextFill() {
        val refusedForNow = DecodeFailure.Refused(IllegalStateException("busy"), permanent = false)
        val exhausted = NoUsableDecoder(listOf(DecodeFailure.WithoutImage(decoder), refusedForNow))

        assertEquals(AfterTileFailure.NEXT_FILL, exhausted.afterTileFailure)
        assertEquals(AfterTileFailure.NEXT_FILL, refusedForNow.afterTileFailure)
    }
}
