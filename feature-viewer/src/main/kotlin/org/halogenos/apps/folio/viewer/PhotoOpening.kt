// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import org.halogenos.apps.folio.core.media.FileRevision
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.ui.anchors.TileAnchors
import org.halogenos.apps.folio.ui.anchors.TileFrame

private const val OPENING_MILLIS = 300

class PhotoLaunch(val key: MediaKey, val revision: FileRevision, val frame: TileFrame) {
    val image: ImageBitmap get() = frame.image

    fun opens(file: MediaFile): Boolean = file.libraryItem?.key == key && file.revision == revision

    companion object {
        fun capture(item: MediaItem, anchors: TileAnchors): PhotoLaunch? {
            if (item.kind != MediaKind.IMAGE) return null
            return anchors.frameOf(item.key)?.let { PhotoLaunch(item.key, item.revision, it) }
        }
    }
}

data class OpeningLayout(val viewport: IntSize, val origin: Offset)

sealed interface OpeningPhase {
    data object Waiting : OpeningPhase

    class Expanding(val layout: OpeningLayout) : OpeningPhase {
        val progress = Animatable(0f)
    }

    data object Done : OpeningPhase
}

@Stable
class PhotoOpening(val launch: PhotoLaunch) {
    var phase: OpeningPhase by mutableStateOf(OpeningPhase.Waiting)
        private set

    val progress: Float
        get() = when (val current = phase) {
            OpeningPhase.Waiting -> 0f
            is OpeningPhase.Expanding -> current.progress.value
            OpeningPhase.Done -> 1f
        }

    val finished: Boolean get() = phase == OpeningPhase.Done

    val hiddenTile: MediaKey? get() = launch.key.takeIf { !finished }

    fun claim(file: MediaFile): ClaimedOpening? =
        ClaimedOpening(this).takeIf { phase == OpeningPhase.Waiting && launch.opens(file) }

    internal suspend fun onLayoutChanged(layout: OpeningLayout) {
        when (val current = phase) {
            OpeningPhase.Waiting -> expand(OpeningPhase.Expanding(layout))
            is OpeningPhase.Expanding -> if (current.layout != layout) phase = OpeningPhase.Done
            OpeningPhase.Done -> Unit
        }
    }

    internal fun onPageLeft() {
        phase = OpeningPhase.Done
    }

    private suspend fun expand(expanding: OpeningPhase.Expanding) {
        phase = expanding
        expanding.progress.animateTo(1f, tween(OPENING_MILLIS, easing = FastOutSlowInEasing))
        if (phase === expanding) phase = OpeningPhase.Done
    }
}

class ClaimedOpening internal constructor(val opening: PhotoOpening) {
    val launch: PhotoLaunch get() = opening.launch
}

@Composable
fun HideOpeningTile(anchors: TileAnchors, opening: PhotoOpening?) {
    LaunchedEffect(anchors, opening) { snapshotFlow { opening?.hiddenTile }.collect { anchors.hidden = it } }
}
