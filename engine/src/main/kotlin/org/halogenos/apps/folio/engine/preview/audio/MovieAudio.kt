// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import android.media.AudioAttributes

internal val movieAudioAttributes: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
    .build()

private const val PLATFORM_DUCKED_MEDIA_PLAYER_VOLUME = 0.2f

internal fun movieVolume(ducked: Boolean): Float = if (ducked) PLATFORM_DUCKED_MEDIA_PLAYER_VOLUME else 1f
