// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux

import android.media.MediaFormat
import java.nio.ByteBuffer
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.media.StageProgress
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.TestClip
import org.halogenos.apps.folio.media.decode.TrackKind
import org.halogenos.apps.folio.media.decode.frame
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.targetContext
import org.halogenos.apps.folio.media.remux.timing.RemuxProofPlan
import org.halogenos.apps.folio.media.remux.timing.decodedFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemuxSpanProofTest {
    @Test
    fun aTrimEndingInsideAGroupIsProvedOnADecoderThatGivesImages() = runBlocking {
        assertTrimIsProved { it }
    }

    @Test
    fun aTrimIsProvedWhenTheDecoderLeavesOutTheContainerStaticHdrInfo() = runBlocking {
        assertTrimIsProved { track ->
            val tagged = MediaFormat(track.format).apply {
                setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, zeroedStaticMetadataType1())
            }
            FileTrack(track.index, tagged, track.samples)
        }
    }

    private suspend fun assertTrimIsProved(containerTrack: (FileTrack) -> FileTrack) {
        TestClip(InspectionClips.LONG_GROUPS).use { clip ->
            val formats = readTrackFormats(targetContext, clip.uri)
            val video = formats.indexOfFirst { TrackKind.of(it) == TrackKind.VIDEO }
            val track = containerTrack(readFileTracks(targetContext, clip.uri, listOf(video)).single())
            val end = clip.frames.frame(TRIMMED_FRAMES).time
            val timeline = ResultTimeline.of(CutPlan(listOf(SourceInterval(SourceTime.START, end))))
            val spans = RemuxProofPlan.source(timeline, track.samples)
            assertTrue("The trim needs a proof", spans.isNotEmpty())
            var proved = 0L

            RemuxSpanProof(targetContext, clip.uri, track, CodecBudget()).prove(spans, StageProgress { proved = it })

            assertEquals(spans.decodedFrames, proved)
        }
    }

    private companion object {
        const val TRIMMED_FRAMES = 10

        const val DESCRIPTOR_ID_BYTES = 1
        const val STATIC_METADATA_TYPE_1_BYTES = 24

        fun zeroedStaticMetadataType1(): ByteBuffer =
            ByteBuffer.allocate(DESCRIPTOR_ID_BYTES + STATIC_METADATA_TYPE_1_BYTES)
    }
}
