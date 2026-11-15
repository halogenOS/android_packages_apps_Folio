// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.geometry.Framing
import org.halogenos.apps.folio.edit.geometry.GeometryOp
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.geometry.toRecipe
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat

data class OutputGeometry(
    val frame: PixelSize,
    val rotationHint: Rotation,
    val content: PixelSize = rotationHint.turn(frame),
    val display: PixelSize = rotationHint.turn(frame),
) {
    companion object {
        private const val SMALLEST_SHORT_SIDE = 2

        fun of(video: TrackFormat.Video) =
            OutputGeometry(video.size, video.rotation, content = video.displaySize, display = video.displaySize)

        fun resolve(
            video: TrackFormat.Video,
            framing: Framing = Framing(),
            shortSide: ShortSide? = null,
            alignment: FrameAlignment = FrameAlignment.EVEN,
        ): OutputGeometry {
            val recipe = framing.operations.toRecipe()
            val content = ProjectiveGeometry.create(video.displaySize.width, video.displaySize.height, recipe)
                .let { PixelSize(it.width, it.height) }
            if (rotatesByHintOnly(framing, shortSide)) {
                val hint = video.rotation + recipe.rotation
                return OutputGeometry(alignment.align(video.size), hint, content = content, display = content)
            }
            val base = framing.canvas?.let { content.withAspectOf(it) } ?: content
            val requested = shortSide?.let { base.scaledToShortSide(it) } ?: base
            return OutputGeometry(alignment.align(requested), Rotation.DEGREES_0, content = content)
        }

        fun rotatesByHintOnly(framing: Framing, shortSide: ShortSide?): Boolean =
            framing.canvas == null && shortSide == null && framing.operations.all { it is GeometryOp.Turn }

        private fun PixelSize.withAspectOf(canvas: CanvasSpec): PixelSize {
            fun stretched(along: Int, across: Int) =
                (shortSide.toDouble() * along / across).roundToInt().coerceAtLeast(1)
            val aspect = canvas.aspect
            return if (aspect.wide) {
                PixelSize(stretched(aspect.width, aspect.height), shortSide)
            } else {
                PixelSize(shortSide, stretched(aspect.height, aspect.width))
            }
        }

        private fun PixelSize.scaledToShortSide(target: ShortSide): PixelSize {
            val scale = target.pixels.coerceAtLeast(SMALLEST_SHORT_SIDE).toDouble() / shortSide
            fun side(value: Int) = (value * scale / 2).roundToInt().coerceAtLeast(1) * 2
            return PixelSize(side(width), side(height))
        }
    }
}
