// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.fromFixedPoint
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.halogenos.apps.folio.edit.render.Axis

object GeometryProgram : ProgramSpec("geometry", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val sourceFromOutput = parameter("sourceFromOutput", ParameterKind.Mat3Kind)
    val sourceSize = parameter("sourceSize", ParameterKind.Vec2Kind)

    fun sampling(outputToSource: ProjectiveMatrix, source: PixelSize): ParameterValues = values {
        set(sourceFromOutput, rowMajorToMat3(outputToSource.values))
        set(sourceSize, Vec2(source.width.toFloat(), source.height.toFloat()))
    }
}

object CanvasFillProgram : ProgramSpec("canvas_fill", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val target = targetSize("targetSize")
    val background = parameter("background", ParameterKind.Vec4Kind)
    val fromSource = parameter("fromSource", ParameterKind.BoolKind)

    private const val CHANNEL_MAX = 255f
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val ALPHA_SHIFT = 24
    private const val CHANNEL_MASK = 0xff

    fun filling(fill: CanvasBackground): ParameterValues = values {
        when (fill) {
            is CanvasBackground.Blur -> {
                set(fromSource, true)
                set(background, Vec4(0f, 0f, 0f, 0f))
            }
            is CanvasBackground.Solid -> {
                val argb = fill.color.value
                fun channel(shift: Int) = (argb ushr shift and CHANNEL_MASK) / CHANNEL_MAX
                set(fromSource, false)
                set(background, Vec4(channel(RED_SHIFT), channel(GREEN_SHIFT), channel(0), channel(ALPHA_SHIFT)))
            }
        }
    }
}

class BlurProgram internal constructor(name: String) : ProgramSpec(name, VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val target = targetSize("targetSize")
    val radius = parameter("radius", ParameterKind.IntKind)

    fun blurring(radius: Int): ParameterValues {
        require(radius > 0) { "A blur reaches at least one pixel, not $radius" }
        return values { set(this@BlurProgram.radius, radius) }
    }

    companion object {
        val DOWN = BlurProgram("blur_down")
        val UP = BlurProgram("blur_up")
    }
}

object PlaceProgram : ProgramSpec("place", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val background = sampledTexture("background")
    val target = targetSize("targetSize")
    val mode = parameter("mode", choiceKind<CanvasMode>())
    val zoom = parameter("zoom", ParameterKind.FloatKind)
    val offset = parameter("offset", ParameterKind.Vec2Kind)

    fun placing(canvas: CanvasSpec): ParameterValues = values {
        val placement = canvas.placement
        set(mode, canvas.mode)
        set(zoom, placement.zoomPerMille.toFloat() / CanvasPlacement.UNZOOMED_PER_MILLE)
        set(offset, Vec2(placement.offsetX.fromFixedPoint(), placement.offsetY.fromFixedPoint()))
    }
}

object BoxHalvingProgram : ProgramSpec("box_halving", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val target = targetSize("targetSize")
}

object Lanczos3Program : ProgramSpec("lanczos3", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val axis = parameter("axis", ParameterKind.Vec2Kind)
    val target = targetSize("targetSize")

    fun along(direction: Axis): ParameterValues = values {
        val unit = when (direction) {
            Axis.HORIZONTAL -> Vec2(1f, 0f)
            Axis.VERTICAL -> Vec2(0f, 1f)
        }
        set(axis, unit)
    }
}

object OverlayProgram : ProgramSpec("overlay", VertexShader.QUAD) {
    val frame = sampledTexture("frame")
    val annotations = sampledTexture("annotations")
}
