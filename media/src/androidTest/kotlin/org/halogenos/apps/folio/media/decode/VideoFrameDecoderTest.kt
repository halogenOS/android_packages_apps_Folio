// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.view.Surface
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ALTERNATING_OUTPUTS = 2

class VideoFrameDecoderTest {
    @Test
    fun framesRenderedIntoAlternatingOutputsArriveOnTheOutputTheyWereRenderedInto() = decoding(creates = 2) {
        present(exact(200) to first, exact(201) to second, exact(202) to first)
    }

    @Test
    fun aSingleCodecOpensAgainOnEveryOutputItSwitchesTo() = decoding(maxCodecs = 1, creates = 3) {
        present(exact(200) to first, exact(201) to second, exact(202) to first)
    }

    @Test
    fun moreOutputsThanCodecsLeaveOneCodecForEveryOutput() = decoding(outputs = 3, creates = 4) {
        present(exact(200) to readers[0], exact(201) to readers[1], exact(202) to readers[2])
        present(exact(203) to readers[0])
    }

    @Test
    fun framesAlternatingWithoutPauseContinueThroughReadersOfTwoImages() = alternatingWithoutPause(maxImages = 2)

    @Test
    fun framesAlternatingWithoutPauseContinueThroughReadersOfEightImages() = alternatingWithoutPause(maxImages = 8)

    @Test
    fun framesRequestedBackAndForthAcrossOutputsArrive() = decoding {
        present(exact(202) to first, exact(201) to second, exact(202) to first, continuing(203) to second)
    }

    @Test
    fun aKeyframeFirstRequestShowsTheKeyframeInOneOutputAndTheTargetInTheOther() = decoding {
        assertEquals(Rendered.KEYFRAME, render(continuing(200), first))
        present(exact(200) to second)
    }

    @Test
    fun aDecodeSupersededMidwayContinuesOnItsOutput() = supersededMidway { listOf(continuing(201) to first) }

    @Test
    fun aDecodeSupersededMidwayLeavesBothOutputsDecodable() =
        supersededMidway { listOf(exact(201) to second, continuing(202) to first) }

    @Test
    fun decodesSupersededBeforeTheirFirstOutputLeaveBothOutputsDecodable() = decoding {
        for (reader in listOf(first, second)) {
            var checks = 0
            assertEquals(Rendered.NOTHING, render(exact(200), reader) { ++checks <= EARLY_CHECKS })
        }
        present(exact(260) to first, exact(261) to second)
    }

    @Test
    fun aCodecThatFailsToStartBesideAnotherLeavesOneCodecForEveryOutput() = decoding(creates = 6, freedCodecs = 1) {
        present(exact(200) to first)
        assertTrue(refusal(exact(201)) is DecodeFailure.CodecUnavailable)
        present(exact(202) to first, exact(203) to second)
    }

    @Test
    fun aCodecThatFailsToStartAloneFailsTheRender() = decoding(creates = 1) {
        assertTrue(refusal(exact(200)) is DecodeFailure.CodecUnavailable)
    }

    @Test
    fun aSourceUnreadableForAnotherOutputFailsWithoutFallingBackToOneCodec() = decoding {
        present(exact(200) to first)
        clip.delete()
        val failure = runCatching { render(exact(201), second) }.exceptionOrNull()
        assertTrue("$failure", failure is DecodeFailure.SourceUnreadable)
        present(continuing(202) to first)
    }

    private fun alternatingWithoutPause(maxImages: Int) = decoding(maxImages = maxImages) {
        val continued = (202..207).map { continuing(it) to readers[it % ALTERNATING_OUTPUTS] }
        present(exact(200) to first, exact(201) to second, *continued.toTypedArray())
    }

    private fun supersededMidway(next: Decoding.() -> List<Pair<DecodeTarget, ImageOutput>>) = decoding {
        present(exact(100) to first)
        var checks = 0
        assertEquals(Rendered.NOTHING, render(exact(200), first) { ++checks <= MIDWAY_CHECKS })
        present(*next().toTypedArray())
    }

    private fun decoding(
        maxCodecs: Int = ALTERNATING_OUTPUTS,
        outputs: Int = ALTERNATING_OUTPUTS,
        maxImages: Int = 2,
        creates: Int? = null,
        freedCodecs: Int = 0,
        block: suspend Decoding.() -> Unit,
    ): Unit = runBlocking {
        TestClip(InspectionClips.LONG_GROUPS).use { clip ->
            val readers = List(outputs) { ImageOutput(maxImages) }
            val codecs = CountingCodecs()
            var freed = 0
            val decoder = FrameDecoder(
                targetContext,
                clip.uri,
                maxCodecs = maxCodecs,
                codecs = codecs,
                freeCodec = { ++freed <= freedCodecs },
            )
            try {
                Decoding(clip, decoder, readers).block()
                decoder.close()
                readers.forEach { it.checkArrivals() }
                creates?.let { assertEquals("Codecs created", it, codecs.created) }
                assertEquals("Codecs freed elsewhere", freedCodecs, freed)
            } finally {
                decoder.close()
                readers.forEach(ImageOutput::close)
            }
        }
    }

    private class CountingCodecs : FrameCodecs by DeviceFrameCodecs {
        var created = 0
            private set

        override fun create(decoder: DeviceDecoder): MediaCodec = DeviceFrameCodecs.create(decoder).also { created++ }
    }

    private class Decoding(val clip: TestClip, val decoder: FrameDecoder, val readers: List<ImageOutput>) {
        private val frames: FrameIndex = clip.frames

        val first: ImageOutput get() = readers[0]

        val second: ImageOutput get() = readers[1]

        fun exact(index: Int): DecodeTarget =
            frames.frame(index).time.let { DecodeTarget(it, frames.keyframeAtOrBefore(it)) }

        fun continuing(index: Int): DecodeTarget = exact(index).copy(presentation = Presentation.KEYFRAME_FIRST)

        suspend fun render(target: DecodeTarget, output: ImageOutput, valid: () -> Boolean = { true }): Rendered {
            val timestamp = System.nanoTime()
            return decoder.render(target, output.surface, timestamp, valid).also {
                if (it != Rendered.NOTHING) output.expect(timestamp)
            }
        }

        suspend fun refusal(target: DecodeTarget): Throwable? {
            val texture = SurfaceTexture(false)
            val surface = Surface(texture).apply { release() }
            try {
                return runCatching { decoder.render(target, surface, System.nanoTime()) { true } }.exceptionOrNull()
            } finally {
                texture.release()
            }
        }

        suspend fun present(vararg steps: Pair<DecodeTarget, ImageOutput>) {
            for ((target, output) in steps) {
                assertEquals("Frame at ${target.time}", Rendered.TARGET, render(target, output))
            }
        }
    }

    private companion object {
        const val EARLY_CHECKS = 3
        const val MIDWAY_CHECKS = 40
    }
}
