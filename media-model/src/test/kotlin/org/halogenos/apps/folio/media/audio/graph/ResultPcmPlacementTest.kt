// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.video.CutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ResultPcmPlacementTest {
    private val rate = SampleRate(1_000)
    private val firstAndThirdSecond = CutPlan(
        listOf(
            SourceInterval(SourceTime(0), SourceTime(1_000_000)),
            SourceInterval(SourceTime(2_000_000), SourceTime(3_000_000)),
        ),
    )
    private val preroll = MediaDuration(100_000)

    private fun placement(first: Long = 0) = ResultPcmPlacement(firstAndThirdSecond, rate, first)

    @Test
    fun `audio of removed parts is left out and a gap before the first buffer is silent`() {
        val pcm = placement()
        assertEquals(
            listOf(PcmPiece.Silence(500), PcmPiece.Decoded(0, 500), PcmPiece.Decoded(1_500, 500)),
            pcm.place(bufferUs = 500_000, frames = 2_000),
        )
        assertEquals(1_500L, pcm.placed)
    }

    @Test
    fun `audio before the start is left out and audio placed again fails`() {
        val pcm = placement(first = 300)
        assertEquals(emptyList<PcmPiece>(), pcm.place(bufferUs = 0, frames = 200))
        assertEquals(listOf(PcmPiece.Decoded(100, 200)), pcm.place(bufferUs = 200_000, frames = 300))
        assertEquals(listOf(PcmPiece.Decoded(1, 299)), pcm.place(bufferUs = 499_000, frames = 300))
        assertThrows(IllegalStateException::class.java) { pcm.place(bufferUs = 0, frames = 500) }
    }

    @Test
    fun `a seek resumes placing after the frames placed`() {
        val pcm = placement()
        assertEquals(listOf(PcmPiece.Decoded(0, 1_000)), pcm.place(bufferUs = 0, frames = 1_000))
        pcm.resume()
        assertEquals(listOf(PcmPiece.Decoded(1_100, 100)), pcm.place(bufferUs = 900_000, frames = 1_200))
    }

    @Test
    fun `decoding seeks over a removed part longer than the preroll`() {
        assertNull(firstAndThirdSecond.seekPastRemoved(SourceTime(500_000), preroll))
        assertEquals(SourceTime(1_900_000), firstAndThirdSecond.seekPastRemoved(SourceTime(1_000_000), preroll))
        assertNull(firstAndThirdSecond.seekPastRemoved(SourceTime(1_950_000), preroll))
        assertNull(firstAndThirdSecond.seekPastRemoved(SourceTime(3_000_000), preroll))
    }

    @Test
    fun `the result ends in silence after the last decoded audio`() {
        val pcm = placement()
        assertEquals(listOf(PcmPiece.Decoded(0, 800)), pcm.place(bufferUs = 0, frames = 800))
        assertEquals(PcmPiece.Silence(1_200), pcm.finish())
        assertNull(pcm.finish())
    }
}
