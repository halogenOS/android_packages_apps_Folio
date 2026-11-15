// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.inspection.FrameInspection
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.settings.ViewerSettings

internal class VideoChrome(val visible: Boolean, val state: ChromeState, val inset: Dp, val onToggle: () -> Unit)

@Composable
internal fun VideoPage(
    file: MediaFile,
    positions: PlaybackPositions,
    settings: StateFlow<ViewerSettings>,
    transform: PhotoTransform,
    active: Boolean,
    taps: PageTaps,
    chrome: VideoChrome,
    steps: FileSteps,
    onInteraction: () -> Unit,
) {
    val playback = rememberVideoPlayback(file.contentUri, positions, settings)
    VideoPlaybackPage(playback, file.name, settings, transform, active, taps, chrome, steps, onInteraction)
}

@Composable
internal fun rememberVideoPlayback(
    source: Uri,
    positions: PlaybackPositions,
    settings: StateFlow<ViewerSettings>,
): VideoPlayback {
    val context = LocalContext.current
    return remember(source) { VideoPlayback(context, source, positions, settings) }
}

@Composable
internal fun VideoPlaybackPage(
    playback: VideoPlayback,
    name: String?,
    settings: StateFlow<ViewerSettings>,
    transform: PhotoTransform,
    active: Boolean,
    taps: PageTaps,
    chrome: VideoChrome,
    steps: FileSteps,
    onInteraction: () -> Unit,
) {
    val state by playback.state.collectAsStateWithLifecycle()
    val viewerSettings by settings.collectAsStateWithLifecycle()
    LifecycleResumeEffect(playback) { onPauseOrDispose { playback.pause() } }
    LaunchedEffect(active) {
        if (!active) {
            playback.pause()
            transform.reset()
        }
    }
    val toggleLabel = stringResource(if (chrome.visible) R.string.hide_controls else R.string.show_controls)
    Box(
        Modifier.fillMaxSize()
            .semantics {
                name?.let { contentDescription = it }
                onClick(toggleLabel) {
                    chrome.onToggle()
                    true
                }
            }
            .zoomGestures(transform, taps, onInteraction = onInteraction),
        contentAlignment = Alignment.Center,
    ) {
        val phase = state.phase
        val playing = (phase as? PlaybackPhase.Opened)?.motion is PlaybackMotion.Playing
        VideoFrame(playback.inspection, state.inspected.size, playing, transform)
        when (phase) {
            PlaybackPhase.Opening -> PhotoLoadingIndicator()
            is PlaybackPhase.Failed -> FailureOverlay(phase.cause.message, phase.cause.stepWith(steps, playback::retry))
            is PlaybackPhase.Opened -> if (active && chrome.visible) {
                VideoControls(
                    playback = playback,
                    opened = phase,
                    state = state,
                    settings = viewerSettings,
                    chrome = chrome.state,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = chrome.inset),
                )
            }
        }
    }
}

@Composable
private fun VideoFrame(inspection: FrameInspection, frame: PixelSize?, playing: Boolean, transform: PhotoTransform) {
    var fitted by remember { mutableStateOf<IntSize?>(null) }
    SideEffect {
        val pixels = frame ?: return@SideEffect
        val shown = fitted ?: return@SideEffect
        transform.show(fitted = shown.toSize(), pixels = Size(pixels.width.toFloat(), pixels.height.toFloat()))
    }
    val fit = frame?.let { Modifier.aspectRatio(it.width.toFloat() / it.height) } ?: Modifier.fillMaxSize()
    InspectionSurface(
        inspection,
        fit.onSizeChanged { fitted = it }
            .graphicsLayer {
                scaleX = transform.scale
                scaleY = transform.scale
                translationX = transform.offset.x
                translationY = transform.offset.y
            }
            .then(if (playing) Modifier.keepScreenOn() else Modifier),
    )
}
