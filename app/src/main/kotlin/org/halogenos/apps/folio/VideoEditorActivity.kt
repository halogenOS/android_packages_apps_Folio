// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.net.toUri
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.store.library.of
import org.halogenos.apps.folio.videoeditor.screen.VideoEditor

class VideoEditorActivity : ComponentActivity() {
    private val services by lazy { appServices.videoEditor }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val content = intent.data?.let(ContentUri::of) ?: return finish()
        setContent { VideoEditor(this, content, services, ::finishWith) }
    }

    private fun finishWith(saved: SavedMedia?) {
        saved?.let { setResult(RESULT_OK, it.toResult()) }
        finish()
    }
}

private fun SavedMedia.toResult(): Intent = editResultOf(uri.toUri(), type)
