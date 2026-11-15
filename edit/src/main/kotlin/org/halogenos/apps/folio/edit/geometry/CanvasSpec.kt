// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.Argb

@Serializable
enum class CanvasMode {
    @SerialName("fit")
    FIT,

    @SerialName("fill")
    FILL,
}

@Serializable
sealed interface CanvasBackground {
    @Serializable
    @SerialName("blur")
    data class Blur(@Required val radiusPerMille: Int = DEFAULT_RADIUS_PER_MILLE) : CanvasBackground {
        init {
            require(radiusPerMille in RADIUS_RANGE) { "A blur radius lies in $RADIUS_RANGE per mille" }
        }

        companion object {
            const val DEFAULT_RADIUS_PER_MILLE = 40
            val RADIUS_RANGE = 1..200
        }
    }

    @Serializable
    @SerialName("solid")
    data class Solid(val color: Argb) : CanvasBackground
}

@Serializable
data class CanvasPlacement(
    @Required val zoomPerMille: Int = UNZOOMED_PER_MILLE,
    @Required val offsetX: Int = 0,
    @Required val offsetY: Int = 0,
) {
    init {
        require(zoomPerMille in ZOOM_RANGE) { "A zoom lies in $ZOOM_RANGE per mille" }
    }

    companion object {
        const val UNZOOMED_PER_MILLE = 1_000
        val ZOOM_RANGE = UNZOOMED_PER_MILLE..4_000
        val CENTERED = CanvasPlacement()
    }
}

data class CanvasSpec(
    val aspect: AspectRatio,
    val mode: CanvasMode,
    val background: CanvasBackground,
    val placement: CanvasPlacement = CanvasPlacement.CENTERED,
) : FramingEdit {
    override fun applyTo(framing: Framing): Framing = framing.copy(canvas = this)
}
