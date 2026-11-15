// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.PeakWindows
import org.halogenos.apps.folio.dsp.audio.WaveformBuilder
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.tools.audio.AudioLevel
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark
import org.halogenos.apps.folio.videoeditor.lanes.view.PeakRangeIndex
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddedClipTest {
    private val input =
        InputRef(ContentUri("content://audio/tone"), size = 1, modified = null, name = "Tone", digest = null)

    private fun ms(milliseconds: Long) = MediaDuration.ofMilliseconds(milliseconds)

    private fun result(milliseconds: Long) = ResultTime.START + ms(milliseconds)

    private fun added(
        offsetMs: Long = 0,
        trimStartMs: Long = 1_000,
        trimEndMs: Long = 3_000,
        loop: Boolean = false,
        volumePerMille: Int = 1_000,
        fadeInMs: Long = 0,
        fadeOutMs: Long = 0,
        duckingPerMille: Int = 0,
    ) = AddedAudio(
        input,
        length = ms(4_000),
        trimEnd = ms(trimEndMs),
        trimStart = ms(trimStartMs),
        offset = result(offsetMs),
        loop = loop,
        level = AudioLevel(Gain(volumePerMille), Fades(ms(fadeInMs), ms(fadeOutMs))),
        ducking = Gain(duckingPerMille),
    )

    private fun peaksEqualToTheirWindowIndex(windows: Int) = PeakRangeIndex(
        PeakWindows(ChannelCount(1), ShortArray(windows * 2) { (it / 2).toShort() }),
    )

    private fun windowAt(milliseconds: Long) = ms(milliseconds).floorDiv(WaveformBuilder.WINDOW).toShort()

    @Test
    fun aVolumeOfZeroMarksTheLaneMutedAndAFadeMarksItFadedOnlyWhileSoundIsHeard() {
        assertEquals(setOf(AudioMarks.MUTED), added(volumePerMille = 0, fadeInMs = 1).laneMarks)
        assertEquals(setOf(AudioMarks.FADED), added(fadeOutMs = 1).laneMarks)
        assertEquals(emptySet<LaneMark>(), added().laneMarks)
    }

    @Test
    fun theResultTimesOfTheClipReadThePeaksOfTheTrimmedInput() {
        val peaks = peaksEqualToTheirWindowIndex(400)
        val column = added(offsetMs = 500).peaksOver(ResultInterval(result(500), result(600)), peaks)

        assertEquals(windowAt(1_000), column?.minimum?.single())
        assertEquals(windowAt(1_090), column?.maximum?.single())
    }

    @Test
    fun aLoopThatWrapsInsideTheHeardTimesCoversTheEndAndTheStartOfTheTrim() {
        val peaks = peaksEqualToTheirWindowIndex(400)
        val column = added(loop = true).peaksOver(ResultInterval(result(1_950), result(2_050)), peaks)

        assertEquals(windowAt(1_000), column?.minimum?.single())
        assertEquals(windowAt(2_990), column?.maximum?.single())
    }

    @Test
    fun timesPastTheAnalysedInputHaveNoPeaks() {
        val peaks = peaksEqualToTheirWindowIndex(50)

        assertNull(added().peaksOver(ResultInterval(result(0), result(100)), peaks))
    }
}
