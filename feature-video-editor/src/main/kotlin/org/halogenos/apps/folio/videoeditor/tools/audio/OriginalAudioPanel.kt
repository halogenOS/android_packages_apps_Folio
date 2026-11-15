// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.tools.audio.AudioJoinsModule
import org.halogenos.apps.folio.edit.tools.audio.AudioJoinsState
import org.halogenos.apps.folio.edit.tools.audio.AudioNormalizeModule
import org.halogenos.apps.folio.edit.tools.audio.AudioNormalizeState
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeModule
import org.halogenos.apps.folio.edit.tools.audio.RemoveAudioModule
import org.halogenos.apps.folio.edit.tools.audio.RemoveAudioState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipSize
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.StripDivider
import org.halogenos.apps.folio.videoeditor.dial.DialRuler
import org.halogenos.apps.folio.videoeditor.dial.Dial
import org.halogenos.apps.folio.videoeditor.dial.DialChip
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.TrackChoice
import org.halogenos.apps.folio.videoeditor.tools.collectScopedState
import org.halogenos.apps.folio.videoeditor.tools.collectWholeState
import org.halogenos.apps.folio.videoeditor.tools.updateScoped
import org.halogenos.apps.folio.videoeditor.tools.updateWhole

@Composable
internal fun AudioChoiceRow(
    tracks: List<TrackChoice>,
    selected: Int,
    onSelect: (Int) -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin, vertical = EditorSpacing.Unit),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tracks.forEachIndexed { index, track ->
            EditorChip(
                stringResource(track.label),
                { onSelect(index) },
                behavior = ControlBehavior.Choice(index == selected),
                size = ChipSize.COMPACT_WITH_SYSTEM_TARGET,
            )
        }
        Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) { trailing() }
    }
}

@Composable
internal fun MuteChip(host: ToolHost) {
    val volume = host.collectScopedState(AudioVolumeModule)
    EditorChip(
        stringResource(R.string.video_audio_mute),
        { host.updateScoped(AudioVolumeModule) { it.copy(muted = !it.muted) } },
        behavior = ControlBehavior.Toggle(volume.muted),
        icon = if (volume.muted) AppIcon.MUTED else AppIcon.VOLUME,
        size = ChipSize.COMPACT_WITH_SYSTEM_TARGET,
    )
}

internal sealed interface OriginalAudioChip {
    data class Level(val dial: Dial<AudioDial, *>) : OriginalAudioChip

    data object Divider : OriginalAudioChip

    data object SmoothJoins : OriginalAudioChip

    data object Normalize : OriginalAudioChip

    data object Remove : OriginalAudioChip
}

@Composable
internal fun OriginalAudioPanel(host: ToolHost) {
    var selected by rememberSaveable { mutableStateOf(AudioDial.VOLUME) }
    val dials = remember { originalAudioDials() }
    val joins = host.collectWholeState(AudioJoinsModule)
    val normalize = host.collectWholeState(AudioNormalizeModule)
    val chips = remember(dials) {
        dials.map(OriginalAudioChip::Level) + listOf(
            OriginalAudioChip.Divider,
            OriginalAudioChip.SmoothJoins,
            OriginalAudioChip.Normalize,
            OriginalAudioChip.Remove,
        )
    }
    ChipStrip(chips, selected = chips.first { it is OriginalAudioChip.Level && it.dial.id == selected }) { chip ->
        when (chip) {
            is OriginalAudioChip.Level -> DialChip(host, chip.dial, selected) { selected = it }
            OriginalAudioChip.Divider -> StripDivider()
            OriginalAudioChip.SmoothJoins -> EditorChip(
                stringResource(R.string.video_audio_smooth_joins),
                { host.updateWhole(AudioJoinsModule) { AudioJoinsState(smooth = !it.smooth) } },
                behavior = ControlBehavior.Toggle(joins.smooth),
            )
            OriginalAudioChip.Normalize -> EditorChip(
                stringResource(R.string.video_audio_normalize),
                { host.updateWhole(AudioNormalizeModule) { AudioNormalizeState(on = !it.on) } },
                behavior = ControlBehavior.Toggle(normalize.on),
            )
            OriginalAudioChip.Remove -> RemoveAudioChip(host)
        }
    }
    DialRuler(host, dials.first { it.id == selected }, enabled = true)
}

@Composable
internal fun RemoveAudioChip(host: ToolHost) {
    val removed = host.collectWholeState(RemoveAudioModule).removed
    EditorChip(
        stringResource(if (removed) R.string.video_audio_restore else R.string.video_audio_remove),
        { host.updateWhole(RemoveAudioModule) { RemoveAudioState(removed = !it.removed) } },
        icon = if (removed) AppIcon.RESTORE else AppIcon.TRASH,
        state = stringResource(if (removed) R.string.video_audio_removed else R.string.video_audio_included),
    )
}
