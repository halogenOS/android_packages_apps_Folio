// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.ColorPreset

private val SwatchSize = 32.dp
private val SwatchInset = 3.dp
private val SwatchEdge = 1.dp
private const val FULL_TURN_DEGREES = 360f
private const val HUE_STOPS = 7

private val hueSweep = Brush.sweepGradient(
    List(HUE_STOPS) { stop -> Color.hsv(stop * FULL_TURN_DEGREES / (HUE_STOPS - 1) % FULL_TURN_DEGREES, 1f, 1f) },
)

internal sealed interface SwatchFill {
    val brush: Brush

    data class Solid(val color: Argb) : SwatchFill {
        override val brush: Brush get() = SolidColor(Color(color.value))
    }

    data object Hues : SwatchFill {
        override val brush: Brush get() = hueSweep
    }
}

@Composable
internal fun ColorSwatch(
    fill: SwatchFill,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .minimumTarget()
            .touchable(ControlBehavior.Choice(selected), interaction, enabled, onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(SwatchSize)
                .dimmed(enabled, pressed)
                .selectionRing(selected, CircleShape)
                .padding(SwatchInset)
                .clip(CircleShape)
                .background(fill.brush)
                .border(SwatchEdge, EditorColors.hairline, CircleShape),
        )
    }
}

internal sealed interface SwatchChoice {
    data class Preset(val preset: ColorPreset) : SwatchChoice

    data object Custom : SwatchChoice
}

internal val swatchChoices: List<SwatchChoice> = ColorPreset.entries.map(SwatchChoice::Preset) + SwatchChoice.Custom

internal fun swatchChoiceOf(color: Argb?): SwatchChoice? = color?.let {
    ColorPreset.entries.firstOrNull { preset -> preset.color == color }?.let(SwatchChoice::Preset)
        ?: SwatchChoice.Custom
}

@Composable
internal fun ColorChoiceSwatch(
    choice: SwatchChoice,
    chosen: Argb?,
    enabled: Boolean,
    onPreset: (Argb) -> Unit,
    onCustom: () -> Unit,
) {
    when (choice) {
        is SwatchChoice.Preset -> {
            val color = choice.preset.color
            val fill = SwatchFill.Solid(color)
            ColorSwatch(fill, stringResource(choice.preset.label), chosen == color, enabled, { onPreset(color) })
        }
        SwatchChoice.Custom -> {
            val custom = chosen.takeIf { swatchChoiceOf(it) == SwatchChoice.Custom }
            val fill = custom?.let(SwatchFill::Solid) ?: SwatchFill.Hues
            ColorSwatch(fill, stringResource(UiR.string.custom_color), custom != null, enabled, onCustom)
        }
    }
}
