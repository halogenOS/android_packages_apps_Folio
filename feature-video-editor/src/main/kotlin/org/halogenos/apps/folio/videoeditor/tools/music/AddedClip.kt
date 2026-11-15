// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark
import org.halogenos.apps.folio.videoeditor.lanes.view.ChannelPeaks
import org.halogenos.apps.folio.videoeditor.lanes.view.PeakRangeIndex
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioMarks

internal val AddedAudio.laneMarks: Set<LaneMark>
    get() = when {
        level.volume.silent -> setOf(AudioMarks.MUTED)
        level.fades.any -> setOf(AudioMarks.FADED)
        else -> emptySet()
    }

internal fun AddedAudio.peaksOver(heard: ResultInterval, peaks: PeakRangeIndex): ChannelPeaks? {
    val loopLength = (trimEnd - trimStart).us
    val from = heard.start.us - offset.us
    val to = heard.end.us - offset.us
    val loopsCrossed = (to - 1) / loopLength - from / loopLength
    val startInLoop = trimStart.us + from % loopLength
    val endInLoop = trimStart.us + (to - 1) % loopLength + 1
    fun inputPeaks(startUs: Long, endUs: Long): ChannelPeaks? =
        peaks.windowsOver(MediaDuration(startUs), MediaDuration(endUs)).takeUnless(IntRange::isEmpty)?.let(peaks::peaks)
    if (loopsCrossed == 0L) return inputPeaks(startInLoop, endInLoop)
    return listOfNotNull(
        inputPeaks(startInLoop, trimEnd.us),
        inputPeaks(trimStart.us, trimEnd.us).takeIf { loopsCrossed > 1 },
        inputPeaks(trimStart.us, endInLoop),
    ).reduceOrNull(ChannelPeaks::covering)
}
