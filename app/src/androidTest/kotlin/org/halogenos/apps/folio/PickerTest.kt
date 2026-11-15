// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.library.R as LibraryR

class PickerTest {
    @get:Rule(order = 0) val media = MediaFixtures(count = 3)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    private fun pickIntent(multiple: Boolean) = launchIntent(Intent.ACTION_GET_CONTENT)
        .setType("image/*")
        .addCategory(Intent.CATEGORY_OPENABLE)
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)

    @Test
    fun singlePickReturnsTheTappedItem() {
        launch(pickIntent(multiple = false)).use { scenario ->
            media.awaitLibrary(application)
            compose.tile(media.items[1]).performClick()
            assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
            assertEquals(media.items[1].id, ContentUris.parseId(requireNotNull(scenario.result.resultData.data)))
            assertEquals(setOf(media.items[1].id), scenario.returnedIds)
        }
    }

    @Test
    fun multiplePickReturnsEveryChosenItem() {
        launch(pickIntent(multiple = true)).use { scenario ->
            media.awaitLibrary(application)
            compose.tile(media.items[0]).performClick()
            compose.tile(media.items[2]).performClick()
            compose.onNodeWithText(text(LibraryR.string.use_selected)).performClick()
            assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
            assertEquals(setOf(media.items[0].id, media.items[2].id), scenario.returnedIds)
        }
    }
}
