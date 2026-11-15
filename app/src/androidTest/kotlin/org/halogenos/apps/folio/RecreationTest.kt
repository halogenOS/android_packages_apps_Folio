// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.library.R as LibraryR
import org.halogenos.apps.folio.ui.R as UiR

class RecreationTest {
    @get:Rule(order = 0) val media = MediaFixtures(count = 2)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    private val collectionsTab = hasText(text(LibraryR.string.collections)) and hasClickAction()

    @Test
    fun theSelectionSurvivesRecreation() {
        launch(launchIntent(Intent.ACTION_MAIN)).use { scenario ->
            media.awaitLibrary(application)
            compose.tile(media.items[0]).performTouchInput { longClick() }
            compose.onNodeWithContentDescription(text(UiR.string.cancel)).assertExists()
            scenario.recreate()
            compose.onNodeWithContentDescription(text(UiR.string.cancel)).assertExists()
        }
    }

    @Test
    fun theOpenPageSurvivesRecreation() {
        launch(launchIntent(Intent.ACTION_MAIN)).use { scenario ->
            media.awaitLibrary(application)
            compose.onNode(collectionsTab).performClick()
            compose.onNode(collectionsTab).assertIsSelected()
            scenario.recreate()
            compose.onNode(collectionsTab).assertIsSelected()
        }
    }
}
