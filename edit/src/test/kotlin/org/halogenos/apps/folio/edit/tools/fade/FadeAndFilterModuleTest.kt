// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.fade

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.decoded
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.passes
import org.halogenos.apps.folio.edit.testing.passesAt
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.edit.video.Fades
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FadeAndFilterModuleTest {
    private val facts = videoFacts(everySecond(2), seconds(2))
    private val video = VideoDocument(cutsOf(seconds(2)))
    private val longFacts = videoFacts(everySecond(10), seconds(10))

    private fun plan(document: VideoDocument) = facts.plan(document, ColorModule, FilterModule, FadeModule)

    private fun fade(inUs: Long = 0, outUs: Long = 0) = FadeState(Fades(MediaDuration(inUs), MediaDuration(outUs)))

    @Test
    fun `a fade round trips and sets each end alone`() {
        val state = fade(inUs = 100_000, outUs = seconds(3))
        assertEquals(state, FadeModule.roundTripped(state))
        assertEquals(setOf(ScopeKind.WHOLE), FadeModule.scopes)
        assertEquals(MediaDuration(100_000), state[FadeEnd.IN])
        assertEquals(fade(inUs = 100_000), state.with(FadeEnd.OUT, MediaDuration.ZERO))
    }

    @Test
    fun `a stored fade needs both ends and no other key`() {
        val fadeIn = buildJsonObject { put("fadeIn", 1) }
        assertThrows(IllegalArgumentException::class.java) {
            FadeModule.decoded(buildJsonObject { put("fades", fadeIn) })
        }
        val extra = buildJsonObject {
            put("fadeIn", 1)
            put("fadeOut", 1)
            put("fadeMid", 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FadeModule.decoded(buildJsonObject { put("fades", extra) })
        }
    }

    @Test
    fun `fades clamp to the result duration and fuse with colour`() {
        val color = ColorState().with(Adjustment.EXPOSURE, 2_000)
        val document = video
            .with(FadeModule, EditScope.Whole, fade(inUs = seconds(3), outUs = seconds(3)))
            .with(ColorModule, EditScope.Whole, color)
        val clamped = Fades(MediaDuration.ofSeconds(2), MediaDuration.ZERO)
        assertEquals(listOf(TonePass(color = color, fades = clamped)), plan(document).passes)
    }

    @Test
    fun `a removed part keeps its adjustment and the result keeps the fade`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(10)))
        val warmer = ColorState().with(Adjustment.WARMTH, -3_000)
        val document = VideoDocument(cutsOf(seconds(10)).splitting(seconds(4)))
            .with(FadeModule, EditScope.Whole, fade(inUs = seconds(1)))
            .with(ColorModule, part, warmer)
        val removed = document.copy(cuts = document.cuts.removing(part.source))
        val rendered = longFacts.plan(removed, ColorModule, FadeModule).video
        val fadeIn = Fades(fadeIn = MediaDuration.ofSeconds(1))
        val inRemovedPart = rendered.sourceSegments.passesAt(source(seconds(5)))
        assertEquals(listOf(TonePass(color = warmer, fades = fadeIn)), inRemovedPart)
        assertEquals(listOf(TonePass(fades = fadeIn)), rendered.segments.single().passes)
    }

    @Test
    fun `neutral filters keep their values without rendering`() {
        assertFalse(FilterState(FilterStyle.WARM, 0).renders)
        assertFalse(FilterState(strength = 5_000).renders)
        assertTrue(FilterState(FilterStyle.WARM, 1).renders)
        val cool = video.with(FilterModule, EditScope.Whole, FilterState(FilterStyle.COOL, 0))
        assertTrue(plan(cool).video.pixelIdentity)
        assertEquals(FilterState(FilterStyle.ORIGINAL, 4_321), FilterModule.roundTripped(FilterState(strength = 4_321)))
    }

    @Test
    fun `every filter round trips and an unknown style is refused`() {
        for (style in FilterStyle.entries) {
            val state = FilterState(style, 4_321)
            assertEquals(state, FilterModule.roundTripped(state))
        }
        assertEquals(0.4321f, FilterState(strength = 4_321).strengthValue, 0f)
        assertThrows(IllegalArgumentException::class.java) { FilterState(strength = 10_001) }
        assertThrows(IllegalArgumentException::class.java) {
            FilterModule.decoded(
                buildJsonObject {
                    put("style", "sepia")
                    put("strength", 1)
                },
            )
        }
    }

    @Test
    fun `colour and filter fuse into one tone pass`() {
        val color = ColorState().with(Adjustment.EXPOSURE, 2_500)
        val filter = FilterState(FilterStyle.VIVID, 7_500)
        val document = video
            .with(ColorModule, EditScope.Whole, color)
            .with(FilterModule, EditScope.Whole, filter)
        assertEquals(listOf(TonePass(color, filter)), plan(document).passes)
    }
}
