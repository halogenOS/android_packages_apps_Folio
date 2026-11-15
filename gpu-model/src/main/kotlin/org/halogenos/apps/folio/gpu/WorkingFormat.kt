// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.video.TrackFormat

enum class FramePrecision {
    EIGHT_BIT,
    ABOVE_EIGHT_BIT,
}

fun TrackFormat.Video.precisionFor(graph: VideoGraphSpec): FramePrecision =
    if (hdr || !graph.pixelIdentity) FramePrecision.ABOVE_EIGHT_BIT else FramePrecision.EIGHT_BIT

@Serializable
enum class WorkingFormat(private val bytesPerPixel: Int) {
    RGBA16F(bytesPerPixel = 8),
    RGBA8(bytesPerPixel = 4),
    ;

    fun bytes(frame: PixelSize): ByteSize = ByteSize(frame.pixels) * bytesPerPixel

    fun workingSet(frame: PixelSize): ByteSize = bytes(frame) * FRAMES_BETWEEN_PASSES_AND_STAGES

    companion object {
        private const val FRAMES_BETWEEN_PASSES_AND_STAGES = 4

        fun choose(
            frame: PixelSize,
            budget: GlBudget,
            capabilities: GlCapabilities,
            precision: FramePrecision,
            forced: WorkingFormat? = null,
        ): WorkingFormat {
            require(forced != RGBA16F || capabilities.halfFloatRenderable) { "The driver cannot render to RGBA16F" }
            return forced ?: RGBA16F.takeIf {
                precision == FramePrecision.ABOVE_EIGHT_BIT && capabilities.halfFloatRenderable &&
                    RGBA16F.workingSet(frame) <= budget.limit
            } ?: RGBA8
        }

        fun chooseForFrames(
            source: PixelSize,
            output: PixelSize,
            budget: GlBudget,
            capabilities: GlCapabilities,
            precision: FramePrecision,
            forced: WorkingFormat? = null,
        ): WorkingFormat =
            choose(maxOf(source, output, compareBy(PixelSize::pixels)), budget, capabilities, precision, forced)
    }
}
