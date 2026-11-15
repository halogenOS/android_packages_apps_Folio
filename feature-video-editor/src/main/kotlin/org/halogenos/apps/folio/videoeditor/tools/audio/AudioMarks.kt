// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark

internal object AudioMarks {
    val MUTED = LaneMark(R.string.video_audio_lane_muted, AppIcon.MUTED)
    val FADED = LaneMark(R.string.video_audio_lane_faded, AppIcon.FADE_OUT)
    val DUCKED = LaneMark(R.string.video_audio_lane_ducked, AppIcon.VOLUME)
}
