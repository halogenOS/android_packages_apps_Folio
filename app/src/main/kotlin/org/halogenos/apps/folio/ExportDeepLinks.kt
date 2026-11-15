// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.run.SavedMedia

class ExportDeepLinks(private val context: Context) {
    fun library(): Intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun viewerOf(media: SavedMedia): Intent = viewing().setDataAndType(media.uri.toUri(), media.type.value)

    fun sourceOf(source: ExportSource): Intent = viewing().setData(source.contentUri.toUri())

    fun editorOf(source: ExportSource): Intent = Intent(context, VideoEditorActivity::class.java)
        .setData(source.contentUri.toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun viewing() = library().setAction(Intent.ACTION_VIEW)
}
