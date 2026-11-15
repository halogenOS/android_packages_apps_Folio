// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.canvas

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.tools.canvas.CanvasAspect
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.ui.controls.ColorDialog
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.ColorChoiceSwatch
import org.halogenos.apps.folio.videoeditor.design.StripDivider
import org.halogenos.apps.folio.videoeditor.design.SwatchChoice
import org.halogenos.apps.folio.videoeditor.design.swatchChoiceOf
import org.halogenos.apps.folio.videoeditor.design.swatchChoices
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable
import org.halogenos.apps.folio.videoeditor.tools.collectWholeState
import org.halogenos.apps.folio.videoeditor.tools.updateWhole

private sealed interface CanvasChip {
    data class Mode(val mode: CanvasMode) : CanvasChip

    data object Blur : CanvasChip

    data class Swatch(val choice: SwatchChoice) : CanvasChip

    data object Divider : CanvasChip

    data object Reset : CanvasChip
}

private val canvasChips = CanvasMode.entries.map(CanvasChip::Mode) +
    CanvasChip.Divider +
    CanvasChip.Blur +
    swatchChoices.map(CanvasChip::Swatch) +
    CanvasChip.Divider +
    CanvasChip.Reset

@get:StringRes
private val CanvasMode.label: Int
    get() = when (this) {
        CanvasMode.FIT -> R.string.video_canvas_fit
        CanvasMode.FILL -> R.string.video_canvas_fill
    }

@Composable
private fun CanvasAspect.label(): String =
    ratio?.let { stringResource(R.string.video_canvas_ratio, it.width, it.height) }
        ?: stringResource(R.string.video_canvas_original)

@Composable
internal fun RowScope.CanvasAspectChoices(host: ToolHost) {
    val state = host.collectWholeState(CanvasModule)
    val enabled = host.collectPreviewOperable()
    ChipStrip(CanvasAspect.entries, Modifier.weight(1f), selected = state.aspect) { aspect ->
        EditorChip(
            aspect.label(),
            { host.updateWhole(CanvasModule) { it.withAspect(aspect) } },
            behavior = ControlBehavior.Choice(aspect == state.aspect),
            enabled = enabled,
        )
    }
}

@Composable
internal fun CanvasControls(host: ToolHost) {
    val state = host.collectWholeState(CanvasModule)
    val placed = state.spec() != null
    val enabled = host.collectPreviewOperable() && placed
    val solid = (state.background as? CanvasBackground.Solid)?.color
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    val background = { next: CanvasBackground -> host.updateWhole(CanvasModule) { it.copy(background = next) } }
    val selected = if (state.background is CanvasBackground.Blur) {
        CanvasChip.Blur
    } else {
        swatchChoiceOf(solid)?.let(CanvasChip::Swatch)
    }
    ChipStrip(canvasChips, selected = selected) { chip ->
        when (chip) {
            is CanvasChip.Mode -> EditorChip(
                stringResource(chip.mode.label),
                { host.updateWhole(CanvasModule) { it.copy(mode = chip.mode) } },
                behavior = ControlBehavior.Choice(chip.mode == state.mode),
                enabled = enabled,
            )
            CanvasChip.Blur -> EditorChip(
                stringResource(R.string.video_canvas_blur),
                { background(CanvasBackground.Blur()) },
                behavior = ControlBehavior.Choice(state.background is CanvasBackground.Blur),
                enabled = enabled,
            )
            is CanvasChip.Swatch -> ColorChoiceSwatch(
                chip.choice,
                solid,
                enabled,
                { background(CanvasBackground.Solid(it)) },
                { choosingColor = true },
            )
            CanvasChip.Divider -> StripDivider()
            CanvasChip.Reset -> EditorChip(
                stringResource(R.string.video_canvas_reset),
                { host.updateWhole(CanvasModule) { it.resetPosition() } },
                enabled = enabled && state.placement != CanvasPlacement.CENTERED,
            )
        }
    }
    if (choosingColor) {
        ColorDialog(solid ?: Argb.BLACK, onApply = { background(CanvasBackground.Solid(it)) }) { choosingColor = false }
    }
}

@Composable
internal fun CanvasPreviewOverlay(host: ToolHost) {
    val placed = host.collectWholeState(CanvasModule).spec() != null
    if (host.collectPreviewOperable() && placed) CanvasPreviewGestures(host)
}
