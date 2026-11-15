// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.ui.R as UiR

class ViewIntentTest {
    @get:Rule(order = 0) val media = MediaFixtures(count = 1)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Test
    fun viewedItemOpensInTheViewerAndClosesBackToTheCaller() {
        val intent = launchIntent(Intent.ACTION_VIEW).setDataAndType(media.items[0].uri, "image/jpeg")
        launch(intent).use { scenario ->
            media.awaitLibrary(application)
            compose.onNodeWithContentDescription(media.items[0].name).assertExists()
            compose.onNodeWithContentDescription(text(UiR.string.close)).performClick()
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }

    @Test
    fun missingItemSaysSoAndClosesBackToTheCaller() {
        val missing = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Long.MAX_VALUE)
        launch(launchIntent(Intent.ACTION_VIEW).setDataAndType(missing, "image/jpeg")).use { scenario ->
            compose.onNodeWithText(text(R.string.media_missing)).assertExists()
            compose.onNodeWithText(text(UiR.string.close)).performClick()
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }
}
