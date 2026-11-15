// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportStageLabelTest {
    @Test
    fun theFinalSavingStageIsNotNamedBecauseTheTitleSaysIt() {
        assertNull(ExportProgress.STARTING.copy(stage = ExportStage.SAVING).cardLabel)
    }

    @Test
    fun everyOtherStageIsNamedAsElsewhere() {
        ExportStage.entries.filter { it != ExportStage.SAVING }.forEach { stage ->
            val progress = ExportProgress.STARTING.copy(stage = stage)
            assertEquals(stage.name, progress.label, progress.cardLabel)
        }
    }

    @Test
    fun anotherWayIsNamedAlsoDuringTheFinalStage() {
        val restarting = ExportProgress.STARTING.copy(stage = ExportStage.SAVING, restarting = true)

        assertEquals(restarting.label, restarting.cardLabel)
    }
}
