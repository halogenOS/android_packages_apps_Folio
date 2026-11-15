// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.color

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.decoded
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.passes
import org.halogenos.apps.folio.edit.testing.passesAt
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.toFixedPoint
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.DetailPass
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val video = VideoDocument(cutsOf(seconds(10)))
    private val part = EditScope.Part(sourceSpan(seconds(4), seconds(10)))
    private val exposed = ColorState().with(Adjustment.EXPOSURE, 2_000)
    private val warmer = ColorState().with(Adjustment.WARMTH, -3_000)

    private fun plan(document: VideoDocument) = facts.plan(document, ColorModule)

    private fun VideoDocument.split(atSeconds: Long): VideoDocument =
        split(cuts.splitAt(facts.frames, source(seconds(atSeconds))) as SplitResult.Splits)

    @Test
    fun `fixed point values validate their own ranges and round half away from zero`() {
        assertEquals(1, 0.00005f.toFixedPoint(Adjustment.EXPOSURE.fixedRange))
        assertEquals(-1, (-0.00005f).toFixedPoint(Adjustment.EXPOSURE.fixedRange))
        assertEquals(0, 0.000049f.toFixedPoint(Adjustment.EXPOSURE.fixedRange))
        assertEquals(5_000, 2f.toFixedPoint(Adjustment.BRIGHTNESS.fixedRange))
        assertEquals(0, Adjustment.VIGNETTE.fixedRange.first)
        assertThrows(IllegalArgumentException::class.java) { ColorState().with(Adjustment.BRIGHTNESS, 5_001) }
        assertThrows(IllegalArgumentException::class.java) { ColorState(mapOf(Adjustment.EXPOSURE to 0)) }
    }

    @Test
    fun `state round trips every control exactly and rejects unknown or invalid values`() {
        val extremes = Adjustment.entries.fold(ColorState()) { state, adjustment ->
            val range = adjustment.fixedRange
            state.with(adjustment, if (range.first < 0) range.first else range.last)
        }
        assertEquals(extremes, ColorModule.roundTripped(extremes))
        val invalid = listOf(
            buildJsonObject { put("values", buildJsonObject { put("unknown", 1) }) },
            buildJsonObject { put("values", buildJsonObject { put("brightness", 5_001) }) },
            buildJsonObject { put("values", buildJsonObject { put("exposure", 0) }) },
            buildJsonObject { put("values", buildJsonObject { put("exposure", 0.5) }) },
            buildJsonObject { put("values", buildJsonObject {}); put("extra", JsonPrimitive(1)) },
        )
        for (json in invalid) {
            assertThrows(json.toString(), IllegalArgumentException::class.java) { ColorModule.decoded(json) }
        }
    }

    @Test
    fun `a neutral state adds no pass and an adjusted state adds one tone pass`() {
        assertTrue(plan(video).video.pixelIdentity)
        val state = ColorState().with(Adjustment.EXPOSURE, 2_500).with(Adjustment.VIGNETTE, 8_000)
        assertEquals(listOf(TonePass(color = state)), plan(video.with(ColorModule, EditScope.Whole, state)).passes)
    }

    @Test
    fun `detail values add a detail pass after the tone pass`() {
        val sharp = ColorState().with(Adjustment.SHARPNESS, 5_000)
        assertEquals(listOf(DetailPass(sharp)), plan(video.with(ColorModule, EditScope.Whole, sharp)).passes)
        val both = sharp.with(Adjustment.EXPOSURE, 1_000)
        assertEquals(
            listOf(TonePass(color = both), DetailPass(both)),
            plan(video.with(ColorModule, EditScope.Whole, both)).passes,
        )
    }

    @Test
    fun `a part uses its own state and the other part uses the whole state`() {
        val document = video.split(4)
            .with(ColorModule, EditScope.Whole, exposed)
            .with(ColorModule, part, warmer)
        val segments = plan(document).video.segments
        val expected = listOf(listOf(TonePass(color = exposed)), listOf(TonePass(color = warmer)))
        assertEquals(expected, segments.map { it.passes })
    }

    @Test
    fun `a removed part keeps its own adjustment on the source clock`() {
        val document = video.split(4)
            .with(ColorModule, EditScope.Whole, exposed)
            .with(ColorModule, part, warmer)
        val removed = document.copy(cuts = document.cuts.removing(part.source))
        assertEquals(warmer, removed.modules[ColorModule, part])
        assertEquals(document, removed.copy(cuts = removed.cuts.restore(part.source)))
        val rendered = plan(removed).video
        assertEquals(listOf(TonePass(color = exposed)), rendered.segments.passesAt(result(seconds(1))))
        assertEquals(listOf(TonePass(color = warmer)), rendered.sourceSegments.passesAt(source(seconds(5))))
    }

    @Test
    fun `an estimate replaces only the estimated values and resets brightness`() {
        val current = ColorState()
            .with(Adjustment.CONTRAST, 2_000)
            .with(Adjustment.BRIGHTNESS, 1_000)
            .with(Adjustment.SHARPNESS, 3_000)
            .with(Adjustment.SHADOWS, 4_000)
        val estimate = ColorState()
            .with(Adjustment.EXPOSURE, 1_235)
            .with(Adjustment.HIGHLIGHTS, -2_000)
            .with(Adjustment.VIBRANCE, 1_200)
            .with(Adjustment.WARMTH, 500)
            .with(Adjustment.TINT, -500)
            .with(Adjustment.CONTRAST, 9_000)
        val expected = mapOf(
            Adjustment.EXPOSURE to 1_235,
            Adjustment.HIGHLIGHTS to -2_000,
            Adjustment.VIBRANCE to 1_200,
            Adjustment.WARMTH to 500,
            Adjustment.TINT to -500,
            Adjustment.CONTRAST to 2_000,
            Adjustment.SHARPNESS to 3_000,
        )
        assertEquals(expected, current.withEstimate(estimate).values)
    }

    @Test
    fun `an estimate goes into the part it was made for`() {
        val changed = video.split(4).split(7)
        val estimate = ColorState().with(Adjustment.EXPOSURE, 5_000)
        val shown = EditScope.Part(sourceSpan(seconds(4), seconds(7)))
        val estimated = changed.withEstimatedColor(shown, estimate)
        assertEquals(5_000, estimated.modules.effective(ColorModule, shown)[Adjustment.EXPOSURE])
        assertEquals(ColorState(), estimated.modules.effective(ColorModule, EditScope.Whole))
    }

    @Test
    fun `an estimate for a part a later split divided is refused`() {
        val changed = video.split(4).split(7)
        val estimate = ColorState().with(Adjustment.EXPOSURE, 5_000)
        assertThrows(IllegalArgumentException::class.java) { changed.withEstimatedColor(part, estimate) }
    }
}
