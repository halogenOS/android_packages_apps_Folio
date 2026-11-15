// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.memory.DeviceMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnusableEncodersTest {
    private class RecordedMemory(var entries: List<EncoderCombination>) : DeviceMemory<EncoderCombination> {
        override suspend fun load(): List<EncoderCombination> = entries

        override suspend fun save(entries: List<EncoderCombination>) {
            this.entries = entries
        }
    }

    private fun combination(index: Int) =
        EncoderCombination("encoder $index", VideoCodec.AVC, index, ShortSide(720), EncoderInput.SURFACE)

    @Test
    fun storedCombinationsAreUnusableFromTheStart() = runBlocking {
        val unusable = UnusableEncoders.load(RecordedMemory(listOf(combination(1))))

        assertTrue(combination(1) in unusable)
        assertFalse(combination(2) in unusable)
    }

    @Test
    fun aMarkedCombinationIsStoredOnceAndUnusableAtOnce() = runBlocking {
        val memory = RecordedMemory(listOf(combination(1)))
        val unusable = UnusableEncoders.load(memory)

        unusable.mark(combination(2))
        unusable.mark(combination(2))

        assertTrue(combination(2) in unusable)
        assertEquals(listOf(combination(1), combination(2)), memory.entries)
    }
}
