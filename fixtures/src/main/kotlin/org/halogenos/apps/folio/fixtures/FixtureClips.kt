// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

object InspectionClips {
    const val INSPECTION = "frame-inspection.mp4"
    const val ROTATED = "frame-inspection-rotated.mp4"
    const val WITH_AUDIO = "frame-inspection-audio.mp4"
    const val LARGE = "frame-inspection-large.mp4"
    const val LONG_GROUPS = "gop250-1400x900.mp4"
    const val LONG_GROUPS_WIDTH = 1400
    const val LONG_GROUPS_HEIGHT = 900
}

object PlaybackClips {
    const val SIDE = 64
    const val FRAMES_PER_SECOND = 10
    val frameCounts = listOf(10, 30, 40)

    fun name(frames: Int): String {
        require(frames in frameCounts) { "No playback clip has $frames frames" }
        return "playback-$frames.mp4"
    }
}
