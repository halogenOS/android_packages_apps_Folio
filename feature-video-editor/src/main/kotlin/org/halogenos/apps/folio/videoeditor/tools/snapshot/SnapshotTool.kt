// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.snapshot

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.PixelEffectBlocker
import org.halogenos.apps.folio.videoeditor.tools.ToolBlocker
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool

internal object SnapshotToolKey : ToolKey

internal enum class SnapshotBlocker(@param:StringRes private val text: Int) : ToolBlocker {
    SAVING_FRAME(R.string.video_editor_saving_photo),
    NO_SHOWN_FRAME(R.string.video_editor_pause_for_photo),
    ;

    @Composable
    override fun text() = stringResource(text)
}

internal class SnapshotTool : VideoTool {
    override val key = SnapshotToolKey

    override fun contributions(context: ToolContext) = ToolContributions(
        saveActions = listOf(
            HostAction(
                label = if (context.running == SaveKind.Frame) {
                    R.string.video_editor_saving_photo
                } else {
                    R.string.video_editor_save_frame
                },
                availability = context.frameSaveAvailability(),
                run = { saves.frame() },
            ),
        ),
    )
}

internal fun ToolContext.frameSaveAvailability(): Availability = when {
    running == SaveKind.Frame -> Availability.Unavailable(SnapshotBlocker.SAVING_FRAME)
    saveBusy -> Availability.Restricted
    shownFrame == null -> Availability.Unavailable(SnapshotBlocker.NO_SHOWN_FRAME)
    pixelPlan && transport?.pixelPasses != true -> Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses)
    else -> Availability.Available
}
