// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.output

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.engine.export.StoredDocuments
import org.junit.Assert.assertEquals
import org.junit.Test

class OutputSettingsStoreTest {
    @Test
    fun withoutAStoredPresetTheOriginalIsUsed() = runBlocking {
        assertEquals(OutputPreset.Original, OutputSettingsStore(StoredDocuments()).load())
    }

    @Test
    fun theLastSavedPresetIsReadBackThroughItsStoredForm() = runBlocking {
        val documents = StoredDocuments()
        OutputSettingsStore(documents).save(OutputPreset.Smaller)

        assertEquals(OutputPreset.Smaller, OutputSettingsStore(documents).load())
    }
}
