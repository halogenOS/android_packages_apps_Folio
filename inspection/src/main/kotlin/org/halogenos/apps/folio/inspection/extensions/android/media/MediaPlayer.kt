// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection.extensions.android.media

import android.media.MediaPlayer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart

val MediaPlayer.position: SourceTime
    get() = SourceTime.START + MediaDuration.ofMilliseconds(currentPosition.toLong())

val MediaPlayer.length: MediaDuration?
    get() = duration.takeIf { it > 0 }?.let { MediaDuration.ofMilliseconds(it.toLong()) }

fun MediaPlayer.isAt(time: SourceTime): Boolean = position == time.wholeMilliseconds

fun MediaPlayer.seekExactly(time: SourceTime) =
    seekTo(time.sinceStart.duration.inWholeMilliseconds, MediaPlayer.SEEK_CLOSEST)

private val SourceTime.wholeMilliseconds: SourceTime
    get() = SourceTime.START + MediaDuration.ofMilliseconds(sinceStart.duration.inWholeMilliseconds)
