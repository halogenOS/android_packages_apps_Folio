// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.tools.audio.AudioLevel
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeModule
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeState
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.dial.Dial
import org.halogenos.apps.folio.videoeditor.dial.durationDial
import org.halogenos.apps.folio.videoeditor.dial.gainDial

internal enum class AudioDial {
    VOLUME,
    FADE_IN,
    FADE_OUT,
    DUCKING,
}

internal fun <S : ModuleState> audioLevelDials(
    module: EditModule<S>,
    scoped: Boolean,
    level: (S) -> AudioLevel,
    withLevel: (S, AudioLevel) -> S,
): List<Dial<AudioDial, S>> {
    fun S.withChangedLevel(change: (AudioLevel) -> AudioLevel) = withLevel(this, change(level(this)))
    return listOf(
        gainDial(
            id = AudioDial.VOLUME,
            label = R.string.video_audio_volume,
            icon = AppIcon.VOLUME,
            module = module,
            loudest = AudioLevel.LOUDEST,
            neutral = Gain.UNITY,
            scoped = scoped,
            read = { level(it).volume },
            write = { state, volume -> state.withChangedLevel { it.copy(volume = volume) } },
        ),
        durationDial(
            id = AudioDial.FADE_IN,
            label = R.string.video_audio_fade_in,
            icon = AppIcon.FADE_IN,
            module = module,
            longest = Fades.LONGEST,
            scoped = scoped,
            read = { level(it).fades.fadeIn },
            write = { state, fade -> state.withChangedLevel { it.copy(fades = it.fades.copy(fadeIn = fade)) } },
        ),
        durationDial(
            id = AudioDial.FADE_OUT,
            label = R.string.video_audio_fade_out,
            icon = AppIcon.FADE_OUT,
            module = module,
            longest = Fades.LONGEST,
            scoped = scoped,
            read = { level(it).fades.fadeOut },
            write = { state, fade -> state.withChangedLevel { it.copy(fades = it.fades.copy(fadeOut = fade)) } },
        ),
    )
}

internal fun originalAudioDials(): List<Dial<AudioDial, AudioVolumeState>> = audioLevelDials(
    AudioVolumeModule,
    scoped = true,
    level = AudioVolumeState::level,
    withLevel = { state, level -> state.copy(level = level) },
)
