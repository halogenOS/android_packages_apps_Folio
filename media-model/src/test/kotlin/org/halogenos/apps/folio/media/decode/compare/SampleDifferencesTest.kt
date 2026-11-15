// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.compare

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleDifferencesTest {
    private fun samples(vararg values: Int) = ByteBuffer.wrap(ByteArray(values.size) { values[it].toByte() })

    @Test
    fun differencesAreTakenAsUnsignedSamplesOfTheComparedChannelsOnly() {
        val differences = SampleDifferences()
        differences.add(samples(0, 255, 10, 0), samples(2, 254, 10, 255), samplesPerPixel = 4, compared = 3)
        differences.add(samples(200, 0, 0, 7), samples(200, 0, 3, 7), samplesPerPixel = 4, compared = 3)

        assertEquals(SampleDifference(max = 3, mean = 1.0), differences.difference)
    }

    @Test
    fun onlyTheComparedSamplesOfEachPixelCount() {
        val differences = SampleDifferences()

        differences.add(
            samples(10, 20, 30, 0, 0, 0, 0, 0),
            samples(11, 20, 32, 99, 0, 0, 0, 99),
            samplesPerPixel = 4,
            compared = 3,
        )

        assertEquals(SampleDifference(max = 2, mean = 0.5), differences.difference)
        assertTrue(differences.difference.matches)
    }

    @Test
    fun aFarSampleDoesNotMatch() {
        val differences = SampleDifferences()

        differences.add(samples(255), samples(0))

        assertEquals(255, differences.difference.max)
        assertFalse(differences.difference.matches)
    }
}
