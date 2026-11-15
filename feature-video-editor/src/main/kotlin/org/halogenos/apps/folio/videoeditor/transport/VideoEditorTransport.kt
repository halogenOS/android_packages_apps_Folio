// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.PreviewTransport

@Composable
internal fun <T : TimePoint<T>> rememberEditorTransport(
    playbacks: VideoEditorPlaybackScope,
    request: PreviewRequest<T>,
    onStop: () -> Unit,
): PreviewTransport<T>? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current
    val reportStop by rememberUpdatedState(onStop)
    LaunchedEffect(playbacks, request) { playbacks.preview(request) }
    val clocks by playbacks.clocks.collectAsState()
    val transport = remember(clocks, request) { clocks?.let(request.transportOf) } ?: return null
    fun leaveForeground() {
        if (activity?.isChangingConfigurations == true) return
        transport.setForeground(false)
    }
    DisposableEffect(transport, lifecycle) {
        transport.setForeground(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> transport.setForeground(true)
                Lifecycle.Event.ON_PAUSE -> leaveForeground()
                Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) reportStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            leaveForeground()
            lifecycle.removeObserver(observer)
        }
    }
    return transport
}
