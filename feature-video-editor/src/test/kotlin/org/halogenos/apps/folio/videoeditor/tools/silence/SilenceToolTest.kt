// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.silence

import org.halogenos.apps.folio.edit.video.AudioEditBlocker
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.tools.AudioEditToolBlocker
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.cut.CutToolKey
import org.junit.Assert.assertEquals
import org.junit.Test

class SilenceToolTest {
    private val tool = SilenceTool { AudioAnalysisState.Loading }
    private val facts = twoSecondFacts()

    @Test
    fun theCutTabOffersSilenceRemovalOnlyForAVideoWithSound() {
        val action = tool.contributions(facts.contextOf()).tabActions.getValue(CutToolKey).single()
        assertEquals(Availability.Unavailable(AudioEditToolBlocker(AudioEditBlocker.NO_TRACK)), action.availability)
        assertEquals(Availability.Restricted, tool.availability(facts.contextOf(saveBusy = true)))
    }
}
