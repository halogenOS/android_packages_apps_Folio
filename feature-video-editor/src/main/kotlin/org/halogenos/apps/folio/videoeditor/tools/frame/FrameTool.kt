// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.frame

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipSize
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.canvas.CanvasAspectChoices
import org.halogenos.apps.folio.videoeditor.tools.canvas.CanvasControls
import org.halogenos.apps.folio.videoeditor.tools.canvas.CanvasPreviewOverlay
import org.halogenos.apps.folio.videoeditor.tools.pixelEffectAvailability

internal object FrameToolKey : ToolKey

internal val CropInset = EditorSpacing.Margin

internal enum class FrameSection(@param:StringRes val label: Int) {
    CROP(R.string.video_frame_crop),
    CANVAS(R.string.video_canvas),
}

private val cropSection = ToolContributions(previewInset = CropInset, previewDocument = VideoDocument::uncroppedFrame)

private val canvasSection = ToolContributions()

internal class FrameTool : VideoTool {
    private val chosen = MutableStateFlow(CropAdjustment.STRAIGHTEN)
    private val section = MutableStateFlow(FrameSection.CROP)

    override val key = FrameToolKey
    override val tab = TabDescriptor(R.string.video_frame_tab, AppIcon.CROP)
    override val modules = listOf(FrameModule, CanvasModule)

    override fun availability(context: ToolContext): Availability = context.pixelEffectAvailability()

    override fun contributionFlow(context: ToolContext): Flow<ToolContributions> = section.map { shown ->
        when (shown) {
            FrameSection.CROP -> cropSection
            FrameSection.CANVAS -> canvasSection
        }
    }

    @Composable
    override fun PinnedRow(host: ToolHost) {
        val shown by section.collectAsState()
        val adjustment by chosen.collectAsState()
        Row(
            horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Unit),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FrameSection.entries.forEach { choice ->
                EditorChip(
                    stringResource(choice.label),
                    { section.value = choice },
                    behavior = ControlBehavior.Choice(choice == shown),
                    size = ChipSize.COMPACT_WITH_SYSTEM_TARGET,
                )
            }
            when (shown) {
                FrameSection.CROP -> Box(Modifier.weight(1f)) { FrameChoices(host, adjustment) { chosen.value = it } }
                FrameSection.CANVAS -> CanvasAspectChoices(host)
            }
        }
    }

    @Composable
    override fun Panel(host: ToolHost) {
        val shown by section.collectAsState()
        val adjustment by chosen.collectAsState()
        when (shown) {
            FrameSection.CROP -> FrameControls(host, adjustment)
            FrameSection.CANVAS -> CanvasControls(host)
        }
    }

    @Composable
    override fun PreviewOverlay(host: ToolHost) {
        val shown by section.collectAsState()
        when (shown) {
            FrameSection.CROP -> FrameCropOverlay(host)
            FrameSection.CANVAS -> CanvasPreviewOverlay(host)
        }
    }
}

internal fun VideoDocument.uncroppedFrame(): VideoDocument =
    with(FrameModule, EditScope.Whole, modules.effective(FrameModule, EditScope.Whole).withoutCrop())
        .withoutModules(listOf(CanvasModule))
