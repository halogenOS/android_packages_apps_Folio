// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider

val mediaGrid: SemanticsMatcher = hasScrollToIndexAction() and
    SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

val application: FolioApplication get() = ApplicationProvider.getApplicationContext()

fun launchIntent(action: String): Intent = Intent(application, MainActivity::class.java).setAction(action)

fun launch(intent: Intent): ActivityScenario<MainActivity> = ActivityScenario.launchActivityForResult(intent)

fun text(id: Int): String = application.getString(id)

fun ComposeTestRule.tile(fixture: Fixture): SemanticsNodeInteraction {
    onNode(mediaGrid).performScrollToNode(hasContentDescription(fixture.name))
    return onNodeWithContentDescription(fixture.name)
}

val ActivityScenario<out Activity>.returnedIds: Set<Long>
    get() {
        val clip = requireNotNull(result.resultData.clipData)
        return (0 until clip.itemCount).mapTo(linkedSetOf()) { ContentUris.parseId(clip.getItemAt(it).uri) }
    }
