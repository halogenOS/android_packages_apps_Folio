// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.graphics.SurfaceTexture
import android.view.Surface
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertTrue
import org.junit.Test

class DecodedImageTest {
    @Test
    fun aFrameWithoutAReadableImageFailsAsADecoderGivingNoImage() = runBlocking {
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        try {
            TestClip(InspectionClips.LONG_GROUPS).use { clip ->
                val output = DecoderOutput.Rendered(surface)
                OutputFrameDecoder.open(targetContext, clip.uri, CodecBudget(), CodecPriority.PREVIEW, output)
                    .use { decoder ->
                        val frame = checkNotNull(decoder.next { true }) { "The clip decodes to frames" }
                        val failure = runCatching { decoder.readImage(frame) {} }.exceptionOrNull()
                        assertTrue("$failure", failure is DecodeFailure.WithoutImage)
                    }
            }
        } finally {
            surface.release()
            texture.release()
        }
    }
}
