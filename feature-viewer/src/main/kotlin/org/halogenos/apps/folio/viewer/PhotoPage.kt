// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import org.halogenos.apps.folio.core.library.retryWait
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.reads.MediaRead

private sealed interface StillState {
    data object Loading : StillState

    data class Shown(val bitmap: Bitmap) : StillState

    data class Unavailable(val failure: MediaRead.Failure) : StillState
}

@Composable
internal fun PhotoPage(
    file: MediaFile,
    stills: StillSource,
    bounds: StillBounds?,
    transform: PhotoTransform,
    active: Boolean,
    taps: PageTaps,
    steps: FileSteps,
    opening: PhotoOpening? = null,
    viewportOrigin: Offset? = null,
    onInteraction: () -> Unit = {},
) {
    val claimed = remember(opening) { opening?.claim(file) }
    val cached = bounds?.let { stills.cached(file, it) }
    val still by produceState<StillState>(cached?.let(StillState::Shown) ?: StillState.Loading, bounds) {
        bounds?.let { value = stills.shownOrUnavailable(file, it) }
    }
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active) {
            transform.reset()
            claimed?.opening?.onPageLeft()
        }
    }
    Box(
        Modifier.fillMaxSize()
            .semantics { file.name?.let { contentDescription = it } }
            .zoomGestures(transform, taps, onPress = { pressed = it }, onInteraction = onInteraction),
        contentAlignment = Alignment.Center,
    ) {
        PhotoImage(
            photo = (still as? StillState.Shown)?.bitmap,
            claimed = claimed,
            transform = transform,
            pressed = pressed,
            viewportOrigin = viewportOrigin,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = transform.scale
                scaleY = transform.scale
                translationX = transform.offset.x
                translationY = transform.offset.y
            },
        )
        when (val shown = still) {
            StillState.Loading -> if (claimed == null) PhotoLoadingIndicator()
            is StillState.Unavailable -> FileUnavailable(shown.failure, steps)
            is StillState.Shown -> Unit
        }
    }
}

private suspend fun StillSource.shownOrUnavailable(file: MediaFile, bounds: StillBounds): StillState {
    var attempts = 0
    var read = load(file, bounds)
    while (read is MediaRead.Failed) {
        delay(retryWait(++attempts))
        read = load(file, bounds)
    }
    return when (read) {
        is MediaRead.Read -> StillState.Shown(read.value)
        is MediaRead.Failure -> StillState.Unavailable(read)
    }
}
