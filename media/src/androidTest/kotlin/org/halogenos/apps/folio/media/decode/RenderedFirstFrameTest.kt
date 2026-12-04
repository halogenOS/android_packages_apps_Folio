// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaCodecList
import android.media.MediaFormat
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderedFirstFrameTest {
    @Test
    fun aSurfaceProbeSettlesOnTheDecoderThatAPlaneProbeChoosesForAClipEveryDecoderReads() = runBlocking {
        TestClip(InspectionClips.INSPECTION).use { clip ->
            val track = clip.videoTrack()
            val budget = CodecBudget()

            val surface = budget.probeDecoder(targetContext, clip.uri, track, ProbeOutput.SURFACE)
            val plane = budget.probeDecoder(targetContext, clip.uri, track, ProbeOutput.PLANE)

            assertEquals(plane.decoder, surface.decoder)
        }
    }

    @Test
    fun everyPlatformSoftwareDecoderDeliversItsRenderedFirstFrameToTheSurface() = runBlocking {
        TestClip(InspectionClips.INSPECTION).use { clip ->
            val track = clip.videoTrack()
            val budget = CodecBudget()
            val decoders = platformSoftwareDecoders(checkNotNull(track.format.getString(MediaFormat.KEY_MIME)))
            assertTrue("The platform lists a software decoder for the clip", decoders.isNotEmpty())

            decoders.forEach { decoder ->
                val first = budget.firstDecodedFrame(
                    targetContext,
                    clip.uri,
                    track,
                    ProbeOutput.SURFACE,
                    DecoderOutput.Images,
                    candidate = decoder,
                )

                assertEquals(decoder.name, track.format.videoFormat().size, first.format.videoFormat().size)
                track.format.checkDecodedContent(first.format, first.color)
            }
        }
    }

    @Test
    fun aSurfaceThatReceivesNoFrameRejectsTheDecoderInsteadOfWaiting() {
        val decoder = DeviceDecoder("c2.android.avc.decoder", instances = 1)

        DataSpaceSurface.open(SIZE).use { surface ->
            assertThrows(DecodeFailure.WithoutImage::class.java) {
                runBlocking { surface.dataSpaceRendered(decoder) {} }
            }
        }
    }

    @Test
    fun checkingAResultEncodedFromASurfaceReachesEveryFrameAfterTheRenderedFirstFrame() = runBlocking {
        TestClip(InspectionClips.INSPECTION).use { clip ->
            val track = clip.videoTrack()
            val reached = mutableListOf<Long>()

            CodecBudget().checkDecodedResult(
                targetContext,
                clip.uri,
                track,
                expected = track.format,
                encodedFrom = EncoderInput.SURFACE,
                hdr10Plus = Hdr10PlusCheck(forwarded = emptyMap()) { reached += it },
            )

            assertEquals((0 until clip.frames.count).map { clip.frames[it].time.us.coerceAtLeast(0) }, reached)
        }
    }

    private fun platformSoftwareDecoders(mime: String): List<DeviceDecoder> =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { info -> !info.isEncoder && !info.isAlias && info.name.startsWith(PLATFORM_SOFTWARE_PREFIX) }
            .mapNotNull { info ->
                val type = info.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) }
                type?.let { DeviceDecoder(info.name, info.getCapabilitiesForType(it).maxSupportedInstances) }
            }

    private companion object {
        const val PLATFORM_SOFTWARE_PREFIX = "c2.android."
        val SIZE = PixelSize(width = 64, height = 64)
    }
}
