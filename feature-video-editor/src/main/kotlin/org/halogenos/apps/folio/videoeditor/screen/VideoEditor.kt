// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import android.content.ComponentCallbacks2
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.core.util.Consumer
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.Deferred
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.session.videoEditorSessionFactory
import org.halogenos.apps.folio.videoeditor.toolset.toolsFor
import org.halogenos.apps.folio.videoeditor.workspace.PreviewPlaceholder

@Composable
fun VideoEditor(
    activity: ComponentActivity,
    content: ContentUri,
    services: Deferred<VideoEditorServices>,
    onFinished: (SavedMedia?) -> Unit,
) {
    val loaded by produceState<VideoEditorServices?>(null, services) { value = services.await() }
    AppTheme(dark = true) {
        loaded?.let { EditorSession(activity, content, it, onFinished) } ?: PreviewPlaceholder()
    }
}

@Composable
private fun EditorSession(
    activity: ComponentActivity,
    content: ContentUri,
    services: VideoEditorServices,
    onFinished: (SavedMedia?) -> Unit,
) {
    val session = remember(activity, content, services) {
        val factory = videoEditorSessionFactory(content, services) { tools -> services.toolsFor(content, tools) }
        ViewModelProvider(activity, factory)[content.text, VideoEditorSession::class.java]
    }
    TrimMemoryInBackground(activity, session)
    VideoEditorScreen(session, services.saving.notifications, onFinished)
}

@Composable
private fun TrimMemoryInBackground(activity: ComponentActivity, session: VideoEditorSession) {
    DisposableEffect(activity, session) {
        val trim = Consumer<Int> { level ->
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) session.trimMemory()
        }
        activity.addOnTrimMemoryListener(trim)
        onDispose { activity.removeOnTrimMemoryListener(trim) }
    }
}
