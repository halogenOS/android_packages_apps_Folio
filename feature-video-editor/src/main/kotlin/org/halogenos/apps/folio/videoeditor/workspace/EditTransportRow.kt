// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorShapes
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.FontScaleLimit
import org.halogenos.apps.folio.videoeditor.design.dimmed
import org.halogenos.apps.folio.videoeditor.design.fontScaleFitting
import org.halogenos.apps.folio.videoeditor.design.selectableSurface
import org.halogenos.apps.folio.videoeditor.design.touchable
import org.halogenos.apps.folio.videoeditor.design.withFontScaleLimit
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.transport.TransportControlSize
import org.halogenos.apps.folio.videoeditor.transport.TransportPlayButton
import org.halogenos.apps.folio.videoeditor.transport.TransportStepButton

private val ReviewPadding = 14.dp
private val ReviewMinimumHeight = 40.dp
private val RowStartPadding = EditorSpacing.Gap
private val RowEndPadding = EditorSpacing.Margin
private val ControlsWidth = EditorSpacing.Target * 2 + TransportControlSize * 3

@Composable
internal fun EditTransportRow(
    video: OpenedVideo,
    editing: Boolean,
    transport: EditorTransport<SourceTime>,
    modifier: Modifier = Modifier,
) {
    val history by video.historyState.collectAsState()
    val state by transport.state.collectAsState()
    val operable = state.health.operable
    Row(
        modifier.fillMaxSize().padding(start = RowStartPadding, end = RowEndPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditorIconButton(AppIcon.UNDO, R.string.video_editor_undo, editing && history.canUndo, { video.undo() })
        EditorIconButton(AppIcon.REDO, R.string.video_editor_redo, editing && history.canRedo, { video.redo() })
        Spacer(Modifier.weight(1f))
        TransportStepButton(FrameStep.PREVIOUS, transport, operable, state.holding)
        TransportPlayButton(transport, state.playing, operable)
        TransportStepButton(FrameStep.NEXT, transport, operable, state.holding)
        Spacer(Modifier.weight(1f))
        ReviewButton(video, editing)
    }
}

@Composable
private fun ReviewButton(video: OpenedVideo, editing: Boolean) {
    val plan by video.plan.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val resultDuration = plan.timeline.duration.duration.toMillisecondClockTime(locale)
    val description = stringResource(R.string.video_editor_review_description)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    FontScaleLimit(reviewFontScaleLimit()) {
        Box(
            Modifier.fillMaxHeight()
                .touchable(ControlBehavior.Action, interaction, editing) { video.startReview() }
                .semantics {
                    contentDescription = description
                    stateDescription = resultDuration
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.heightIn(min = ReviewMinimumHeight)
                    .dimmed(editing)
                    .selectableSurface(EditorShapes.Control, chosen = false, pressed = pressed)
                    .padding(horizontal = ReviewPadding),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(R.string.video_editor_review),
                    style = EditorType.Title,
                    color = EditorColors.content,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    resultDuration,
                    style = EditorType.Caption.tabular(),
                    color = EditorColors.contentVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun reviewFontScaleLimit(): Float =
    fontScaleFitting(SlotHeights.Transport, listOf(EditorType.Title.lineHeight, EditorType.Caption.lineHeight))

@Composable
internal fun rememberTransportRowMinimumWidth(duration: MediaDuration): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.withFontScaleLimit(reviewFontScaleLimit())
    val locale = LocalConfiguration.current.locales[0]
    val label = stringResource(R.string.video_editor_review)
    val labelStyle = EditorType.Title
    val durationStyle = EditorType.Caption.tabular()
    return remember(measurer, density, label, labelStyle, durationStyle, duration, locale) {
        fun widthOf(text: String, style: TextStyle) =
            measurer.measure(text, style, softWrap = false, maxLines = 1, density = density).size.width
        val durationText = duration.duration.toMillisecondClockTime(locale)
        val text = maxOf(widthOf(label, labelStyle), widthOf(durationText, durationStyle))
        with(density) { RowStartPadding + ControlsWidth + ReviewPadding * 2 + text.toDp() + RowEndPadding }
    }
}
