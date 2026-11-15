// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaAccessTest {
    private fun permissions(
        images: Boolean = false,
        videos: Boolean = false,
        userSelected: Boolean = false,
        requestedBefore: Boolean = false,
        refusedWithoutPrompt: Boolean = false,
    ) = MediaPermissions(images, videos, userSelected, requestedBefore, refusedWithoutPrompt)

    @Test
    fun `both read permissions give full access and send further requests to the settings`() {
        val full = permissions(images = true, videos = true, userSelected = true)
        assertEquals(MediaAccess.FULL, full.access)
        assertEquals(AccessRequest.OPEN_SETTINGS, full.request)
    }

    @Test
    fun `selected items without both read permissions give partial access that can ask for more`() {
        val partial =
            permissions(images = true, userSelected = true, requestedBefore = true, refusedWithoutPrompt = true)
        assertEquals(MediaAccess.PARTIAL, partial.access)
        assertEquals(AccessRequest.ASK, partial.request)
    }

    @Test
    fun `no access asks until the system stops prompting`() {
        assertEquals(MediaAccess.NONE, permissions().access)
        assertEquals(AccessRequest.ASK, permissions().request)
        assertEquals(AccessRequest.ASK, permissions(refusedWithoutPrompt = true).request)
        assertEquals(AccessRequest.ASK, permissions(requestedBefore = true).request)
        val refused = permissions(requestedBefore = true, refusedWithoutPrompt = true)
        assertEquals(MediaAccess.NONE, refused.access)
        assertEquals(AccessRequest.OPEN_SETTINGS, refused.request)
    }

    @Test
    fun `one read permission alone shows the library`() {
        assertEquals(MediaAccess.FULL, permissions(videos = true).access)
        assertEquals(true, permissions(videos = true).access.showsLibrary)
        assertEquals(false, permissions().access.showsLibrary)
    }
}
