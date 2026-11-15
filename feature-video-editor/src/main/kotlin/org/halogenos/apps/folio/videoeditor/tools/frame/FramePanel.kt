// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.frame

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.scale
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable
import org.halogenos.apps.folio.videoeditor.tools.collectWholeState
import org.halogenos.apps.folio.videoeditor.tools.updateWhole

private sealed interface FrameChip {
    data object Aspects : FrameChip

    data class Adjusting(val adjustment: CropAdjustment) : FrameChip
}

@Composable
internal fun FrameChoices(host: ToolHost, chosen: CropAdjustment, onChoose: (CropAdjustment) -> Unit) {
    val geometry = host.collectWholeState(FrameModule)
    val operable = host.collectPreviewOperable()
    val chips = listOf(FrameChip.Aspects) + CropAdjustment.entries.map(FrameChip::Adjusting)
    ChipStrip(chips, selected = FrameChip.Adjusting(chosen)) { chip ->
        when (chip) {
            FrameChip.Aspects -> EditorChip(
                stringResource(geometry.cropAspect.label),
                onClick = { host.stage.openTemporaryPanel(aspectPanel) },
                enabled = operable,
                icon = AppIcon.CROP,
            )
            is FrameChip.Adjusting -> {
                val adjustment = chip.adjustment
                val number = rememberRulerNumber(adjustment.scale, geometry[adjustment])
                EditorChip(
                    stringResource(adjustment.label),
                    onClick = { onChoose(adjustment) },
                    behavior = ControlBehavior.Choice(adjustment == chosen),
                    enabled = operable,
                    value = number.takeIf { geometry[adjustment] != 0 },
                )
            }
        }
    }
}

@Composable
internal fun FrameControls(host: ToolHost, adjustment: CropAdjustment) {
    val value = host.collectWholeState(FrameModule)[adjustment]
    val operable = host.collectPreviewOperable()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdjustmentRuler(
            key = adjustment,
            value = value,
            scale = adjustment.scale,
            label = stringResource(adjustment.label),
            enabled = operable,
            onValueChange = { next -> host.updateWhole(FrameModule) { it.with(adjustment, next) } },
            onGestureStart = host::gesture,
            modifier = Modifier.weight(1f),
        )
        EditorIconButton(AppIcon.ROTATE, R.string.video_frame_rotate, operable, onClick = {
            host.updateWhole(FrameModule, GeometryState::turned)
        })
        EditorIconButton(AppIcon.FLIP_HORIZONTAL, R.string.video_frame_flip_horizontal, operable, onClick = {
            host.updateWhole(FrameModule, GeometryState::flippedHorizontally)
        })
        EditorIconButton(AppIcon.FLIP_VERTICAL, R.string.video_frame_flip_vertical, operable, onClick = {
            host.updateWhole(FrameModule, GeometryState::flippedVertically)
        })
    }
}

private val aspectPanel = TemporaryPanel(
    choices = { host ->
        val geometry = host.collectWholeState(FrameModule)
        val operable = host.collectPreviewOperable()
        ChipStrip(CropAspect.entries, Modifier.weight(1f), selected = geometry.cropAspect) { aspect ->
            EditorChip(
                stringResource(aspect.label),
                onClick = { host.updateWhole(FrameModule) { it.withAspect(aspect, host.uncroppedAspect(it)) } },
                behavior = ControlBehavior.Choice(aspect == geometry.cropAspect),
                enabled = operable,
            )
        }
    },
    controls = {},
)

private fun ToolHost.uncroppedAspect(geometry: GeometryState): AspectRatio =
    AspectRatio.of(geometry.rotation.turn(facts.video.displaySize))
