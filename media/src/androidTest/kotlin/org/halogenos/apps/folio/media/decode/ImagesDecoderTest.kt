// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagesDecoderTest {
    @Test
    fun aDecoderOpenedForImagesReadsEveryPlaneFromTheFirstFrame() = runBlocking {
        TestClip(InspectionClips.LONG_GROUPS).use { clip ->
            val track = clip.videoTrack()
            val budget = CodecBudget()
            val read = budget.whileDecodingImages(targetContext, clip.uri, track, CodecPriority.EXPORT) { decoder ->
                val frame = checkNotNull(decoder.next { true }) { "The clip decodes to frames" }
                val capacities = decoder.readImage(frame) { image -> image.planes.map { it.buffer.capacity() } }

                assertEquals(clip.frames.at(SourceTime.START).time, frame.time)
                assertEquals(PLANES, capacities.size)
                assertTrue("$capacities", capacities.all { it > 1 })
            }
            assertNotNull("No priority outranks an export, so nothing revokes its lease", read)
        }
    }

    private companion object {
        const val PLANES = 3
    }
}
