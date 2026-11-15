// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import java.text.NumberFormat
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.output.BitrateAdvice
import org.halogenos.apps.folio.edit.output.QualityTier
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType

private const val SHOWN_FRACTION_DIGITS = 2

@Composable
internal fun CustomOutputControls.BitrateControl() {
    val advice = writable.bitrate
    val selected = settings.videoBitrate
    val name = stringResource(R.string.video_save_bitrate)
    val tier = advice.tier(selected)
    Column(
        Modifier.fillMaxWidth().padding(top = EditorSpacing.Gap),
        verticalArrangement = Arrangement.spacedBy(EditorSpacing.Unit),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        ) {
            Text(name, Modifier.weight(1f), style = EditorType.Label, color = EditorColors.contentVariant)
            Text(megabitsText(selected), style = EditorType.Body.tabular(), color = EditorColors.content)
            Text(
                stringResource(tier.label),
                style = EditorType.Caption,
                color = if (tier == QualityTier.RECOMMENDED) EditorColors.accent else EditorColors.contentVariant,
                maxLines = 1,
            )
        }
        advice.rulerScale()?.let { scale ->
            AdjustmentRuler(
                key = advice.range,
                value = Math.toIntExact(selected.wholeKbps),
                scale = scale,
                label = name,
                enabled = enabled,
                onValueChange = { kbps -> apply(custom.copy(videoBitrate = BitRate.ofKbps(kbps.toLong()))) },
                onGestureStart = null,
                modifier = Modifier.padding(horizontal = EditorSpacing.Margin),
            )
            Text(
                stringResource(R.string.video_save_bitrate_recommended, megabitsText(advice.recommended)),
                Modifier.padding(horizontal = EditorSpacing.Margin),
                style = EditorType.Caption,
                color = EditorColors.contentVariant,
            )
        }
    }
}

internal fun BitrateAdvice.rulerScale(): RulerScale? {
    val first = range.start.wholeKbps
    val stepKbps = step.wholeKbps
    val steps = (range.endInclusive.wholeKbps - first) / stepKbps
    if (steps == 0L) return null
    return RulerScale(
        range = Math.toIntExact(first)..Math.toIntExact(first + steps * stepKbps),
        step = Math.toIntExact(stepKbps),
        unit = Math.toIntExact(BitRate.KILOBITS_PER_MEGABIT),
    )
}

@Composable
private fun megabitsText(rate: BitRate): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = SHOWN_FRACTION_DIGITS }
    }
    return stringResource(R.string.video_save_megabits_per_second, format.format(rate.megabitsPerSecond))
}

@get:StringRes
private val QualityTier.label: Int
    get() = when (this) {
        QualityTier.LOWER -> R.string.video_save_quality_lower
        QualityTier.RECOMMENDED -> R.string.video_save_quality_recommended
        QualityTier.HIGHER -> R.string.video_save_quality_higher
    }
