// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.result

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.transport.FrameClock
import org.halogenos.apps.folio.videoeditor.transport.FrameClockText
import org.halogenos.apps.folio.videoeditor.transport.ReadoutTexts
import org.halogenos.apps.folio.videoeditor.transport.TransportControlSize
import org.halogenos.apps.folio.videoeditor.transport.TransportPlayButton
import org.halogenos.apps.folio.videoeditor.transport.TransportStepButton
import org.halogenos.apps.folio.videoeditor.transport.rememberReadoutMeasure

private val ControlsWidth = TransportControlSize * 3 + EditorSpacing.Gap * 2

private enum class ReadoutSide(val alignment: Alignment, val lines: Alignment.Horizontal, val text: TextAlign) {
    START(Alignment.CenterStart, Alignment.Start, TextAlign.Start),
    END(Alignment.CenterEnd, Alignment.End, TextAlign.End),
}

@Composable
internal fun ReviewTransportBar(
    transport: EditorTransport<ResultTime>,
    frameClock: FrameClock<ResultTime>,
    length: MediaDuration,
    modifier: Modifier = Modifier,
) {
    val state by transport.state.collectAsStateWithLifecycle()
    val operable = state.health.operable
    val locale = LocalConfiguration.current.locales[0]
    val lengthText = length.duration.toMillisecondClockTime(locale)
    val position = ReadoutTexts(stringResource(R.string.video_result_position_label), listOf(lengthText), null)
    val total = ReadoutTexts(stringResource(R.string.video_result_length), listOf(lengthText), null)
    val measure = rememberReadoutMeasure()
    BoxWithConstraints(modifier) {
        val room = with(LocalDensity.current) {
            IntSize(((maxWidth - ControlsWidth) / 2).roundToPx().coerceAtLeast(0), maxHeight.roundToPx())
        }
        val positionFit = remember(measure, room, position) { measure.fit(room, position) }
        val totalFit = remember(measure, room, total) { measure.fit(room, total) }
        val styles = measure.styles.scaled(minOf(positionFit.scale, totalFit.scale))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Readout(position.label, positionFit.showsLabel, styles.label, ReadoutSide.START) { align ->
                FrameClockText(frameClock, lengthText, styles.value.copy(textAlign = align)) {
                    it.sinceStart.duration.toMillisecondClockTime(locale)
                }
            }
            TransportStepButton(FrameStep.PREVIOUS, transport, operable, state.holding)
            TransportPlayButton(transport, state.playing, operable)
            TransportStepButton(FrameStep.NEXT, transport, operable, state.holding)
            Readout(total.label, totalFit.showsLabel, styles.label, ReadoutSide.END) { align ->
                Text(lengthText, style = styles.value.copy(textAlign = align), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun RowScope.Readout(
    label: String,
    showsLabel: Boolean,
    labelStyle: TextStyle,
    side: ReadoutSide,
    value: @Composable (TextAlign) -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = side.alignment) {
        Column(
            Modifier.semantics(mergeDescendants = true) { contentDescription = label },
            horizontalAlignment = side.lines,
        ) {
            if (showsLabel) {
                Text(label, Modifier.clearAndSetSemantics {}, style = labelStyle, maxLines = 1, softWrap = false)
            }
            value(side.text)
        }
    }
}
