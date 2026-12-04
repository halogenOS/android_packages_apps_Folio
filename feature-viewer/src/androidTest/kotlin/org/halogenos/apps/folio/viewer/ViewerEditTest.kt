// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.OpenedContent
import org.halogenos.apps.folio.ui.notices.Notices
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ViewerEditTest {
    @get:Rule val compose = createComposeRule()

    @get:Rule val positions = TestPositions()

    private val edited = mutableListOf<MediaFile>()

    @Test
    fun editOnAVideoPageAsksToEditThatVideo() = assertEditAsksFor(testVideo(1, "edit.mp4", 4.seconds))

    @Test
    fun editOnAPhotoPageAsksToEditThatPhoto() = assertEditAsksFor(testPhoto(1, "edit.png"))

    @Test
    fun aVideoOpenedFromAnotherAppOffersNoEdit() {
        val shared = MimeType("video/mp4")
        show(OpenedContent(uri = "content://other.app/shared/1", name = "shared.mp4", type = shared, bytes = 1))

        compose.onNodeWithContentDescription(targetContext.getString(R.string.previous)).assertExists()
        compose.onNodeWithContentDescription(targetContext.getString(R.string.edit)).assertDoesNotExist()
    }

    private fun assertEditAsksFor(shown: MediaItem) {
        show(shown)

        compose.onNodeWithContentDescription(targetContext.getString(R.string.edit)).performClick()

        compose.runOnIdle { assertEquals(listOf<MediaFile>(shown), edited) }
    }

    private fun show(item: MediaFile) {
        val requests = ViewerRequests(
            onClose = {},
            onShown = {},
            onEdit = edited::add,
            onCommand = {},
            onInformation = {},
            access = AccessRequest.ASK,
            onRequestAccess = {},
        )
        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                MediaViewer(
                    pages = ViewerContent.Pages(listOf(item), current = 0),
                    services = viewerServices(photos = emptyMap(), positions.store),
                    requests = requests,
                    notices = remember { Notices() },
                    noticeHost = {},
                )
            }
        }
        compose.waitForIdle()
    }
}
