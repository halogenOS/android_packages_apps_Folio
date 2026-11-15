// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.CaptureDates
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.ui.R as UiR

class ViewerControlsTimeoutTest {
    @get:Rule val compose = createComposeRule()

    @get:Rule val positions = TestPositions()

    private val video = MediaItem(
        key = MediaKey("external_primary", MediaKind.VIDEO, MediaRow(1)),
        name = "idle-controls.mp4",
        type = MimeType("video/mp4"),
        album = null,
        relativePath = "Movies/",
        dates = CaptureDates(taken = Instant.EPOCH, added = null, modified = Instant.EPOCH),
        bytes = 1,
        pixels = null,
        duration = 4.seconds,
        favorite = false,
        trashed = false,
        expires = null,
    )
    private val photo = testPhoto(1, "idle-controls.png")
    private val margin = 1.seconds

    @Test
    fun theControlsOfAVideoHideOnceTheViewerIsIdle() {
        show(video)

        advance(controlsIdle - margin)
        assertControlsShown(video)
        advance(margin * 2)
        assertControlsHidden(video)
    }

    @Test
    fun anOpenMenuKeepsTheControlsAndClosingItStartsTheIdleTimeAgain() {
        show(video)
        advance(controlsIdle - margin)
        compose.onNodeWithContentDescription(targetContext.getString(R.string.more)).performClick()
        advance(controlsIdle * 2)
        assertControlsShown(video)

        compose.onNodeWithText(targetContext.getString(UiR.string.information)).performClick()
        advance(controlsIdle - margin)
        assertControlsShown(video)
        advance(margin * 2)
        assertControlsHidden(video)
    }

    @Test
    fun theControlsOfAPhotoStayShown() {
        show(photo)

        advance(controlsIdle * 2)
        assertControlsShown(photo)
    }

    private fun show(item: MediaItem) {
        val services = viewerServices(photos = emptyMap(), positions.store)
        val requests = ViewerRequests(
            onClose = {},
            onShown = {},
            onEdit = {},
            onCommand = {},
            onInformation = {},
            access = AccessRequest.ASK,
            onRequestAccess = {},
        )
        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                MediaViewer(
                    pages = ViewerContent.Pages(listOf(item), current = 0),
                    services = services,
                    requests = requests,
                    snackbar = remember { SnackbarHostState() },
                    snackbarHost = {},
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun advance(time: Duration) {
        compose.mainClock.advanceTimeBy(time.inWholeMilliseconds)
        compose.waitForIdle()
    }

    private fun assertControlsShown(item: MediaItem) {
        compose.onNodeWithText(item.fileName).assertExists()
    }

    private fun assertControlsHidden(item: MediaItem) {
        compose.onNodeWithText(item.fileName).assertDoesNotExist()
    }
}
