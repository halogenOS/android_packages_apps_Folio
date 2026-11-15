// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.ColorMatrix
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProgramSpecTest {
    private val encoding = YuvEncoding(kr = 0.2126, kb = 0.0722, ColorRange.LIMITED)

    private val drawnWith: Map<ProgramSpec, ParameterValues> = mapOf(
        YuvToRgbProgram to YuvToRgbProgram.decoding(encoding, Rotation.DEGREES_90),
        OesToRgbProgram to OesToRgbProgram.values(),
        RgbToYuvPackedProgram to RgbToYuvPackedProgram.encoding(encoding),
        CopyProgram to CopyProgram.copy(flipped = true),
        HdrToSdrProgram to HdrToSdrProgram.mapping(ColorTransfer.ST2084),
        OklabToneProgram to OklabToneProgram.toning(ColorState(), FilterState(), gain = 1f),
        OklabLightnessProgram to OklabLightnessProgram.values(),
        LightnessPrefixProgram.ACROSS to LightnessPrefixProgram.ACROSS.values(),
        LightnessPrefixProgram.DOWN to LightnessPrefixProgram.DOWN.values(),
        LightnessBoxProgram to LightnessBoxProgram.window(radius = 3),
        DetailCombineProgram to DetailCombineProgram.combining(ColorState().with(Adjustment.SHARPNESS, 1_000)),
        GeometryProgram to GeometryProgram.sampling(ProjectiveMatrix.IDENTITY, PixelSize(640, 360)),
        CanvasFillProgram to CanvasFillProgram.filling(CanvasBackground.Blur()),
        BlurProgram.DOWN to BlurProgram.DOWN.blurring(radius = 4),
        BlurProgram.UP to BlurProgram.UP.blurring(radius = 8),
        PlaceProgram to PlaceProgram.placing(CanvasSpec(AspectRatio(9, 16), CanvasMode.FILL, CanvasBackground.Blur())),
        BoxHalvingProgram to BoxHalvingProgram.values(),
        Lanczos3Program to Lanczos3Program.along(Axis.VERTICAL),
        OverlayProgram to OverlayProgram.values(),
    )

    @Test
    fun everyProgramIsDrawnWithAValueForEachOfItsParameters() {
        for ((program, values) in drawnWith) {
            assertEquals(program.name, program.parameters.map { it.name }.toSet(), values.byName().keys)
        }
    }

    @Test
    fun colorConversionsCarryTheirMatrixOffsetAndTurn() {
        val matrix = ColorMatrix(encoding)
        val decoding = YuvToRgbProgram.decoding(encoding, Rotation.DEGREES_270).byName()
        assertEquals(Mat3(matrix.toRgb.map(Double::toFloat)), decoding["conversion"])
        val (luma, blue, red) = matrix.offset.map(Double::toFloat)
        assertEquals(Vec3(luma, blue, red), decoding["offset"])
        val encodingValues = RgbToYuvPackedProgram.encoding(encoding).byName()
        assertEquals(Mat3(matrix.toYuv.map(Double::toFloat)), encodingValues["conversion"])
    }

    @Test
    fun aSolidCanvasBackgroundBindsInRgbaOrder() {
        val values = CanvasFillProgram.filling(CanvasBackground.Solid(Argb(0x7f336699))).byName()
        assertEquals(Vec4(0x33 / 255f, 0x66 / 255f, 0x99 / 255f, 0x7f / 255f), values["background"])
        assertEquals(false, values["fromSource"])
        assertEquals(true, CanvasFillProgram.filling(CanvasBackground.Blur()).byName()["fromSource"])
    }

    @Test
    fun placementCarriesItsModeZoomAndOffsetAsFractions() {
        val canvas = CanvasSpec(
            AspectRatio(9, 16),
            CanvasMode.FILL,
            CanvasBackground.Blur(),
            CanvasPlacement(zoomPerMille = 1_500, offsetX = 2_500, offsetY = -1_000),
        )
        val values = PlaceProgram.placing(canvas).byName()
        assertEquals(CanvasMode.FILL, values["mode"])
        assertEquals(1.5f, values["zoom"])
        assertEquals(Vec2(0.25f, -0.1f), values["offset"])
    }

    @Test
    fun copyingAndResamplingCarryTheirDirection() {
        assertEquals(true, CopyProgram.copy(flipped = true).byName()["flip"])
        assertEquals(false, CopyProgram.copy(flipped = false).byName()["flip"])
        assertEquals(Vec2(1f, 0f), Lanczos3Program.along(Axis.HORIZONTAL).byName()["axis"])
    }

    @Test
    fun toningSetsTheChosenAmountsTheFilterAndTheGainAndLeavesTheRestNeutral() {
        val color = ColorState().with(Adjustment.EXPOSURE, 5_000).with(Adjustment.VIGNETTE, 2_000)
        val values = OklabToneProgram.toning(color, FilterState(FilterStyle.WARM, strength = 2_500), gain = 0.75f)
        val recorded = values.byName()
        assertEquals(0.5f, recorded["exposure"])
        assertEquals(0.2f, recorded["vignette"])
        assertEquals(0f, recorded["contrast"])
        assertEquals(FilterStyle.WARM, recorded["filterStyle"])
        assertEquals(0.25f, recorded["filterStrength"])
        assertEquals(0.75f, recorded["gain"])
        val unfiltered = OklabToneProgram.toning(color = null, filter = null, gain = 1f).byName()
        assertEquals(FilterStyle.ORIGINAL, unfiltered["filterStyle"])
    }

    @Test
    fun theHdrMappingRefusesAnSdrTransfer() {
        assertEquals(ColorTransfer.HLG, HdrToSdrProgram.mapping(ColorTransfer.HLG).byName()["transfer"])
        assertThrows(IllegalArgumentException::class.java) { HdrToSdrProgram.mapping(ColorTransfer.SDR_VIDEO) }
    }

    @Test
    fun valuesRefuseMissingRepeatedAndForeignParameters() {
        assertThrows(IllegalArgumentException::class.java) { CopyProgram.values() }
        assertThrows(IllegalArgumentException::class.java) {
            CopyProgram.values {
                set(CopyProgram.flip, false)
                set(CopyProgram.flip, true)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            CopyProgram.values {
                set(CopyProgram.flip, false)
                set(Lanczos3Program.axis, Vec2(1f, 0f))
            }
        }
    }

    private class Twice : ProgramSpec("twice", VertexShader.QUAD) {
        val frame = sampledTexture("frame")
        val alsoFrame = parameter("frame", ParameterKind.FloatKind)
    }

    @Test
    fun aSpecRefusesTwoUniformsOfOneName() {
        assertThrows(IllegalArgumentException::class.java) { Twice() }
    }
}
