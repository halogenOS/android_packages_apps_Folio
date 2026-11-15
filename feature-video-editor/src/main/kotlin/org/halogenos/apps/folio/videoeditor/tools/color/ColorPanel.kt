// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.color

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.dsp.extensions.android.graphics.toArgbImage
import org.halogenos.apps.folio.dsp.image.colorEstimateSize
import org.halogenos.apps.folio.dsp.image.estimateColor
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.edit.tools.color.withEstimatedColor
import org.halogenos.apps.folio.engine.preview.FrameReadback
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.scale
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.HostActionChip
import org.halogenos.apps.folio.videoeditor.design.ScopeControlSlot
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable
import org.halogenos.apps.folio.videoeditor.tools.collectScopedState
import org.halogenos.apps.folio.videoeditor.tools.updateScoped

private sealed interface ColorChip {
    data object AutoAdjust : ColorChip

    data class Choice(val adjustment: Adjustment) : ColorChip

    data class Action(val action: HostAction) : ColorChip
}

@Composable
internal fun AdjustmentChoices(host: ToolHost, chosen: Adjustment, onChoose: (Adjustment) -> Unit) {
    val color = host.collectScopedState(ColorModule)
    val operable = host.collectPreviewOperable()
    val readback = host.frameReadback
    val chips = listOfNotNull(ColorChip.AutoAdjust.takeIf { readback != null }) +
        Adjustment.entries.map(ColorChip::Choice) +
        host.tabActions(ColorToolKey).map(ColorChip::Action)
    ChipStrip(chips, selected = ColorChip.Choice(chosen)) { chip ->
        when (chip) {
            ColorChip.AutoAdjust -> readback?.let { AutoAdjustChip(host, it, operable) }
            is ColorChip.Choice -> {
                val adjustment = chip.adjustment
                AdjustmentChip(adjustment, color, adjustment == chosen, operable) { onChoose(adjustment) }
            }
            is ColorChip.Action -> HostActionChip(chip.action, host)
        }
    }
}

@Composable
private fun AdjustmentChip(
    adjustment: Adjustment,
    color: ColorState,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val number = rememberRulerNumber(adjustment.scale, color[adjustment])
    EditorChip(
        stringResource(adjustment.label),
        onClick,
        behavior = ControlBehavior.Choice(selected),
        enabled = enabled,
        value = number.takeIf { color[adjustment] != 0 },
    )
}

private enum class AutoAdjustOutcome(@param:StringRes val problem: Int?) {
    ADJUSTED(problem = null),
    FRAME_UNREADABLE(R.string.video_color_auto_frame_unreadable),
    NOTHING_MEASURABLE(R.string.video_color_auto_nothing_measurable),
}

@Composable
private fun AutoAdjustChip(host: ToolHost, readback: FrameReadback, operable: Boolean) {
    val coroutines = rememberCoroutineScope()
    var estimating by remember { mutableStateOf(false) }
    var outcome by rememberSaveable { mutableStateOf<AutoAdjustOutcome?>(null) }
    EditorChip(
        stringResource(R.string.video_color_auto),
        onClick = {
            coroutines.launch {
                estimating = true
                try {
                    outcome = host.estimateColorFrom(readback)
                } finally {
                    estimating = false
                }
            }
        },
        enabled = operable && !estimating,
        icon = AppIcon.AUTO,
        state = outcome?.problem?.let { stringResource(it) },
    )
}

private suspend fun ToolHost.estimateColorFrom(readback: FrameReadback): AutoAdjustOutcome {
    val plan = comparisonPlan(document.value)
    val frame = readback.readPausedFrame(plan.video.geometry.display.colorEstimateSize, plan)
        ?: return AutoAdjustOutcome.FRAME_UNREADABLE
    val estimate = withContext(Dispatchers.Default) { frame.toArgbImage().estimateColor() }
        ?: return AutoAdjustOutcome.NOTHING_MEASURABLE
    edit { current -> current.withEstimatedColor(scope.value, estimate) }
    return AutoAdjustOutcome.ADJUSTED
}

@Composable
internal fun AdjustmentControls(host: ToolHost, adjustment: Adjustment) {
    val value = host.collectScopedState(ColorModule)[adjustment]
    val operable = host.collectPreviewOperable()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScopeControlSlot()
        AdjustmentRuler(
            key = adjustment,
            value = value,
            scale = adjustment.scale,
            label = stringResource(adjustment.label),
            enabled = operable,
            onValueChange = { next -> host.updateScoped(ColorModule) { it.with(adjustment, next) } },
            onGestureStart = host::gesture,
            modifier = Modifier.weight(1f),
        )
        EditorIconButton(AppIcon.RESTORE, R.string.video_color_reset, enabled = operable && value != 0, onClick = {
            host.updateScoped(ColorModule) { it.with(adjustment, 0) }
        })
    }
}
