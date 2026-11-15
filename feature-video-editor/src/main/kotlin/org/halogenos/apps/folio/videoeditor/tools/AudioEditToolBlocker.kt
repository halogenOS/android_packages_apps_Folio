// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.video.AudioEditBlocker
import org.halogenos.apps.folio.videoeditor.R

internal data class AudioEditToolBlocker(val blocker: AudioEditBlocker) : ToolBlocker {
    @Composable
    override fun text() = stringResource(
        when (blocker) {
            AudioEditBlocker.NO_TRACK -> R.string.video_audio_no_track
            AudioEditBlocker.SEVERAL_TRACKS -> R.string.video_audio_several_tracks
        },
    )
}
