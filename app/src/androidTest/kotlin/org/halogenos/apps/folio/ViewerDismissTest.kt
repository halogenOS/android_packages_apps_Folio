// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.library.R as LibraryR
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.viewer.R as ViewerR

@OptIn(ExperimentalTestApi::class)
class ViewerDismissTest {
    @get:Rule(order = 0) val media = MediaFixtures(count = 2)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Test
    fun aDownwardDragShowsTheTimelineAndDismisses() = browse {
        val fixture = openPhoto()
        val photo = compose.onNodeWithContentDescription(fixture.name)
        photo.performTouchInput {
            down(center)
            moveBy(Offset(0f, height * 0.4f))
        }
        compose.onNode(mediaGrid).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(UiR.string.close)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(UiR.string.move_trash)).assertDoesNotExist()
        photo.performTouchInput { up() }
        awaitGrid()
        compose.tile(fixture).assertIsDisplayed()
    }

    @Test
    fun aShortDragReturnsToThePhotoAndPagingStillWorks() = browse {
        val fixture = openPhoto()
        compose.onNodeWithContentDescription(fixture.name).performTouchInput {
            down(center)
            moveBy(Offset(0f, 100f))
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        close().assertIsDisplayed()
        compose.onNodeWithContentDescription(fixture.name).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText(fixture.name).assertDoesNotExist()
        close().assertIsDisplayed()
    }

    @Test
    fun theSearchBehindTheViewerGetsNoKeyboardInput() = browse {
        val fixture = media.items[0]
        media.awaitLibrary(application)
        compose.onNode(hasText(text(LibraryR.string.search)) and hasClickAction()).performClick()
        val query = fixture.name.substringBeforeLast('.')
        compose.onNode(hasSetTextAction()).performTextInput(query)
        compose.tile(fixture).performClick()
        awaitPhoto(fixture.name)
        compose.onNodeWithContentDescription(fixture.name).performKeyInput {
            repeat(12) { pressKey(Key.Tab) }
            pressKey(Key.A)
        }
        close().performClick()
        awaitGrid()
        compose.onNode(hasSetTextAction()).assertTextEquals(query)
    }

    @Test
    fun aVerticalPanWhileZoomedDoesNotDismiss() = browse {
        val fixture = openPhoto()
        compose.onNodeWithContentDescription(text(ViewerR.string.more)).performClick()
        compose.onNodeWithText(text(ViewerR.string.zoom_in)).performClick()
        compose.onNodeWithContentDescription(fixture.name).performTouchInput {
            down(center)
            moveBy(Offset(0f, height * 0.4f))
            up()
        }
        close().assertIsDisplayed()
        compose.onNode(mediaGrid).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(ViewerR.string.more)).performClick()
        compose.onNodeWithText(text(ViewerR.string.zoom_out)).performClick()
        close().performClick()
        awaitGrid()
    }

    private fun browse(test: () -> Unit) = launch(launchIntent(Intent.ACTION_MAIN)).use { test() }

    private fun openPhoto(): Fixture {
        media.awaitLibrary(application)
        val fixture = media.items[0]
        compose.tile(fixture).performClick()
        awaitPhoto(fixture.name)
        return fixture
    }

    private fun close(): SemanticsNodeInteraction = compose.onNodeWithContentDescription(text(UiR.string.close))

    private fun awaitPhoto(name: String) {
        compose.waitForIdle()
        compose.onNodeWithContentDescription(name).assertExists()
        close().assertExists()
    }

    private fun awaitGrid() {
        compose.waitForIdle()
        compose.onNode(mediaGrid).assertExists()
    }
}
