// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.halogenos.apps.folio.core.library.MediaPermissions
import org.halogenos.apps.folio.library.screen.LibraryRequests
import org.halogenos.apps.folio.library.screen.LibraryScreen
import org.halogenos.apps.folio.library.screen.rememberActionRequests
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.ui.R as UiR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccessStatesTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val library = TestLibrary(testItems(6))
    private val services = library.services
    private var requests = 0

    private fun text(id: Int) = context.getString(id)

    @After
    fun closeLibrary() = library.close()

    private fun show(permissions: MediaPermissions) {
        compose.setContent {
            AppTheme {
                LibraryScreen(
                    services = services,
                    permissions = permissions,
                    picker = null,
                    requests = LibraryRequests(onRequestAccess = { requests++ }, onOpen = { _, _ -> }, onPick = {}),
                    actionRequests = rememberActionRequests(services.actions, remember { SnackbarHostState() }),
                    snackbarHost = {},
                )
            }
        }
    }

    private fun permissions(
        images: Boolean = false,
        videos: Boolean = false,
        userSelected: Boolean = false,
        refused: Boolean = false,
    ) = MediaPermissions(images, videos, userSelected, requestedBefore = refused, refusedWithoutPrompt = refused)

    @Test
    fun fullAccessShowsTheLibraryWithoutAccessNotices() {
        show(permissions(images = true, videos = true))
        compose.onNode(hasScrollToIndexAction()).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.partial_access)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.permission_title)).assertDoesNotExist()
    }

    @Test
    fun partialAccessShowsTheLibraryWithAWayToManageAccess() {
        show(permissions(images = true, userSelected = true))
        compose.onNodeWithText(text(R.string.partial_access)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.manage_access)).performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun deniedAccessAsksForPermissionWithoutShowingTheLibrary() {
        show(permissions())
        compose.onNodeWithText(text(R.string.permission_title)).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).assertDoesNotExist()
        compose.onNodeWithText(text(UiR.string.grant_access)).performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun accessRefusedForGoodSendsTheRequestToTheSettings() {
        show(permissions(refused = true))
        compose.onNodeWithText(text(UiR.string.grant_access)).assertDoesNotExist()
        compose.onNodeWithText(text(UiR.string.grant_settings)).performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }
}
