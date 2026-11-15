// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.tools.audio.AudioLevel
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicModule
import org.halogenos.apps.folio.edit.tools.music.MusicState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.dial.Dial
import org.halogenos.apps.folio.videoeditor.dial.gainDial
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioDial
import org.halogenos.apps.folio.videoeditor.tools.audio.audioLevelDials

private fun MusicState.withAdded(change: (AddedAudio) -> AddedAudio) = copy(added = added?.let(change))

internal fun addedAudioDials(): List<Dial<AudioDial, MusicState>> = audioLevelDials(
    MusicModule,
    scoped = false,
    level = { it.added?.level ?: AudioLevel() },
    withLevel = { state, level -> state.withAdded { it.copy(level = level) } },
) + gainDial(
    id = AudioDial.DUCKING,
    label = R.string.video_music_ducking,
    icon = AppIcon.VOLUME,
    module = MusicModule,
    loudest = Gain.UNITY,
    neutral = Gain.SILENT,
    scoped = false,
    read = { it.added?.ducking ?: Gain.SILENT },
    write = { state, ducking -> state.withAdded { it.copy(ducking = ducking) } },
)
