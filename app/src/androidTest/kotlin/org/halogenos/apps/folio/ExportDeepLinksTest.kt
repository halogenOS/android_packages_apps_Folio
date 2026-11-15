// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import androidx.core.net.toUri
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ExportDeepLinksTest {
    private val links = ExportDeepLinks(application)

    @Test
    fun aSavedCopyOpensInTheViewerOfThisApp() {
        val media = SavedMedia("content://media/external/video/media/9", MimeType("video/mp4"))

        val intent = links.viewerOf(media)

        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(media.uri.toUri(), intent.data)
        assertEquals(media.type.value, intent.type)
        assertNotEquals(0, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun theSourceOpensByItsContent() {
        val source = ExportSource("content://media/external/video/media/1")

        val intent = links.sourceOf(source)

        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(source.contentUri.toUri(), intent.data)
    }

    @Test
    fun aRunningSaveOpensTheEditorOfItsSource() {
        val source = ExportSource("content://media/external/video/media/1")

        val intent = links.editorOf(source)

        assertEquals(VideoEditorActivity::class.java.name, intent.component?.className)
        assertEquals(source.contentUri.toUri(), intent.data)
        assertNotEquals(0, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
