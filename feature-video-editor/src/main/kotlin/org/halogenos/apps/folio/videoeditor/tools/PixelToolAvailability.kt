// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.output.RenderRefusal
import org.halogenos.apps.folio.engine.export.plan.ExportPlanner
import org.halogenos.apps.folio.videoeditor.R

internal sealed interface PixelEffectBlocker : ToolBlocker {
    data object HdrWithoutPreviewPasses : PixelEffectBlocker {
        @Composable
        override fun text() = stringResource(R.string.video_editor_effects_hdr)
    }

    data object WithoutPreviewPasses : PixelEffectBlocker {
        @Composable
        override fun text() = stringResource(R.string.video_editor_effects_unavailable)
    }

    data class Refused(val refusal: RenderRefusal) : PixelEffectBlocker {
        @Composable
        override fun text() = stringResource(
            when (refusal) {
                RenderRefusal.GRAPHICS_CHECK_FAILED -> R.string.video_editor_effects_graphics_check_failed
                RenderRefusal.UNREADABLE_LAYOUT -> R.string.video_editor_effects_layout
                RenderRefusal.ODD_SIDES -> R.string.video_editor_effects_odd_sides
                RenderRefusal.PAST_GRAPHICS_LIMIT -> R.string.video_editor_effects_too_large
            },
        )
    }
}

internal fun ToolContext.pixelEffectAvailability(): Availability {
    val refusal = ExportPlanner.renderingRefusal(plan, facts.video)
    val previewPasses = transport?.pixelPasses == true
    return when {
        saveBusy -> Availability.Restricted
        !previewPasses && facts.video.color.transfer.hdr ->
            Availability.Unavailable(PixelEffectBlocker.HdrWithoutPreviewPasses)
        !previewPasses -> Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses)
        refusal != null -> Availability.Unavailable(PixelEffectBlocker.Refused(refusal))
        else -> Availability.Available
    }
}
