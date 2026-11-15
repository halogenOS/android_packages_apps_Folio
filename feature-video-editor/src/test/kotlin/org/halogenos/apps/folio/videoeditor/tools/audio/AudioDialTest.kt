// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeModule
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioDialTest {
    private val dials = originalAudioDials()
    private val document = VideoDocument(VideoCuts(MediaDuration.ofSeconds(10)))

    @Test
    fun theVolumeDialEditsPerMilleAndTheFadeDialsEditMicroseconds() {
        val louder = dials[0].edited(document, EditScope.Whole, 1_500)
        val faded = dials[1].edited(louder, EditScope.Whole, MediaDuration.ofMilliseconds(300).us.toInt())
        val level = faded.modules.effective(AudioVolumeModule, EditScope.Whole).level

        assertEquals(Gain(1_500), level.volume)
        assertEquals(MediaDuration.ofMilliseconds(300), level.fades.fadeIn)
        assertEquals(1_500, dials[0].valueIn(faded, EditScope.Whole))
    }
}
