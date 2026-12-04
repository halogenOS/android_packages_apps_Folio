// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DecoderTrialTest {
    private val input = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 240)

    @Test
    fun aDecoderGivingNoImageLeavesTheNextDecoderToTry() = runBlocking {
        val tried = mutableListOf<DeviceDecoder>()

        val chosen = decoderTrial(input).firstUsable { decoder ->
            tried += decoder
            if (tried.size == 1) throw DecodeFailure.WithoutImage(decoder)
            decoder
        }

        assertEquals(2, tried.size)
        assertEquals(tried.last(), chosen)
    }

    @Test
    fun aTrialWhereNoDecoderGivesImagesEndsAsNoUsableDecoder() {
        val exhausted = assertThrows(NoUsableDecoder::class.java) {
            runBlocking {
                decoderTrial(input).firstUsable<Unit> { decoder -> throw DecodeFailure.WithoutImage(decoder) }
            }
        }

        assertTrue(exhausted.suppressed.isNotEmpty())
        assertTrue(exhausted.suppressed.all { it is DecodeFailure.WithoutImage })
    }
}
