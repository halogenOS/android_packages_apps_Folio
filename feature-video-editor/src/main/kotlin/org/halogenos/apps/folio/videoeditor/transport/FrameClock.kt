// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrain
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.core.video.floorTo
import org.halogenos.apps.folio.engine.preview.EditorTransport

private val SEMANTIC_STEP = MediaDuration.ofMilliseconds(100)

internal class FrameClock<T : TimePoint<T>>(initial: T) {
    var position by mutableStateOf(initial)
        private set

    private var following by mutableStateOf(false)

    val semanticPosition: T by derivedStateOf {
        if (following) position.floorTo(SEMANTIC_STEP) else position
    }

    fun showPaused(position: T) {
        this.position = position
    }

    suspend fun follow(playing: () -> Boolean, readPosition: () -> T) {
        following = true
        try {
            while (playing()) {
                withFrameNanos { if (playing()) position = readPosition() }
            }
        } finally {
            following = false
        }
    }
}

@Composable
internal fun <T : TimePoint<T>> rememberFrameClock(transport: EditorTransport<T>): FrameClock<T> {
    val frameClock = remember(transport) { FrameClock(transport.readClock()) }
    LaunchedEffect(transport) {
        transport.state.map { it.playing to it.target }.distinctUntilChanged().collectLatest { (playing, _) ->
            if (playing) {
                frameClock.follow({ transport.state.value.playing }, transport::readClock)
            } else {
                frameClock.showPaused(transport.readClock())
            }
        }
    }
    return frameClock
}

@Composable
internal fun <T : TimePoint<T>> FrameClockContent(
    frameClock: FrameClock<T>,
    modifier: Modifier = Modifier,
    content: @Composable (position: T) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val position = frameClock.position
        val placeable = subcompose(Unit) { content(position) }.single().measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

@Composable
internal fun <T : TimePoint<T>> FrameClockText(
    frameClock: FrameClock<T>,
    widest: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    text: (position: T) -> String,
) {
    val measurer = rememberTextMeasurer()
    val color = style.color.takeOrElse { LocalContentColor.current }
    fun Density.measureLine(line: String, constraints: Constraints, layoutDirection: LayoutDirection) =
        measurer.measure(
            line,
            style,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            constraints = constraints,
            layoutDirection = layoutDirection,
            density = this,
        )
    Layout(
        modifier.drawWithCache {
            val fixedWidth = Constraints.fixedWidth(size.width.roundToInt())
            val shown = measureLine(text(frameClock.position), fixedWidth, layoutDirection)
            onDrawBehind { drawText(shown, color) }
        },
    ) { _, constraints ->
        val widestLine = measureLine(widest, Constraints(maxWidth = constraints.maxWidth), layoutDirection)
        val size = constraints.constrain(widestLine.size)
        layout(size.width, size.height) {}
    }
}
