// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.holdSpeed
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.FontScaleLimit
import org.halogenos.apps.folio.videoeditor.design.StatusChip
import org.halogenos.apps.folio.videoeditor.design.dimmed
import org.halogenos.apps.folio.videoeditor.transport.FrameClock
import org.halogenos.apps.folio.videoeditor.transport.FrameClockText

@Composable
internal fun StagePosition(
    transport: EditorTransport<SourceTime>,
    frameClock: FrameClock<SourceTime>,
    duration: MediaDuration,
    onTypeTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by transport.state.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val typeTime = stringResource(R.string.video_editor_type_time)
    val enabled = state.health.operable
    val style = EditorType.Label.tabular().copy(color = EditorColors.content)
    val spokenPosition = frameClock.semanticPosition.sinceStart.duration.toMillisecondClockTime(locale)
    FontScaleLimit {
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        ) {
            Box(
                Modifier.heightIn(min = EditorSpacing.Target)
                    .dimmed(enabled)
                    .clickable(enabled = enabled, onClickLabel = typeTime, role = Role.Button, onClick = onTypeTime),
                contentAlignment = Alignment.Center,
            ) {
                FrameClockText(
                    frameClock,
                    widest = duration.duration.toMillisecondClockTime(locale),
                    style = style,
                    modifier = Modifier.clip(EditorShapes.Control)
                        .background(EditorColors.plateOverPicture)
                        .padding(horizontal = EditorSpacing.ChipPaddingHorizontal, vertical = EditorSpacing.Gap)
                        .clearAndSetSemantics { text = AnnotatedString(spokenPosition) },
                ) { position -> position.sinceStart.duration.toMillisecondClockTime(locale) }
            }
            if (state.holding != null) HoldIndicator()
        }
    }
}

@Composable
private fun HoldIndicator() {
    val description = stringResource(R.string.video_editor_slow_playback, holdSpeed())
    StatusChip(
        stringResource(UiR.string.hold_speed, holdSpeed()),
        Modifier.semantics { contentDescription = description },
    )
}
