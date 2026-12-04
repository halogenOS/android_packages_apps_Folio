// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.OpenedContent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaEditingTest {
    private fun opened(type: String) =
        OpenedContent(uri = "content://other.app/shared/1", name = "shared", type = MimeType(type), bytes = 1)

    @Test
    fun `photos are editable whether they are in the library or opened from another app`() {
        assertTrue(editable(testItem(1, type = "image/jpeg")))
        assertTrue(editable(opened("image/jpeg")))
    }

    @Test
    fun `a video is editable only from the library, whose files a save running after the editor closes can reopen`() {
        assertTrue(editable(testItem(1, type = "video/mp4")))
        assertFalse(editable(opened("video/mp4")))
    }
}
