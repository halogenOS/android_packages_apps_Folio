// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.testing.AAC
import org.halogenos.apps.folio.edit.testing.samples
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.videoFormat
import org.halogenos.apps.folio.edit.testing.videoTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceFactsTest {
    private val durationUs = 100_000L
    private val duration = MediaDuration(durationUs)
    private val video = videoTrack(durationUs, samples(longArrayOf(0, 66_000, 33_000, 33_000, -20_000, 100_000)))
    private val opus = MimeType("audio/opus")

    private fun audio(mime: MimeType = AAC, encrypted: Boolean = false, bitRate: Int = 128_000) =
        SourceTrack(
            TrackFormat.Audio(mime, duration, BitRate(bitRate.toLong()), sampleRate = 48_000, channelCount = 2),
            samples(longArrayOf(0, 21_333, 42_666), size = 300, encrypted = encrypted),
        )

    private fun other(content: OtherContent) =
        SourceTrack(
            TrackFormat.Other(MimeType("application/octet-stream"), duration, bitRate = null, content),
            samples(longArrayOf(0, 50_000)),
        )

    private fun facts(vararg tracks: SourceTrack, assetLength: Long? = 4_096) =
        SourceFacts(SourceIdentity("source"), assetLength, tracks.toList())

    private fun FrameIndex.times(): List<Long> =
        generateSequence(at(SourceTime.START)) { frame -> adjacent(frame, FrameStep.NEXT).takeIf { it != frame } }
            .map { it.time.us }
            .toList()

    @Test
    fun `the frames are the video times that present sorted and each once`() {
        val facts = facts(video)
        assertEquals(duration, facts.duration)
        assertEquals(listOf(0L, 33_000L, 66_000L), facts.frames.times())
        assertEquals(listOf(0L, 66_000L, 33_000L, 33_000L, -20_000L, 100_000L), facts.tracks[0].samples.times)
    }

    @Test
    fun `the frames keep the sync times of the video track`() {
        val synced = videoTrack(durationUs, samples(longArrayOf(33_000, 0, 66_000), syncTimes = longArrayOf(33_000, 0)))
        val keyframes = facts(synced).frames.keyframes(SourceTime.START, through = source(durationUs))
        assertEquals(listOf(source(0), source(33_000)), keyframes)
    }

    @Test
    fun `the first video track is the one the editor shows`() {
        val facts = facts(audio(), video, videoTrack(durationUs * 2, samples(longArrayOf(0, 10_000))))
        assertEquals(1, facts.videoIndex)
        assertEquals(duration, facts.duration)
        assertEquals(3, facts.frames.count)
    }

    @Test
    fun `the shown video track is found by index when another video track is equal`() {
        val facts = facts(video, videoTrack(durationUs, samples(longArrayOf(0, 50_000))))
        assertEquals(0, facts.videoIndex)
        assertEquals(3, facts.frames.count)
    }

    @Test
    fun `a source needs a video track with a duration`() {
        assertThrows(IllegalArgumentException::class.java) { facts(audio()) }
        val withoutDuration = SourceTrack(videoFormat(null), samples(longArrayOf(0)))
        assertThrows(IllegalArgumentException::class.java) { facts(withoutDuration) }
    }

    @Test
    fun `every audio track is kept in extractor order`() {
        val facts = facts(video, audio(), audio(mime = opus))
        assertTrue(facts.hasAudio)
        assertEquals(listOf(AAC, opus), facts.audio.map { it.mime })
        assertEquals(facts.tracks[1].samples, facts.tracks[2].samples)
        assertNull(facts.saveBlocker)
    }

    @Test
    fun `a video without audio has no audio`() {
        assertFalse(facts(video).hasAudio)
    }

    @Test
    fun `timed metadata lets the result be saved`() {
        assertNull(facts(video, audio(), other(OtherContent.TIMED_METADATA)).saveBlocker)
    }

    @Test
    fun `subtitles and unknown tracks block saving`() {
        assertEquals(UnsupportedContent.SUBTITLES, facts(video, other(OtherContent.SUBTITLES)).saveBlocker)
        assertEquals(UnsupportedContent.OTHER_TRACK, facts(video, other(OtherContent.UNKNOWN)).saveBlocker)
    }

    @Test
    fun `an encrypted sample blocks saving before any other reason`() {
        val facts = facts(video, other(OtherContent.SUBTITLES), audio(encrypted = true))
        assertEquals(UnsupportedContent.ENCRYPTED, facts.saveBlocker)
    }

    @Test
    fun `a file matches the facts only with the same length and the same track formats`() {
        val facts = facts(video, audio())
        val formats = facts.tracks.map { it.format }
        val louder = audio(bitRate = 256_000).format
        assertTrue(facts.matches(4_096, formats))
        assertFalse(facts.matches(4_097, formats))
        assertFalse(facts.matches(null, formats))
        assertFalse(facts.matches(4_096, listOf(formats[0], louder)))
        assertFalse(facts.matches(4_096, formats.take(1)))
        assertFalse(facts.matches(4_096, formats + formats[1]))
    }

    @Test
    fun `decoded colour does not replace the container format used for source matching`() {
        val source = facts(video, audio())
        val container = source.tracks.map { it.format }
        val decoded = source.video.copy(
            layout = DecodedLayout.TEN_BIT_420,
            color = ColorDescription(ColorStandard.BT2020, ColorRange.LIMITED, ColorTransfer.ST2084),
        )
        val enriched = source.withDecodedVideo(decoded)
        assertEquals(decoded, enriched.video)
        assertTrue(enriched.video.hdr)
        assertTrue(enriched.matches(4_096, container))
        assertFalse(enriched.matches(4_096, listOf(decoded, container[1])))
    }

    @Test
    fun `a file of unknown length matches facts of unknown length`() {
        val unknown = facts(video, assetLength = null)
        assertTrue(unknown.matches(null, listOf(video.format)))
        assertFalse(unknown.matches(4_096, listOf(video.format)))
    }

    @Test
    fun `facts are equal when what was read is equal`() {
        assertEquals(facts(video, audio()), facts(video, audio()))
        assertEquals(facts(video, audio()).hashCode(), facts(video, audio()).hashCode())
        assertNotEquals(facts(video, audio()), facts(video, audio(encrypted = true)))
    }
}
