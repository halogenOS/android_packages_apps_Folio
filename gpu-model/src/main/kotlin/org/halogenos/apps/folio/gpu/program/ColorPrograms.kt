// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.video.ColorTransfer

object HdrToSdrProgram : ProgramSpec("hdr_to_sdr", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val transfer = parameter("transfer", choiceKind<ColorTransfer>())

    fun mapping(transfer: ColorTransfer): ParameterValues {
        require(transfer.hdr) { "$transfer is no HDR transfer" }
        return values { set(this@HdrToSdrProgram.transfer, transfer) }
    }
}

object OklabToneProgram : ProgramSpec("oklab_tone", VertexShader.QUAD, listOf(ShaderInclude.OKLAB)) {
    val frame = sampledTexture("frame")
    val target = targetSize("targetSize")
    val gain = parameter("gain", ParameterKind.FloatKind)
    val filterStyle = parameter("filterStyle", choiceKind<FilterStyle>())
    val filterStrength = parameter("filterStrength", ParameterKind.FloatKind)
    private val exposure = parameter("exposure", ParameterKind.FloatKind)
    private val brilliance = parameter("brilliance", ParameterKind.FloatKind)
    private val highlights = parameter("highlights", ParameterKind.FloatKind)
    private val shadows = parameter("shadows", ParameterKind.FloatKind)
    private val contrast = parameter("contrast", ParameterKind.FloatKind)
    private val brightness = parameter("brightness", ParameterKind.FloatKind)
    private val blackPoint = parameter("blackPoint", ParameterKind.FloatKind)
    private val saturation = parameter("saturation", ParameterKind.FloatKind)
    private val vibrance = parameter("vibrance", ParameterKind.FloatKind)
    private val warmth = parameter("warmth", ParameterKind.FloatKind)
    private val tint = parameter("tint", ParameterKind.FloatKind)
    private val vignette = parameter("vignette", ParameterKind.FloatKind)

    private val Adjustment.uniform: Parameter<Float>?
        get() = when (this) {
            Adjustment.EXPOSURE -> exposure
            Adjustment.BRILLIANCE -> brilliance
            Adjustment.HIGHLIGHTS -> highlights
            Adjustment.SHADOWS -> shadows
            Adjustment.CONTRAST -> contrast
            Adjustment.BRIGHTNESS -> brightness
            Adjustment.BLACK_POINT -> blackPoint
            Adjustment.SATURATION -> saturation
            Adjustment.VIBRANCE -> vibrance
            Adjustment.WARMTH -> warmth
            Adjustment.TINT -> tint
            Adjustment.VIGNETTE -> vignette
            Adjustment.SHARPNESS, Adjustment.DEFINITION, Adjustment.NOISE_REDUCTION -> null
        }

    fun toning(color: ColorState?, filter: FilterState?, gain: Float): ParameterValues = values {
        Adjustment.entries.forEach { adjustment ->
            adjustment.uniform?.let { set(it, color?.amount(adjustment) ?: 0f) }
        }
        val look = filter ?: FilterState()
        set(filterStyle, look.style)
        set(filterStrength, look.strengthValue)
        set(this@OklabToneProgram.gain, gain)
    }
}

object OklabLightnessProgram :
    ProgramSpec("oklab_lightness", VertexShader.QUAD, listOf(ShaderInclude.OKLAB, ShaderInclude.LIGHTNESS_SUM)) {
    val frame = sampledTexture("frame")
}

class LightnessPrefixProgram internal constructor(name: String) :
    ProgramSpec(name, VertexShader.QUAD, listOf(ShaderInclude.LIGHTNESS_SUM)) {
    val frame = sampledTexture("frame")

    companion object {
        val ACROSS = LightnessPrefixProgram("lightness_prefix_across")
        val DOWN = LightnessPrefixProgram("lightness_prefix_down")
    }
}

object LightnessBoxProgram : ProgramSpec("lightness_box", VertexShader.QUAD, listOf(ShaderInclude.LIGHTNESS_SUM)) {
    val frame = sampledTexture("frame")
    val radius = parameter("radius", ParameterKind.IntKind)
    val target = targetSize("targetSize")

    fun window(radius: Int): ParameterValues = values { set(this@LightnessBoxProgram.radius, radius) }
}

object DetailCombineProgram :
    ProgramSpec("detail_combine", VertexShader.QUAD, listOf(ShaderInclude.OKLAB, ShaderInclude.LIGHTNESS_SUM)) {
    val source = sampledTexture("source")
    val fine = sampledTexture("fine")
    val broad = sampledTexture("broad")
    val sharpness = parameter("sharpness", ParameterKind.FloatKind)
    val definition = parameter("definition", ParameterKind.FloatKind)
    val noiseReduction = parameter("noiseReduction", ParameterKind.FloatKind)

    fun combining(color: ColorState): ParameterValues = values {
        set(sharpness, color.amount(Adjustment.SHARPNESS))
        set(definition, color.amount(Adjustment.DEFINITION))
        set(noiseReduction, color.amount(Adjustment.NOISE_REDUCTION))
    }
}
