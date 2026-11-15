// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoGopSkipTest {
    @Test
    fun aTargetAheadInTheDecodedGroupContinuesWithoutReturningToItsKeyframe() = skipping {
        assertEquals(Rendered.TARGET, show(100, Presentation.EXACT))
        assertEquals(Rendered.TARGET, show(120))
        assertEquals(Rendered.TARGET, show(249))
    }

    @Test
    fun aTargetBehindTheDecodedPositionStartsAgainAtItsKeyframe() = skipping {
        assertEquals(Rendered.TARGET, show(120, Presentation.EXACT))
        assertEquals(Rendered.KEYFRAME, show(110))
        assertEquals(Rendered.TARGET, show(110, Presentation.EXACT))
        assertEquals(Rendered.TARGET, show(111))
    }

    @Test
    fun aTargetInTheNextGroupStartsAtThatGroupsKeyframe() = skipping {
        assertEquals(Rendered.TARGET, show(240, Presentation.EXACT))
        assertEquals(Rendered.KEYFRAME, show(260))
        assertEquals(Rendered.TARGET, show(260, Presentation.EXACT))
        assertEquals(Rendered.TARGET, show(300))
    }

    private class Skipping(
        private val clip: TestClip,
        private val decoder: FrameDecoder,
        private val output: ImageOutput,
    ) {
        suspend fun show(index: Int, presentation: Presentation = Presentation.KEYFRAME_FIRST): Rendered {
            val time = clip.frames.frame(index).time
            val target = DecodeTarget(time, clip.frames.keyframeAtOrBefore(time), presentation)
            val timestamp = System.nanoTime()
            return decoder.render(target, output.surface, timestamp) { true }.also {
                if (it != Rendered.NOTHING) output.expect(timestamp)
            }
        }
    }

    private fun skipping(block: suspend Skipping.() -> Unit): Unit = runBlocking {
        TestClip(InspectionClips.LONG_GROUPS).use { clip ->
            ImageOutput(maxImages = 2).use { output ->
                val decoder = FrameDecoder(targetContext, clip.uri, maxCodecs = 1)
                try {
                    Skipping(clip, decoder, output).block()
                } finally {
                    decoder.close()
                }
                output.checkArrivals()
            }
        }
    }
}
