// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.video.Rotation

@Serializable
data class GeometryState(
    @Required val rotation: Rotation = Rotation.DEGREES_0,
    @Required val flipHorizontal: Boolean = false,
    @Required val flipVertical: Boolean = false,
    @Required val straighten: Int = 0,
    @Required val perspectiveHorizontal: Int = 0,
    @Required val perspectiveVertical: Int = 0,
    @Required val crop: CropRegion = CropRegion.FULL,
    @Required val cropAspect: CropAspect = CropAspect.FREEFORM,
) : ModuleState {
    init {
        CropAdjustment.entries.forEach { require(this[it] in it.range) { "$it lies outside ${it.range}" } }
        require(!crop.full || cropAspect == CropAspect.FREEFORM) { "A full frame has no crop aspect" }
    }

    val operations: List<GeometryOp>
        get() = buildList {
            if (rotation != Rotation.DEGREES_0) add(GeometryOp.Turn(rotation))
            if (flipHorizontal || flipVertical) add(GeometryOp.Flip(flipHorizontal, flipVertical))
            if (perspectiveHorizontal != 0 || perspectiveVertical != 0) {
                add(GeometryOp.Perspective(perspectiveHorizontal, perspectiveVertical))
            }
            if (straighten != 0) add(GeometryOp.Straighten(straighten))
            if (!crop.full) add(GeometryOp.Crop(crop))
        }

    operator fun get(adjustment: CropAdjustment): Int =
        when (adjustment) {
            CropAdjustment.STRAIGHTEN -> straighten
            CropAdjustment.VERTICAL -> perspectiveVertical
            CropAdjustment.HORIZONTAL -> perspectiveHorizontal
        }

    fun with(adjustment: CropAdjustment, value: Int): GeometryState =
        when (adjustment) {
            CropAdjustment.STRAIGHTEN -> copy(straighten = value)
            CropAdjustment.VERTICAL -> copy(perspectiveVertical = value)
            CropAdjustment.HORIZONTAL -> copy(perspectiveHorizontal = value)
        }

    fun turned(): GeometryState =
        copy(
            rotation = rotation + if (mirrored) Rotation.DEGREES_270 else Rotation.DEGREES_90,
            perspectiveHorizontal = -perspectiveVertical,
            perspectiveVertical = perspectiveHorizontal,
        ).withoutCrop()

    fun flippedHorizontally(): GeometryState =
        copy(
            flipHorizontal = !flipHorizontal,
            straighten = -straighten,
            perspectiveHorizontal = -perspectiveHorizontal,
            crop = crop.mirroredHorizontally(),
        )

    fun flippedVertically(): GeometryState =
        copy(
            flipVertical = !flipVertical,
            straighten = -straighten,
            perspectiveVertical = -perspectiveVertical,
            crop = crop.mirroredVertically(),
        )

    private val mirrored: Boolean get() = flipHorizontal != flipVertical

    fun withCrop(region: CropRegion): GeometryState = withCrop(region, cropAspect)

    fun withAspect(aspect: CropAspect, original: AspectRatio): GeometryState =
        withCrop(aspect.ratio(original)?.let { CropRegion.fit(it, original) } ?: crop, aspect)

    fun withoutCrop(): GeometryState = copy(crop = CropRegion.FULL, cropAspect = CropAspect.FREEFORM)

    private fun withCrop(region: CropRegion, aspect: CropAspect): GeometryState =
        copy(crop = region, cropAspect = if (region.full) CropAspect.FREEFORM else aspect)
}
