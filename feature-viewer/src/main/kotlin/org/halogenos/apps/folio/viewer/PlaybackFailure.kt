// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.annotation.StringRes
import java.io.IOException
import org.halogenos.apps.folio.ui.steps.label
import org.halogenos.apps.folio.ui.R as UiR

internal sealed interface PlaybackFailure {
    val exception: Exception? get() = null

    data object Unsupported : PlaybackFailure

    data class Unreadable(override val exception: IOException) : PlaybackFailure

    data class Denied(override val exception: SecurityException) : PlaybackFailure

    data class PlayerError(val what: Int, val extra: Int) : PlaybackFailure

    data object PlayerUnresponsive : PlaybackFailure

    data object AudioFocusRefused : PlaybackFailure
}

@get:StringRes
internal val PlaybackFailure.message: Int
    get() = when (this) {
        PlaybackFailure.Unsupported -> R.string.video_unsupported
        is PlaybackFailure.Unreadable -> R.string.file_unreadable
        is PlaybackFailure.Denied -> R.string.file_denied
        is PlaybackFailure.PlayerError -> R.string.video_failed
        PlaybackFailure.PlayerUnresponsive -> R.string.video_player_unresponsive
        PlaybackFailure.AudioFocusRefused -> R.string.video_audio_busy
    }

internal fun PlaybackFailure.stepWith(steps: FileSteps, onRetry: () -> Unit): FailureStep = when (this) {
    PlaybackFailure.Unsupported -> FailureStep(R.string.open_with, steps.onOpenWith)
    is PlaybackFailure.Denied -> FailureStep(steps.access.label, steps.onRequestAccess)
    is PlaybackFailure.Unreadable,
    is PlaybackFailure.PlayerError,
    PlaybackFailure.PlayerUnresponsive,
    PlaybackFailure.AudioFocusRefused,
    -> FailureStep(UiR.string.retry, onRetry)
}
