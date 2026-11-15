// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.video.Rotation

sealed interface GeometryOp : FramingEdit {
    fun addedTo(recipe: GeometryRecipe): GeometryRecipe

    override fun applyTo(framing: Framing): Framing = framing.copy(operations = framing.operations + this)

    data class Crop(val region: CropRegion) : GeometryOp {
        override fun addedTo(recipe: GeometryRecipe): GeometryRecipe = recipe.copy(crop = region)
    }

    data class Turn(val rotation: Rotation) : GeometryOp {
        init {
            require(rotation != Rotation.DEGREES_0) { "A turn turns the frame" }
        }

        override fun addedTo(recipe: GeometryRecipe): GeometryRecipe =
            recipe.copy(rotation = recipe.rotation + rotation)
    }

    data class Flip(val horizontal: Boolean, val vertical: Boolean) : GeometryOp {
        init {
            require(horizontal || vertical) { "A flip flips an axis" }
        }

        override fun addedTo(recipe: GeometryRecipe): GeometryRecipe =
            recipe.copy(
                flipHorizontal = recipe.flipHorizontal xor horizontal,
                flipVertical = recipe.flipVertical xor vertical,
            )
    }

    data class Straighten(val centiDegrees: Int) : GeometryOp {
        init {
            require(centiDegrees in CropAdjustment.STRAIGHTEN.range && centiDegrees != 0) { "Invalid straighten angle" }
        }

        override fun addedTo(recipe: GeometryRecipe): GeometryRecipe =
            recipe.copy(straightenDegrees = centiDegrees / CENTI)

        private companion object {
            const val CENTI = 100.0
        }
    }

    data class Perspective(val horizontal: Int, val vertical: Int) : GeometryOp {
        init {
            require(horizontal in CropAdjustment.HORIZONTAL.range && vertical in CropAdjustment.VERTICAL.range) {
                "Invalid perspective"
            }
        }

        override fun addedTo(recipe: GeometryRecipe): GeometryRecipe =
            recipe.copy(
                perspectiveHorizontal = horizontal.toDouble() / FIXED_POINT_UNIT,
                perspectiveVertical = vertical.toDouble() / FIXED_POINT_UNIT,
            )
    }
}

fun List<GeometryOp>.toRecipe(): GeometryRecipe = fold(GeometryRecipe()) { recipe, op -> op.addedTo(recipe) }
