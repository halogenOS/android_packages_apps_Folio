// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import org.halogenos.apps.folio.photoeditor.EditorRefused
import org.halogenos.apps.folio.photoeditor.EditorSession
import org.halogenos.apps.folio.photoeditor.PhotoEditor
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto

class EditorActivity : ComponentActivity() {
    private val services by lazy { appServices.photoEditor }
    private var session: EditorSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        when (val request = readEditRequestCheckedByManifest()) {
            is EditRequest.Ready -> {
                val factory = EditorSession.factory(request.target, services)
                val opened = ViewModelProvider(this, factory)[EditorSession::class.java]
                session = opened
                setContent { PhotoEditor(opened, ::finishWith) }
            }
            is EditRequest.Refused -> setContent { EditorRefused(request.failure) { finishWith(null) } }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        session?.trimMemory()
    }

    private fun finishWith(saved: SavedPhoto?) {
        saved?.let { setResult(RESULT_OK, it.toResult()) }
        finish()
    }
}
