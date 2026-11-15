// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.ui.R as UiR

private const val UIAUTOMATOR_UNBOUNDED_WAIT_MILLISECONDS = Long.MAX_VALUE

class ConsentActionsTest {
    @get:Rule(order = 0) val media = MediaFixtures(count = 2)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private fun runOnFirstFixture(command: Int, column: String) {
        launch(launchIntent(Intent.ACTION_MAIN)).use {
            media.awaitLibrary(application)
            compose.tile(media.items[0]).performSemanticsAction(SemanticsActions.OnLongClick)
            compose.onNodeWithContentDescription(text(command)).performClick()
            val consentDialog = Until.findObject(By.res("android", "button1"))
            val allow = device.wait(consentDialog, UIAUTOMATOR_UNBOUNDED_WAIT_MILLISECONDS)
            requireNotNull(allow).click()
            media.awaitFlag(media.items[0], column)
        }
    }

    @Test
    fun favoriteIsWrittenAfterConsent() {
        runOnFirstFixture(UiR.string.favorite, MediaStore.MediaColumns.IS_FAVORITE)
    }

    @Test
    fun trashIsWrittenAfterConsent() {
        runOnFirstFixture(UiR.string.move_trash, MediaStore.MediaColumns.IS_TRASHED)
    }
}
