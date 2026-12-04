// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.engine.export.ASSET_BYTES
import org.halogenos.apps.folio.engine.export.FRAMES_PER_SYNC
import org.halogenos.apps.folio.engine.export.FRAME_US
import org.halogenos.apps.folio.engine.export.SAMPLE_BYTES
import org.halogenos.apps.folio.engine.export.exportPlan
import org.halogenos.apps.folio.engine.export.originalSettings
import org.halogenos.apps.folio.engine.export.sourceFacts
import org.halogenos.apps.folio.engine.export.trimmedCuts
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportEstimateTest {
    private val facts = sourceFacts()

    @Test
    fun aCopyIsAsLargeAsTheSourceFile() {
        val request = RenderRequest(facts.identity, exportPlan(facts), RenderedKind.VIDEO)
        val estimate = ExportEstimate.of(request, facts, MP4)

        assertEquals(ExportRoute.COPY, estimate.route)
        assertEquals(ByteSize(ASSET_BYTES), estimate.size)
    }

    @Test
    fun aRemuxAddsTheCopiedVideoSamplesToTheEncodedAudio() {
        val start = FRAMES_PER_SYNC * FRAME_US
        val plan = exportPlan(facts, trimmedCuts(facts, start, facts.duration.us))
        val estimate = ExportEstimate.of(RenderRequest(facts.identity, plan, RenderedKind.VIDEO), facts, MP4)
        val audio = SizeEstimate.encoded(plan.timeline.duration, listOf(SOURCE_AUDIO_RATE))

        assertEquals(ExportRoute.REMUX, estimate.route)
        assertEquals(audio + ByteSize(FRAMES_PER_SYNC * SAMPLE_BYTES.toLong()), estimate.size)
    }

    @Test
    fun anEncodeUsesTheResolvedVideoRateAndTheSourceAudioRate() {
        val rate = BitRate(3_000_000)
        val plan = exportPlan(facts, settings = originalSettings(facts).copy(videoBitrate = rate))
        val estimate = ExportEstimate.of(RenderRequest(facts.identity, plan, RenderedKind.VIDEO), facts, MP4)

        assertEquals(SizeEstimate.encoded(facts.duration, listOf(rate, SOURCE_AUDIO_RATE)), estimate.size)
    }

    @Test
    fun aRemuxWithoutAudioIsAsLargeAsTheCopiedVideoSamples() {
        val silent = sourceFacts(audio = false)
        val plan = exportPlan(silent, trimmedCuts(silent, FRAMES_PER_SYNC * FRAME_US, silent.duration.us))
        val estimate = ExportEstimate.of(RenderRequest(silent.identity, plan, RenderedKind.VIDEO), silent, MP4)

        assertEquals(ExportRoute.REMUX, estimate.route)
        assertEquals(ByteSize(FRAMES_PER_SYNC * SAMPLE_BYTES.toLong()), estimate.size)
    }

    @Test
    fun anEncodeWithoutAudioUsesOnlyTheVideoRate() {
        val silent = sourceFacts(audio = false)
        val rate = BitRate(3_000_000)
        val plan = exportPlan(silent, settings = originalSettings(silent).copy(videoBitrate = rate))
        val estimate = ExportEstimate.of(RenderRequest(silent.identity, plan, RenderedKind.VIDEO), silent, MP4)

        assertEquals(SizeEstimate.encoded(silent.duration, listOf(rate)), estimate.size)
    }

    @Test
    fun noEncodedTrackTakesNoBytes() {
        assertEquals(ByteSize.ZERO, SizeEstimate.encoded(MediaDuration(3_000_000), emptyList()))
    }

    @Test
    fun encodedSizesAddOnePercentOfContainerOverhead() {
        val halfSecond = MediaDuration(500_000)
        val payload = 2_000_000L / Byte.SIZE_BITS / 2

        assertEquals(
            ByteSize(payload + payload / 100),
            SizeEstimate.encoded(halfSecond, listOf(BitRate(1_000_000), BitRate(1_000_000))),
        )
    }

    private companion object {
        val MP4 = SourceContainer.MP4
        val SOURCE_AUDIO_RATE = BitRate(128_000)
    }
}
