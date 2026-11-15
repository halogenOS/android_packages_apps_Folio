// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.ColorMatrix
import org.halogenos.apps.folio.gpu.YuvEncoding

object YuvToRgbProgram : ProgramSpec("yuv_to_rgb", VertexShader.QUAD) {
    val luma = sampledTexture("luma")
    val blueDifference = sampledTexture("blueDifference")
    val redDifference = sampledTexture("redDifference")
    val conversion = parameter("conversion", ParameterKind.Mat3Kind)
    val offset = parameter("offset", ParameterKind.Vec3Kind)
    val quarterTurns = parameter("quarterTurns", ParameterKind.IntKind)

    fun decoding(encoding: YuvEncoding, turn: Rotation): ParameterValues = values {
        val matrix = ColorMatrix(encoding)
        set(conversion, matrix.toRgb.toMat3())
        set(offset, matrix.offset.toVec3())
        set(quarterTurns, turn.quarterTurns)
    }
}

object OesToRgbProgram : ProgramSpec("oes_to_rgb", VertexShader.EXTERNAL_QUAD) {
    val frame = externalTexture("frame")
    val transform = textureTransform("textureTransform")
}

object RgbToYuvPackedProgram : ProgramSpec("rgb_to_yuv_packed", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val conversion = parameter("conversion", ParameterKind.Mat3Kind)
    val offset = parameter("offset", ParameterKind.Vec3Kind)

    fun encoding(encoding: YuvEncoding): ParameterValues = values {
        val matrix = ColorMatrix(encoding)
        set(conversion, matrix.toYuv.toMat3())
        set(offset, matrix.offset.toVec3())
    }
}

object CopyProgram : ProgramSpec("copy", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val flip = parameter("flip", ParameterKind.BoolKind)
    val target = targetSize("targetSize")

    fun copy(flipped: Boolean): ParameterValues = values { set(flip, flipped) }
}
