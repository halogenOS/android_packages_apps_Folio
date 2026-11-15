// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.TransportHealth
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType

@Composable
internal fun <T : TimePoint<T>> VideoPreviewSurface(
    transport: EditorTransport<T>,
    modifier: Modifier,
    claimedGestures: Modifier? = null,
) {
    val state by transport.state.collectAsState()
    val surface = modifier.fillMaxSize().background(EditorColors.stage).clipToBounds()
    Box(surface.then(claimedGestures ?: Modifier), Alignment.Center) {
        key(transport) { AndroidView(factory = transport::createView, modifier = Modifier.fillMaxSize()) }
        when (state.health) {
            TransportHealth.Opening -> PreviewLoading()
            is TransportHealth.Failed -> PreviewFailure(R.string.video_editor_preview_failed, transport::retry)
            TransportHealth.FrameFailed -> PreviewFailure(R.string.video_editor_frame_failed, transport::retry)
            TransportHealth.Ready -> Unit
        }
    }
}

@Composable
internal fun PreviewPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(EditorColors.stage), contentAlignment = Alignment.Center) {
        PreviewLoading()
    }
}

@Composable
internal fun PreviewLoading() {
    val description = stringResource(R.string.video_editor_loading)
    CircularProgressIndicator(Modifier.semantics { contentDescription = description })
}

@Composable
internal fun SmallWindowMessage() {
    Surface(Modifier.fillMaxSize(), color = EditorColors.stage, contentColor = EditorColors.content) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.video_editor_window_too_small),
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(EditorSpacing.Margin),
                style = EditorType.Body,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PreviewFailure(@StringRes message: Int, onRetry: () -> Unit) {
    Column(Modifier.padding(EditorSpacing.Margin), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(message),
            style = EditorType.Body,
            color = EditorColors.content,
            textAlign = TextAlign.Center,
        )
        TextButton(onRetry, Modifier.heightIn(min = EditorSpacing.Target)) { Text(stringResource(UiR.string.retry)) }
    }
}
